# MEDIA-CLEANUP-03.4 – ADMIN MEDIA INTEGRATION & CONCURRENCY VERIFICATION

> **Task:** `MEDIA-CLEANUP-03.4`
> **Trạng thái:** `READY FOR REVIEW` – `AWAITING PO REVIEW`
> **Phạm vi:** Kiểm chứng toàn diện Admin Media Storage API (`03.1`–`03.3`) về integration, concurrency trên MariaDB InnoDB thật, rollback/fail-closed, audit log after-commit, và query performance/N+1; không thay đổi production code.

---

## 1. Scope

Kiểm chứng đồng bộ `AdminMediaController`, `AdminMediaService`, `AdminMediaRepository` queries, DTOs và tương tác với `MediaLinkService` và `MediaDeleteOutboxService` trên MariaDB InnoDB thật.

---

## 2. Test Environment và DB Engine

Xác minh trực tiếp qua SQL trong `AdminMediaConcurrencyAndPerformanceIntegrationTest.verifiesMariaDbInnoDbEnvironment()`:
- **Database Engine:** `10.4.32-MariaDB`
- **Storage Engine:** `InnoDB` cho cả 3 bảng `media_files`, `media_links`, `media_delete_outbox`
- **Transaction Isolation:** `REPEATABLE-READ`
- **Lưu ý test double:** `StorageProvider` được mock bằng `@MockitoBean` để không gọi R2 thật; toàn bộ DB locking chạy trên MariaDB InnoDB thật (không dùng H2, không mock locking).

---

## 3. Existing Test Coverage

- `AdminMediaRepositoryIntegrationTest` (3 tests): aggregate counts/bytes, filter/pagination/sort, `findWithOwnerById`, `findWithMediaById`, `lockByIdForUpdate`, `requeueFailedIfFailed`.
- `AdminMediaServiceIntegrationTest` (4 tests): read operations, ẩn sensitive fields, `404`/`409`, bảo toàn `PROCESSING` lease, 4 outcome của Safety Gate, rollback + `ERROR_ROLLED_BACK`, `afterCommit()` `REQUEUED`.
- `AdminMediaControllerIntegrationTest` (3 tests): 401/403/200 trên 5 endpoints, filter/sort whitelist/validation, `404`/`409`, ẩn `uploadToken`/`claimToken`/`signedUrl`, JWT `adminUserId`.
- `AdminMediaConcurrencyAndPerformanceIntegrationTest` (5 tests mới): DB engine check, concurrent Admin retry, `retryOutbox` vs `attachMedia`, `retryOutbox` vs worker `processOutboxBatch`, và Hibernate Statistics N+1 check.

---

## 4. Concurrent Admin Retry

`concurrentAdminRetryAllowsOnlyOneSuccessAndRejectsSecondWith409`:
- 2 thread độc lập (`CountDownLatch`) cùng gọi `adminMediaService.retryOutbox(...)` trên cùng một outbox `FAILED`.
- **Kết quả:** đúng `1` thread thành công (`newStatus=PENDING`, `retryCount=0`), `1` thread nhận `409 OUTBOX_INVALID_STATUS`. Kiểm tra lại trong transaction mới: `status=PENDING`, `retryCount=0`, `lastError=null`, không có lỗi deadlock.

---

## 5. `retryOutbox` vs `attachMedia`

`concurrentRetryOutboxAndAttachMediaNeverDeadlocksAndPreservesInvariants`:
- **Tình huống 1 (`PENDING` còn trong grace period, lặp 3 vòng):** `attachMedia` thành công, xóa outbox `PENDING`, `MediaFile` chuyển `ATTACHED` kèm `MediaLink`; `retryOutbox` nhận `BusinessException`/`ResourceNotFoundException`, không có deadlock, không mất `MediaLink`, không gọi R2 delete.
- **Tình huống 2 (`FAILED`):** cả hai cùng khóa `media_files` trước (`media_files -> media_delete_outbox`), `retryOutbox` requeue `FAILED -> PENDING` và `attachMedia` bị từ chối `BusinessException`; không có deadlock.

---

## 6. `retryOutbox` vs Worker Claim (`processOutboxBatch`)

- **Phân tích state machine SQL (`MediaDeleteOutboxRepository.claimForProcessing` & `MediaDeleteOutboxService.processOutboxBatch`):**
  - Worker **chỉ** claim `(status = 'PENDING' AND next_retry_at <= :now)` hoặc `(status = 'PROCESSING' AND locked_until < :now)`.
  - Admin retry **chỉ** chấp nhận `status = 'FAILED'`.
  - Vì điều kiện trạng thái loại trừ nhau, worker không claim trực tiếp cùng một dòng `FAILED` trước khi Admin requeue.
- **Giới hạn kiểm thử:** Test chạy song song `AdminMediaService.retryOutbox` (trên `FAILED`) với `processOutboxBatch` (có một outbox `PENDING` đến hạn khác trong batch) là kiểm tra tương tác thực tế giữa hai luồng, **không phải** bằng chứng hai luồng cùng tranh chấp khóa trên cùng một outbox `FAILED` (tình huống đó không thể xảy ra trước khi Admin requeue theo state machine hiện tại).
- **Follow-up assertions (`concurrentRetryOutboxAndWorkerProcessOutboxBatchNeverDeadlocksOrDeletesProtectedMedia`):**
  - Worker chạy tại `T - 10s` (`duePending` đến hạn tại `T - 5m`, trong khi `failedOutbox` được requeue tại `T` có `nextRetryAt = T > T - 10s`).
  - Xác minh trong transaction mới:
    - `duePendingOutbox.status == DONE`, `duePendingMedia.status == DELETED`, và `StorageProvider.deleteObject(..., duePendingMedia.getStorageKey())` được gọi đúng **1 lần**.
    - `failedOutbox.status == PENDING`, `retryCount == 0`, `claimToken == null`, `lockedUntil == null`, `lockedBy == null`, `lastError == null`.
    - `failedMedia.status == PENDING_DELETE` (không bị chuyển `DELETED`), và `StorageProvider.deleteObject(..., failedMedia.getStorageKey())` **không được gọi** (`never()`).

---

## 7. Transaction Rollback & Fail-Closed

Kiểm chứng trong `AdminMediaServiceIntegrationTest` (`retryOutboxRollsBackOnDbErrorOrZeroConditionalUpdateWithoutEmittingSuccessAuditLog` & `retryOutboxRejectsMissingAndNonFailedStatusesWithoutMutatingStateOrLeases`):
- Lỗi DB từ Safety Gate → rollback hoàn toàn, giữ nguyên `FAILED`, `retryCount`, `lastError`, không gọi `StorageProvider.deleteObject`.
- Conditional update trả `0` → ném `409 OUTBOX_INVALID_STATUS`, không báo thành công.
- `PROCESSING` → `409`, bảo toàn `claimToken`, `lockedUntil`, `lockedBy`.

---

## 8. Audit Log After-Commit

Kiểm chứng bằng Logback `ListAppender<ILoggingEvent>` trên `AdminMediaService.class`:
- Retry thành công & commit → có log `outcome=REQUEUED` kèm `outboxId`.
- Lỗi DB / rollback → có log `outcome=ERROR_ROLLED_BACK`, **không** có log `outcome=REQUEUED`.
- Conditional update trả `0` → **không** có log `outcome=REQUEUED`.
- `REJECTED` → ghi log `outcome=REJECTED` kèm `reason`; không log `uploadToken`, `claimToken`, credentials hay signed URL.

---

## 9. N+1 / Query Performance

Đo bằng Hibernate `SessionFactory.getStatistics().getPrepareStatementCount()` trên 10 bản ghi trong `AdminMediaConcurrencyAndPerformanceIntegrationTest.measuresQueryCountsToVerifyConstantQueryBehaviorWithoutNPlusOne`:
- `listMedia(size=2)`: **2** queries (1 content `JOIN` + 1 `COUNT`)
- `listMedia(size=10)`: **2** queries (**O(1)**, không tăng tuyến tính, không có N+1 owner)
- `listOutbox(size=2)`: **2** queries (1 content `JOIN` + 1 `COUNT`)
- `listOutbox(size=10)`: **2** queries (**O(1)**, không tăng tuyến tính, không có N+1 media)
- `getMediaDetail`: **3** queries (`findWithOwnerById`, `findByMediaIdOrderByIdAsc`, `findByMediaId`)
- `getStats`: **5** queries (4 aggregate `GROUP BY` + `countBySnapshotProtectedTrue`)

---

## 10. Test Commands và Kết Quả Thực Tế

1. `.\mvnw.cmd test "-Dtest=AdminMediaConcurrencyAndPerformanceIntegrationTest,AdminMediaControllerIntegrationTest,AdminMediaServiceIntegrationTest,AdminMediaRepositoryIntegrationTest"` *(đã chạy lại sau follow-up)*
   - Kết quả: **15 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)** (`AdminMediaConcurrencyAndPerformanceIntegrationTest`: 5/5, `AdminMediaControllerIntegrationTest`: 3/3, `AdminMediaServiceIntegrationTest`: 4/4, `AdminMediaRepositoryIntegrationTest`: 3/3).
2. `.\mvnw.cmd test "-Dtest=MediaCleanupSafetyGateIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaBucketReconciliationIntegrationTest"` *(từ lượt chạy trước follow-up; không sửa helper dùng chung)*
   - Kết quả: **23 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)**.
3. Chưa chạy toàn bộ `./mvnw.cmd test` của toàn repo (chỉ chạy nhóm Admin Media + Media Lifecycle liên quan trực tiếp).
4. `git diff --check`: xác nhận sau khi hoàn tất tài liệu.

---

## 11. Bugs / Findings & Known Limitations

- **Bugs phát hiện:** Không phát hiện lỗi logic, rò rỉ dữ liệu nhạy cảm, N+1, hay deadlock.
- **Giới hạn:** Chưa chạy toàn bộ `./mvnw.cmd test` trên tất cả các module ngoài Media trong lượt verification này; `StorageProvider` được mock trong integration test (không gọi Cloudflare R2 thật).

---

## 12. Final Verdict

- **Verdict:** `READY FOR REVIEW`
- **Status:** `AWAITING PO REVIEW`

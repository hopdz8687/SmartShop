# MEDIA-CLEANUP-03.2 – ADMIN MEDIA SERVICE

> **Task:** `MEDIA-CLEANUP-03.2`
> **Trạng thái:** `AWAITING PO REVIEW`
> **Phạm vi:** Triển khai `AdminMediaService` (5 nghiệp vụ quản trị Media Storage + structured SLF4J audit log after-commit) theo thiết kế `MEDIA-CLEANUP-03A`; chưa tạo `AdminMediaController`, chưa sửa `SecurityConfig` hay frontend.

---

## 1. Service methods (`AdminMediaService.java`)

1. **`getStats()` (`@Transactional(readOnly = true)`):**
   - Dùng `aggregateStatsByStatus()`, `aggregateStatsByMediaType()`, `aggregateStatsByPurpose()`, `countBySnapshotProtectedTrue()` trên `MediaFileRepository`, và `aggregateCountsByStatus()` trên `MediaDeleteOutboxRepository`.
   - Khởi tạo sẵn giá trị `0L` cho toàn bộ enum keys (`MediaStatus`, `MediaType`, `MediaPurpose`, `MediaDeleteOutboxStatus`).
   - Tính `totalFiles`, `totalTrackedBytes` (tất cả trạng thái), và `activeTrackedBytes` (loại trừ `DELETED`) — ghi nhận là dung lượng metadata trong DB.
2. **`listMedia(...)` (`@Transactional(readOnly = true)`):**
   - Chuẩn hóa `keyword`, trích `keywordId` nếu là số dương, gọi `mediaFileRepository.findForAdmin(...)` và map sang `Page<AdminMediaItemResponse>` (không N+1, không expose `uploadToken` hay signed URL).
3. **`getMediaDetail(Long mediaId)` (`@Transactional(readOnly = true)`):**
   - Dùng `findWithOwnerById(mediaId)` (ném `404 MEDIA_NOT_FOUND` nếu không tồn tại), `mediaLinkRepository.findByMediaIdOrderByIdAsc(mediaId)`, và `outboxRepository.findByMediaId(mediaId)` (nullable).
   - Map sang `AdminMediaDetailResponse`, ẩn `uploadToken`, `claimToken`, credentials R2 và signed URL của file `PRIVATE`.
4. **`listOutbox(...)` (`@Transactional(readOnly = true)`):**
   - Gọi `outboxRepository.findForAdmin(status, mediaId, outboxId, pageable)` và map sang `Page<AdminMediaOutboxItemResponse>` (ẩn `claimToken`).
5. **`retryOutbox(Long adminUserId, Long outboxId)` (`@Transactional`):**
   - Sử dụng `Clock` (`Asia/Ho_Chi_Minh`) nhất quán với convention dự án.

---

## 2. Retry Flow, Lock Order & Safety Gate Handling

Thứ tự thực thi trong `retryOutbox`:
1. Đọc non-locking `outboxRepository.findById(outboxId)` → `404 OUTBOX_NOT_FOUND` hoặc fast-fail `409 OUTBOX_INVALID_STATUS` nếu `status != FAILED`.
2. Khóa `MediaFile` **trước**: `mediaFileRepository.findAllByIdInForUpdateOrderByIdAsc(List.of(mediaId))` (fail-closed `404 MEDIA_NOT_FOUND` nếu thiếu).
3. Khóa `MediaDeleteOutbox` **sau**: `outboxRepository.lockByIdForUpdate(outboxId)` (`media_files -> media_delete_outbox`), kiểm tra lại `status == FAILED` bên trong transaction (`409 OUTBOX_INVALID_STATUS` nếu đã thay đổi, bảo toàn `PROCESSING`/`PENDING`/`DONE`).
4. Gọi `MediaReferenceSafetyService.verifyBeforePhysicalDelete(media)`:
   - **`SAFE_TO_DELETE`:** gọi `outboxRepository.requeueFailedIfFailed(outboxId, now)` (yêu cầu đúng `1` row được cập nhật; nếu `0` thì ném `409 OUTBOX_INVALID_STATUS`), chuyển `PENDING`, `retryCount = 0`, `nextRetryAt = now`, clear `claimToken`/`lockedUntil`/`lockedBy`/`lastError`.
   - **`REATTACHED_ACTIVE`:** đặt `MediaFile` về `ATTACHED`, outbox về `DONE`, trả `200 OK`.
   - **`RETAIN_SNAPSHOT`:** đặt `snapshotProtected = true`, `MediaFile` về `RETAINED`, outbox về `DONE`, trả `200 OK`.
   - **`ABORT_REFERENCED`:** giữ nguyên `FAILED`, `retryCount`, `lastError`; ném `409 MEDIA_STILL_REFERENCED`.

Không gọi `StorageProvider.deleteObject(...)` trực tiếp từ `AdminMediaService`.

---

## 3. Audit Log After-Commit & Transaction

- **REJECTED (`OUTBOX_NOT_FOUND`, `OUTBOX_INVALID_STATUS`, `MEDIA_STILL_REFERENCED`):** ghi log ngay tại nhánh từ chối (`outcome=REJECTED`, kèm `reason`).
- **ERROR_ROLLED_BACK:** đăng ký `TransactionSynchronization.afterCompletion(status)`: nếu `status != STATUS_COMMITTED` và chưa log `REJECTED`, ghi `outcome=ERROR_ROLLED_BACK`.
- **Thành công (`REQUEUED`, `CANCELLED_REATTACHED`, `CANCELLED_RETAINED`):** chỉ phát log trong `TransactionSynchronization.afterCommit()` sau khi DB transaction commit thành công.
- Không ghi `uploadToken`, `claimToken`, credentials hay signed URL.

---

## 4. Kết quả kiểm thử

Lệnh đã chạy trên MariaDB test DB (`smartshop_test`):
`.\mvnw.cmd test "-Dtest=AdminMediaServiceIntegrationTest,AdminMediaRepositoryIntegrationTest,MediaCleanupSafetyGateIntegrationTest"`

- Kết quả: **13 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)** (`AdminMediaServiceIntegrationTest`: 4/4, `AdminMediaRepositoryIntegrationTest`: 3/3, `MediaCleanupSafetyGateIntegrationTest`: 6/6).
- `git diff --check`: xác nhận sau khi hoàn tất tài liệu.

---

## 5. Vấn đề còn tồn tại

- `AdminMediaController` (`MEDIA-CLEANUP-03.3`) và Controller + Concurrency tests (`MEDIA-CLEANUP-03.4`) chưa được triển khai theo giới hạn phạm vi task.

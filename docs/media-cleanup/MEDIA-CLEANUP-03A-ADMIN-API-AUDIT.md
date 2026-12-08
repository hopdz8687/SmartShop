# MEDIA-CLEANUP-03A – ADMIN MEDIA STORAGE API AUDIT & DESIGN

> **Task:** `MEDIA-CLEANUP-03A` (Audit & Design Only)
> **Trạng thái:** `READY FOR IMPLEMENTATION` – `AWAITING PO REVIEW`
> **Phạm vi:** Kiểm toán cấu trúc Media Lifecycle và Admin API conventions trên branch `main`, chốt thiết kế kỹ thuật cho `MEDIA-CLEANUP-03` (Backend Admin Media Storage API v1 gồm đúng 5 endpoints). Chưa sửa code, chưa tạo migration, chưa tạo Controller/Service.

---

## 1. Executive Summary

`[VERIFIED FROM SOURCE]` Nền tảng Media Lifecycle (`media_files`, `media_links`, `media_delete_outbox`, `MediaCleanupService`, `MediaDeleteOutboxService`, `MediaReferenceSafetyService`, `MediaBucketReconciliationService`) và chuẩn bảo mật Admin (`/api/v1/admin/**` + `@PreAuthorize("hasRole('ADMIN')")` + `ApiResponse<T>`) đã sẵn sàng để xây dựng lớp API quản trị `MEDIA-CLEANUP-03`.

`[PROPOSED DESIGN]` Phiên bản v1 của `AdminMediaController` (`/api/v1/admin/media`) chốt **đúng 5 endpoints** (4 endpoint đọc/quan sát + 1 endpoint retry outbox `FAILED`). Các chức năng `cleanup/run` và `reconcile/dry-run` **không triển khai** trong `MEDIA-CLEANUP-03` (để lại cho giai đoạn sau). Mọi thao tác retry đều đọc non-locking để lấy `mediaId`, khóa `MediaFile` trước rồi mới khóa `Outbox` (`media_files → media_delete_outbox`) và kiểm tra lại trạng thái `FAILED`, chạy `Pre-Delete Verification Gate`, không can thiệp `PROCESSING`, và ghi structured SLF4J audit log (log thành công chỉ phát sau khi commit).

---

## 2. Source files đã kiểm tra (`VERIFIED FROM SOURCE`)

- Entities & Enums: `MediaFile.java`, `MediaDeleteOutbox.java`, `MediaLink.java`, `MediaStatus.java`, `MediaPurpose.java`, `MediaType.java`, `MediaVisibility.java`, `MediaDeleteOutboxStatus.java`.
- Repositories & Migration: `MediaFileRepository.java`, `MediaDeleteOutboxRepository.java`, `MediaLinkRepository.java`, `V6__add_media_management.sql`.
- Services & Jobs & Config: `MediaLinkService.java`, `MediaDeleteOutboxService.java`, `MediaCleanupService.java`, `MediaReferenceSafetyService.java`, `MediaBucketReconciliationService.java`, `MediaDeleteOutboxJob.java`, `MediaCleanupProperties.java`.
- Admin Conventions & Security: `AdminUserController.java`, `AdminPaymentController.java`, `AdminSocialModerationController.java`, `SecurityConfig.java`, `ApiResponse.java`.

---

## 3. Hiện trạng Media Lifecycle (`VERIFIED FROM SOURCE`)

- **`MediaFile` (`media_files`):**
  - Thống kê/Lọc: `status` (`UPLOADING`, `PENDING_ATTACH`, `ATTACHED`, `RETAINED`, `PENDING_DELETE`, `DELETED`), `mediaType` (`IMAGE`, `VIDEO`), `purpose` (12 giá trị `MediaPurpose`), `visibility` (`PUBLIC`, `PRIVATE`), `snapshotProtected`, `sizeBytes`, `createdAt`, `expiresAt`, `deletedAt`.
  - Tìm kiếm: `id`, `originalFilename`, `owner.id`.
  - **Không được trả về Admin API:** `uploadToken`, credentials R2, hoặc presigned URL tự động cho file `PRIVATE` (`CHAT_MEDIA`, `RETURN_EVIDENCE`).
- **`MediaDeleteOutbox` (`media_delete_outbox`):**
  - Trạng thái thực tế (`MediaDeleteOutboxStatus`): `PENDING`, `PROCESSING`, `DONE`, `FAILED`.
  - Trường quan sát: `id`, `media.id`, `visibility`, `storageKey`, `status`, `retryCount`, `nextRetryAt`, `lockedUntil`, `lockedBy`, `lastError`, `createdAt`, `updatedAt`.
  - **Không được trả về Admin API:** `claimToken` (fencing token nội bộ của worker).
  - Cơ chế worker (`MediaDeleteOutboxService`): `claimForProcessing` (lease `outboxLeaseMinutes = 5`), khóa `MediaFile` `FOR UPDATE`, `verifyBeforePhysicalDelete`, xóa R2 idempotent, fencing update (`markDoneIfClaimed`, `releaseForRetryIfClaimed` backoff `min(3600s, 30s * 2^(retryCount - 1))`, `markFailedIfClaimed` tại `outboxMaxRetries = 10`), fail-closed khi lỗi DB.
- **Phân biệt dung lượng DB vs R2:** Tổng `SUM(size_bytes)` trên `media_files` là **dung lượng metadata ghi nhận trong DB**, không phải dung lượng thực tế đo trực tiếp từ Cloudflare R2 bucket.

---

## 4. Hiện trạng Admin API conventions (`VERIFIED FROM SOURCE`)

- `SecurityConfig`: `.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")`, trả `401` qua `RestAuthenticationEntryPoint` và `403` qua `RestAccessDeniedHandler`.
- Controllers (`AdminUserController`, `AdminSocialModerationController`, `AdminPaymentController`): `@RestController`, `@RequestMapping("/api/v1/admin/...")`, `@PreAuthorize("hasRole('ADMIN')")`, `ApiResponse.ok(message, data)`, `@AuthenticationPrincipal CustomUserDetails currentUser`, `Page<T>` với `@PageableDefault`.
- Audit log hiện tại: chưa có bảng `admin_audit_logs` dùng chung trong repo (`SocialModerationLog` chỉ dùng riêng cho module social).

---

## 5. API contract đề xuất (`PROPOSED DESIGN` – Chốt 5 endpoints v1)

Tất cả endpoint dưới prefix `/api/v1/admin/media`, yêu cầu `ROLE_ADMIN`:

1. **`GET /api/v1/admin/media/stats`**
   - Response `200 OK`: `ApiResponse<AdminMediaStatsResponse>` gồm `totalFiles`, `totalTrackedBytes` (metadata DB, không gọi là dung lượng bucket R2), `activeTrackedBytes` (trừ `DELETED`), `countsByStatus`, `bytesByStatus`, `countsByMediaType`, `bytesByMediaType`, `countsByPurpose`, `outboxCountsByStatus`, `snapshotProtectedCount`.
2. **`GET /api/v1/admin/media`**
   - Query params: `status`, `purpose`, `mediaType`, `visibility`, `snapshotProtected`, `ownerUserId`, `keyword` (`id` nếu là số hoặc `originalFilename`), `Pageable` (`size` giới hạn 1..100, sort whitelist).
   - Response `200 OK`: `ApiResponse<Page<AdminMediaItemResponse>>` (không trả `uploadToken`, không trả signed URL).
3. **`GET /api/v1/admin/media/{mediaId}`**
   - Response `200 OK`: `ApiResponse<AdminMediaDetailResponse>` gồm metadata, `ownerSummary`, `links`, `outbox` summary (ẩn `uploadToken`, `claimToken`, không cấp signed URL cho `PRIVATE`). `404 MEDIA_NOT_FOUND` nếu không tồn tại.
4. **`GET /api/v1/admin/media/outbox`**
   - Query params: `status` (`PENDING|PROCESSING|DONE|FAILED`), `mediaId`, `outboxId`, `Pageable`.
   - Response `200 OK`: `ApiResponse<Page<AdminMediaOutboxItemResponse>>` (ẩn `claimToken`).
5. **`POST /api/v1/admin/media/outbox/{outboxId}/retry`**
   - Chỉ retry bản ghi đang ở trạng thái `FAILED`; không can thiệp `PROCESSING`/`PENDING`/`DONE`; không reset `retryCount` nếu thất bại; reset `retryCount = 0` khi retry thành công.
   - Response `200 OK`: `ApiResponse<AdminMediaOutboxRetryResponse>` (`outboxId`, `mediaId`, `previousStatus`, `newStatus`, `retryCount`, `resolutionNote`).
   - Lỗi: `404 OUTBOX_NOT_FOUND`, `409 OUTBOX_INVALID_STATUS`, `409 MEDIA_STILL_REFERENCED`.

**Ngoài phạm vi `MEDIA-CLEANUP-03` (để lại cho giai đoạn sau):**
- `POST /api/v1/admin/media/cleanup/run` *(không triển khai trong v1)*
- `POST /api/v1/admin/media/reconcile/dry-run` *(không triển khai trong v1)*

---

## 6. DTO đề xuất (`PROPOSED DESIGN`)

Package `com.smartshop.modules.media.dto`:
- `AdminMediaStatsResponse`
- `AdminMediaItemResponse`
- `AdminMediaDetailResponse` (`AdminMediaOwnerSummary`, `AdminMediaLinkSummary`, `AdminMediaOutboxSummary`)
- `AdminMediaOutboxItemResponse`
- `AdminMediaOutboxRetryResponse`

---

## 7. Service và Repository design (`PROPOSED DESIGN`)

- `AdminMediaController` (`com.smartshop.modules.media.controller`): validate query params, clamp `size` (1..100), whitelist sort fields (`id`, `createdAt`, `updatedAt`, `sizeBytes`, `nextRetryAt`, `retryCount`).
- `AdminMediaService` (`com.smartshop.modules.media.service`):
  - `getStats()`, `listMedia(...)`, `getMediaDetail(mediaId)`, `listOutbox(...)` dùng `@Transactional(readOnly = true)`.
  - `retryOutbox(Long adminUserId, Long outboxId)` dùng `@Transactional` (chi tiết tại Mục 9).
- Repository bổ sung trong `MediaFileRepository` & `MediaDeleteOutboxRepository`:
  - Aggregate queries (`GROUP BY status`, `GROUP BY mediaType`, `GROUP BY purpose`) thay vì load entity.
  - `@EntityGraph` / `JOIN FETCH` cho `owner` và `media` để tránh N+1 khi phân trang.
  - `lockByIdForUpdate(Long id)` (`SELECT * FROM media_delete_outbox WHERE id = :id FOR UPDATE`) và conditional update `requeueFailedIfFailed(Long id, LocalDateTime now)` (`WHERE id = :id AND status = 'FAILED'`).

---

## 8. Security và Audit design (`PROPOSED DESIGN`)

- `SecurityConfig` đã bảo vệ `/api/v1/admin/**` với `hasRole("ADMIN")`; đặt `@PreAuthorize("hasRole('ADMIN')")` trên `AdminMediaController`.
- Tách biệt quyền xem metadata Admin (`AdminMediaController`) với quyền truy cập nội dung file `PRIVATE` (`MediaAccessService`).
- **Admin Audit Log (Structured SLF4J Log & After-Commit Semantics):**
  - Chưa tạo bảng audit log DB trong `MEDIA-CLEANUP-03` (phân biệt rõ với hệ thống audit log DB có thể mở rộng ở giai đoạn sau).
  - Phân tách rõ 3 loại log:
    1. **Thao tác bị từ chối (`404`/`409`):** Ghi log `outcome=REJECTED` ngay tại nhánh từ chối kèm `reason` (`OUTBOX_NOT_FOUND`, `OUTBOX_INVALID_STATUS`, `MEDIA_STILL_REFERENCED`).
    2. **Lỗi DB / Rollback:** Ghi log `outcome=ERROR_ROLLED_BACK` ở tầng xử lý ngoại lệ hoặc `TransactionSynchronization.afterCompletion(STATUS_ROLLED_BACK)` — tuyệt đối không ghi nhận thành công.
    3. **Retry thành công (`outcome=REQUEUED` → `PENDING`, hoặc `outcome=CANCELLED_REATTACHED` / `CANCELLED_RETAINED` → `DONE`):** Chỉ ghi nhận **sau khi transaction commit thành công** thông qua `TransactionSynchronizationManager.registerSynchronization(... afterCommit())` (hoặc `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`), tránh ghi log thành công giả nếu quá trình commit thất bại.
  - Nội dung log tối thiểu: `adminUserId`, `outboxId`, `mediaId`, `previousStatus`, `newStatus`, `timestamp`, `outcome`, và `reason` nếu bị từ chối. Tuyệt đối không log `claimToken`, `uploadToken`, credentials, hoặc signed URL.

---

## 9. Transaction, Locking và Concurrency (`PROPOSED DESIGN`)

### 9.1. Thứ tự khóa thực tế & Phân tích MySQL/InnoDB
**Đã xác minh từ source:**
- `MediaLinkService.attachMedia(...)`: khóa `targetEntity` → khóa `media_files` (`findAllByIdInForUpdateOrderByIdAsc`) → kiểm tra `PENDING_DELETE` & `outboxRepository.findByMediaId` → gọi `outboxRepository.deletePendingByMediaId(mediaId)` (`DELETE FROM media_delete_outbox WHERE media_id = :mediaId AND status = 'PENDING'`).
- `MediaLinkService.detachMedia(...)` / `detachAllMediaForCascadeCleanup(...)`: khóa `targetEntity` → khóa `media_files` (`findAllByIdInForUpdateOrderByIdAsc`) → `existsByMediaId` → `INSERT` vào `media_delete_outbox`.
- `MediaDeleteOutboxService.claimTaskFailClosed(...)`: `claimForProcessing` (`UPDATE media_delete_outbox ... WHERE id = :id AND (...)`) → khóa `media_files` (`findAllByIdInForUpdateOrderByIdAsc`).

**Phân tích hành vi MySQL/InnoDB & Rủi ro Deadlock:**
- Bảng `media_delete_outbox` có `UNIQUE KEY uk_media_outbox_media (media_id)` (`V6__add_media_management.sql`).
- Dưới isolation level mặc định `REPEATABLE READ` của InnoDB, câu `DELETE FROM media_delete_outbox WHERE media_id = :mediaId AND status = 'PENDING'` truy cập qua unique index `uk_media_outbox_media` và **vẫn đặt X-lock lên bản ghi khớp `media_id`** trong quá trình quét trước khi loại bỏ nếu `status != 'PENDING'` (ví dụ `FAILED`).
- Do đó, nếu `AdminMediaService.retryOutbox` khóa `media_delete_outbox` trước rồi mới khóa `media_files`, sẽ **ngược thứ tự khóa** với `MediaLinkService.attachMedia` / `detachMedia` (`media_files -> media_delete_outbox`), tạo rủi ro deadlock lý thuyết (chưa chứng minh xảy ra thực tế nếu không có concurrent test, nhưng không nên giữ thứ tự ngược nhau).

**Phương án đồng bộ được đề xuất (Chuẩn hóa thứ tự khóa `media_files -> media_delete_outbox`):**
Trong `AdminMediaService.retryOutbox(Long adminUserId, Long outboxId)` (`@Transactional`):
1. **Đọc non-locking ban đầu:** `outboxRepository.findById(outboxId)` để lấy `mediaId` (fast-fail `404` nếu không tồn tại, hoặc fast-fail `409` nếu `status != FAILED` trước khi lấy lock).
2. **Khóa `media_files` TRƯỚC:** `mediaFileRepository.findAllByIdInForUpdateOrderByIdAsc(List.of(mediaId))` — đồng nhất thứ tự `media_files -> media_delete_outbox` với `attachMedia` và `detachMedia`.
3. **Khóa `media_delete_outbox` SAU:** `outboxRepository.lockByIdForUpdate(outboxId)` (`SELECT * FROM media_delete_outbox WHERE id = :id FOR UPDATE`) và **kiểm tra lại `outbox.getStatus() == FAILED`** bên trong transaction (chống hai Admin retry đồng thời, và tuyệt đối không chạm `PROCESSING`).
4. **Chạy `MediaReferenceSafetyService.verifyBeforePhysicalDelete(media)`** và thực hiện chuyển trạng thái tương ứng (`requeueFailedIfFailed` với `WHERE id = :id AND status = 'FAILED'` khi `SAFE_TO_DELETE`).
- *Trade-off:* Giữ nguyên hoàn toàn `MediaLinkService` và `MediaDeleteOutboxService` (không đụng worker); loại bỏ AB-BA với `attachMedia`/`detachMedia` và giữa hai Admin retry đồng thời. Tuy nhiên, vì `claimTaskFailClosed` vẫn dùng thứ tự `media_delete_outbox -> media_files` cho `PENDING`, cần bổ sung integration concurrency test (`retryOutbox` vs `attachMedia` và `retryOutbox` vs `claimTaskFailClosed`) ở `MEDIA-CLEANUP-03.4` để kiểm chứng thực tế.

### 9.2. Phân biệt rõ kết quả Transaction & HTTP `409`
| Tình huống | Xử lý DB & Transaction | Kết quả trả về & Audit Log |
|---|---|---|
| Outbox không tồn tại | Không thay đổi DB | `404 OUTBOX_NOT_FOUND` + SLF4J log |
| `outbox.status != FAILED` (`PENDING`, `PROCESSING`, `DONE`) | Giữ nguyên trạng thái hiện tại, không chạm `retryCount` hay `claimToken` | `409 OUTBOX_INVALID_STATUS` + SLF4J log (`outcome=REJECTED`) |
| Gate trả về `REATTACHED_ACTIVE` | Set `MediaFile.status = ATTACHED`, `outbox.status = DONE`, xóa `claimToken`/`lockedUntil`/`lockedBy`/`lastError`, **commit** | `200 OK` (`newStatus=DONE`, hủy xóa an toàn) + SLF4J log |
| Gate trả về `RETAIN_SNAPSHOT` | Set `MediaFile.snapshotProtected = true`, `MediaFile.status = RETAINED`, `outbox.status = DONE`, **commit** | `200 OK` (`newStatus=DONE`, bảo vệ snapshot) + SLF4J log |
| Gate trả về `ABORT_REFERENCED` (legacy URL còn tham chiếu) | **Không** sửa `lastError` trước khi throw để tránh rollback gây hiểu nhầm; giữ nguyên `FAILED` và `retryCount` | `409 MEDIA_STILL_REFERENCED` + SLF4J log (`outcome=REJECTED`, ghi rõ `reason`) |
| Gate trả về `SAFE_TO_DELETE` | Conditional update `requeueFailedIfFailed` (`WHERE id = :id AND status = 'FAILED'`): `status = PENDING`, `retryCount = 0`, `nextRetryAt = now`, clear `claimToken`/`lockedUntil`/`lockedBy`/`lastError`, **commit** | `200 OK` (`newStatus=PENDING`, `retryCount=0`) + SLF4J log (`outcome=REQUEUED`) |
| Lỗi DB / Safety Gate ném `RuntimeException` | Transaction rollback toàn bộ (fail-closed), giữ nguyên `FAILED` và `retryCount` | `500` + SLF4J error log |

---

## 10. Query performance và Index (`VERIFIED FROM SOURCE` + `PROPOSED DESIGN`)

- Index hiện có (`V6__add_media_management.sql`): `uk_media_files_storage_key`, `idx_media_files_status_expires`, `idx_media_files_owner_status_created`, `uk_media_outbox_media`, `idx_media_outbox_pending`, `idx_media_outbox_processing_lease`.
- Không bắt buộc tạo migration mới ở `MEDIA-CLEANUP-03` cho quy mô MVP (giới hạn page size tối đa `100`, dùng aggregate SQL và `@EntityGraph`/`JOIN FETCH` tránh N+1).

---

## 11. Test Matrix (`PROPOSED DESIGN`)

### Bắt buộc
1. Admin gọi 5 endpoints `/api/v1/admin/media/**` thành công (`200`).
2. User thường (`CUSTOMER`/`SELLER`) bị `403`; chưa xác thực bị `401`.
3. `GET /stats` tính chính xác số lượng và `SUM(sizeBytes)` trên nhiều trạng thái/type/purpose/outbox.
4. `GET /media` filter (`status`, `purpose`, `mediaType`, `visibility`, `keyword`), pagination và sort whitelist hoạt động đúng; từ chối sort field không hợp lệ.
5. `GET /media/{mediaId}` ẩn `uploadToken`, `claimToken`, và không cấp signed URL cho `PRIVATE`.
6. `GET /outbox` filter theo `status`, `mediaId`, `outboxId` và pagination hoạt động đúng.
7. `POST /outbox/{id}/retry` thành công với `FAILED` khi an toàn → chuyển `PENDING`, `retryCount = 0`, `nextRetryAt <= now`, và worker xóa được khi chạy sau đó.
8. `POST /outbox/{id}/retry` từ chối `PROCESSING`, `PENDING`, `DONE` với `409 OUTBOX_INVALID_STATUS`; bảo toàn `claimToken` và lease của `PROCESSING`.
9. Hai request retry đồng thời trên cùng một `FAILED` outbox → chỉ một request chuyển `PENDING`, request còn lại nhận `409 OUTBOX_INVALID_STATUS`.
10. `POST /outbox/{id}/retry` khi media đã re-attach (`REATTACHED_ACTIVE`) hoặc `snapshot_protected` (`RETAIN_SNAPSHOT`) → chuyển `ATTACHED`/`RETAINED` + đóng outbox `DONE` (`200`), không đưa vào hàng đợi xóa.
11. `POST /outbox/{id}/retry` khi còn tham chiếu legacy (`ABORT_REFERENCED`) → giữ nguyên `FAILED` và `retryCount`, trả `409 MEDIA_STILL_REFERENCED`.
12. `POST /outbox/{id}/retry` fail-closed và rollback hoàn toàn khi DB verification lỗi (`retryCount` không bị reset, không gọi R2 delete).

### Bổ sung
13. Kiểm tra N+1 query / `404 OUTBOX_NOT_FOUND` / `404 MEDIA_NOT_FOUND`.
14. Concurrency test: `retryOutbox` đồng thời với `attachMedia` (cùng `mediaId`) và `retryOutbox` đồng thời với `claimTaskFailClosed`.
15. Audit log after-commit: xác minh `outcome=REQUEUED` không được ghi nếu transaction rollback.

---

## 12. PO Decisions đã chốt

| Nội dung | Quyết định đã chốt |
|---|---|
| `POST /api/v1/admin/media/cleanup/run` trong v1 | **Không triển khai** (để lại cho giai đoạn sau) |
| `POST /api/v1/admin/media/reconcile/dry-run` trong 03 | **Không triển khai**, để giai đoạn sau |
| Admin audit log | **Structured SLF4J log** (không ghi dữ liệu nhạy cảm) |
| Bảng audit log DB | **Chưa tạo** trong `MEDIA-CLEANUP-03` |
| Retry count | **Reset về `0` khi retry thành công**; không reset nếu retry thất bại |

---

## 13. Implementation Plan chia thành các bước nhỏ (`PROPOSED DESIGN`)

1. **`MEDIA-CLEANUP-03.1`:** Bổ sung aggregate/filter/fetch-join/lock queries trong `MediaFileRepository`, `MediaDeleteOutboxRepository`, `MediaLinkRepository` và tạo 5 nhóm DTOs trong `com.smartshop.modules.media.dto`.
2. **`MEDIA-CLEANUP-03.2`:** Triển khai `AdminMediaService` (`getStats`, `listMedia`, `getMediaDetail`, `listOutbox`, `retryOutbox`) tái sử dụng `MediaReferenceSafetyService` và ghi structured SLF4J audit log.
3. **`MEDIA-CLEANUP-03.3`:** Triển khai `AdminMediaController` (`/api/v1/admin/media` – đúng 5 endpoints) với `@PreAuthorize("hasRole('ADMIN')")` và validation pagination/sort.
4. **`MEDIA-CLEANUP-03.4`:** Viết `AdminMediaControllerIntegrationTest` bao phủ toàn bộ Test Matrix (kể cả concurrent retry, `PROCESSING` lease, rollback, Safety Gate) và chạy kiểm thử.

---

## FOLLOW-UP 2 – LOCK ORDER & AUDIT COMMIT REVIEW

- **Phát hiện lock order:** `MediaLinkService.attachMedia` (`media_files -> deletePendingByMediaId`) và `detachMedia` khóa `media_files` trước `media_delete_outbox` (`uk_media_outbox_media`). Do đó `AdminMediaService.retryOutbox` được chuẩn hóa sang thứ tự `media_files -> media_delete_outbox` (đọc non-locking lấy `mediaId` → khóa `media_files` `FOR UPDATE` → khóa `media_delete_outbox` `FOR UPDATE` và re-check `status == FAILED`), giữ nguyên worker và `MediaLinkService`.
- **Audit log after-commit:** Phân tách rõ log từ chối (`REJECTED`), log rollback (`ERROR_ROLLED_BACK`), và log thành công (`REQUEUED`/`CANCELLED_*` chỉ phát qua `TransactionSynchronization.afterCommit()`).

# MEDIA-CLEANUP-03A – ADMIN MEDIA STORAGE API AUDIT & DESIGN

> **Task:** `MEDIA-CLEANUP-03A` (Audit & Design Only)  
> **Trạng thái:** `READY WITH PO DECISIONS` – `AWAITING PO REVIEW`  
> **Phạm vi:** Kiểm toán cấu trúc Media Lifecycle và Admin API conventions trên branch `main`, thiết kế kỹ thuật cho `MEDIA-CLEANUP-03` (Backend Admin Media Storage API). Chưa sửa code, chưa tạo migration, chưa tạo Controller/Service.

---

## 1. Executive Summary

`[VERIFIED FROM SOURCE]` Nền tảng Media Lifecycle (`media_files`, `media_links`, `media_delete_outbox`, `MediaCleanupService`, `MediaDeleteOutboxService`, `MediaReferenceSafetyService`, `MediaBucketReconciliationService`) và chuẩn bảo mật Admin (`/api/v1/admin/**` + `@PreAuthorize("hasRole('ADMIN')")` + `ApiResponse<T>`) đã sẵn sàng để xây dựng lớp API quản trị `MEDIA-CLEANUP-03`.

`[PROPOSED DESIGN]` Toàn bộ API quản trị mới đặt tại `com.smartshop.modules.media.controller.AdminMediaController` (`/api/v1/admin/media`), tuyệt đối **không** gọi trực tiếp `StorageProvider.deleteObject()` và **không** nhận `storageKey` tùy ý từ client; mọi thao tác retry/cleanup đều đi qua Outbox, fencing, grace period và `Pre-Delete Verification Gate`.

---

## 2. Source files đã kiểm tra (`VERIFIED FROM SOURCE`)

- Entities & Enums: `MediaFile.java`, `MediaDeleteOutbox.java`, `MediaLink.java`, `MediaStatus.java`, `MediaPurpose.java`, `MediaType.java`, `MediaVisibility.java`, `MediaDeleteOutboxStatus.java`.
- Repositories & Migration: `MediaFileRepository.java`, `MediaDeleteOutboxRepository.java`, `MediaLinkRepository.java`, `V6__add_media_management.sql`.
- Services & Config: `MediaLinkService.java`, `MediaDeleteOutboxService.java`, `MediaCleanupService.java`, `MediaReferenceSafetyService.java`, `MediaBucketReconciliationService.java`, `MediaCleanupProperties.java`.
- Admin Conventions & Security: `AdminUserController.java`, `AdminPaymentController.java`, `AdminSocialModerationController.java`, `SecurityConfig.java`, `ApiResponse.java`.

---

## 3. Hiện trạng Media Lifecycle (`VERIFIED FROM SOURCE`)

- **`MediaFile` (`media_files`):**
  - Thống kê/Lọc: `status` (`UPLOADING`, `PENDING_ATTACH`, `ATTACHED`, `RETAINED`, `PENDING_DELETE`, `DELETED`), `mediaType` (`IMAGE`, `VIDEO`), `purpose` (12 giá trị `MediaPurpose`), `visibility` (`PUBLIC`, `PRIVATE`), `snapshotProtected`, `sizeBytes`, `createdAt`, `expiresAt`, `deletedAt`.
  - Tìm kiếm: `id`, `originalFilename`, `owner.id` (join `User` nếu cần hiển thị email/tên).
  - **Không được trả về Admin API:** `uploadToken`, credentials R2, hoặc presigned URL tự động cho file `PRIVATE` (`CHAT_MEDIA`, `RETURN_EVIDENCE`).
- **`MediaDeleteOutbox` (`media_delete_outbox`):**
  - Trạng thái thực tế (`MediaDeleteOutboxStatus`): `PENDING`, `PROCESSING`, `DONE`, `FAILED`.
  - Trường quan sát: `id`, `media.id`, `visibility`, `storageKey`, `status`, `retryCount`, `nextRetryAt`, `lockedUntil`, `lockedBy`, `lastError`, `createdAt`, `updatedAt`.
  - **Không được trả về Admin API:** `claimToken` (fencing token nội bộ của worker).
  - Cơ chế worker: `claimForProcessing` (lease `outboxLeaseMinutes = 5`), khóa `MediaFile` `FOR UPDATE`, `verifyBeforePhysicalDelete`, xóa R2 idempotent, fencing update (`markDoneIfClaimed`, `releaseForRetryIfClaimed` backoff `min(3600s, 30s * 2^(retryCount - 1))`, `markFailedIfClaimed` tại `outboxMaxRetries = 10`), fail-closed khi lỗi DB.
- **Phân biệt dung lượng DB vs R2:** Tổng `SUM(size_bytes)` trên `media_files` (theo các trạng thái chưa xóa `UPLOADING`, `PENDING_ATTACH`, `ATTACHED`, `RETAINED`, `PENDING_DELETE`) là **dung lượng metadata ghi nhận trong DB**, không phải dung lượng đo trực tiếp từ Cloudflare R2 bucket (vì bucket có thể còn object legacy ngoài `media_files` hoặc file chưa đối soát).

---

## 4. Hiện trạng Admin API conventions (`VERIFIED FROM SOURCE`)

- `SecurityConfig`: `.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")`, trả `401` qua `RestAuthenticationEntryPoint` và `403` qua `RestAccessDeniedHandler`.
- Controllers (`AdminUserController`, `AdminSocialModerationController`, `AdminPaymentController`):
  - Đặt `@RestController`, `@RequestMapping("/api/v1/admin/...")`, `@PreAuthorize("hasRole('ADMIN')")`.
  - Wrapper chuẩn: `ResponseEntity.ok(ApiResponse.ok(message, data))`.
  - Phân trang: `Page<T>`, `@PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable` (cần giới hạn `maxSize`, ví dụ tối đa `100`, và whitelist sort fields).
  - Lấy actor: `@AuthenticationPrincipal CustomUserDetails currentUser`.
  - Audit log hiện tại: chưa có bảng `admin_audit_logs` dùng chung trong toàn repo (`SocialModerationLog` chỉ dùng riêng cho module social).

---

## 5. API contract đề xuất (`PROPOSED DESIGN`)

Tất cả endpoint dưới prefix `/api/v1/admin/media`, yêu cầu `ROLE_ADMIN`:

1. **`GET /api/v1/admin/media/stats`**
   - Response `200 OK`: `ApiResponse<AdminMediaStatsResponse>` gồm `totalFiles`, `totalTrackedBytes` (không gọi là dung lượng thực tế R2), `activeTrackedBytes` (trừ `DELETED`), `countsByStatus`, `bytesByStatus`, `countsByMediaType`, `bytesByMediaType`, `countsByPurpose`, `outboxCountsByStatus`, `snapshotProtectedCount`.
2. **`GET /api/v1/admin/media`**
   - Query params: `status`, `purpose`, `mediaType`, `visibility`, `snapshotProtected`, `ownerUserId`, `keyword` (tìm theo `id` nếu là số hoặc `originalFilename`), `Pageable`.
   - Response `200 OK`: `ApiResponse<Page<AdminMediaItemResponse>>` (không trả `uploadToken`, không trả signed URL).
3. **`GET /api/v1/admin/media/{mediaId}`**
   - Response `200 OK`: `ApiResponse<AdminMediaDetailResponse>` gồm metadata (`id`, `purpose`, `mediaType`, `visibility`, `originalFilename`, `mimeType`, `sizeBytes`, `checksumSha256`, `status`, `snapshotProtected`, `storageKey`, `createdAt`, `updatedAt`, `expiresAt`, `deletedAt`), `ownerSummary` (`userId`, `email`, `fullName`), danh sách `links` (`entityType`, `entityId`, `displayOrder`, `createdAt`), và `outbox` summary nếu có (không trả `claimToken`, `uploadToken`, hay signed URL cho `PRIVATE`).
   - `404 MEDIA_NOT_FOUND` nếu không tồn tại.
4. **`GET /api/v1/admin/media/outbox`**
   - Query params: `status` (`PENDING|PROCESSING|DONE|FAILED`), `mediaId`, `outboxId`, `Pageable`.
   - Response `200 OK`: `ApiResponse<Page<AdminMediaOutboxItemResponse>>` (`id`, `mediaId`, `originalFilename`, `purpose`, `visibility`, `storageKey`, `status`, `retryCount`, `nextRetryAt`, `lockedUntil`, `lockedBy`, `lastError`, `createdAt`, `updatedAt`; ẩn `claimToken`).
5. **`POST /api/v1/admin/media/outbox/{outboxId}/retry`**
   - Chỉ cho phép retry bản ghi đang ở trạng thái `FAILED`.
   - Response `200 OK`: `ApiResponse<AdminMediaOutboxRetryResponse>` (`outboxId`, `mediaId`, `previousStatus`, `newStatus`, `resolutionNote`).
   - Lỗi: `404 OUTBOX_NOT_FOUND`, `409 OUTBOX_INVALID_STATUS` (nếu đang `PROCESSING`, `PENDING`, `DONE`), `409 MEDIA_STILL_REFERENCED` (nếu Pre-Delete Gate phát hiện còn tham chiếu legacy không phải snapshot).
6. **`POST /api/v1/admin/media/cleanup/run`** *(NEED PO DECISION: bật ở v1 hay chỉ giữ stats/outbox/retry)*
   - Không nhận `storageKey`. Chỉ gọi `MediaCleanupService.cleanupExpiredMedia()` (đưa `UPLOADING`/`PENDING_ATTACH` hết hạn vào outbox) và `MediaDeleteOutboxService.processOutboxBatch()` (tối đa `batchSize`, tuân thủ `claim_token`, grace period và `Pre-Delete Verification Gate`).
   - Không chạy live non-dry-run reconciliation từ endpoint này.

---

## 6. DTO đề xuất (`PROPOSED DESIGN`)

Package `com.smartshop.modules.media.dto`:
- `AdminMediaStatsResponse`
- `AdminMediaItemResponse`
- `AdminMediaDetailResponse` (kèm `AdminMediaOwnerSummary`, `AdminMediaLinkSummary`, `AdminMediaOutboxSummary`)
- `AdminMediaOutboxItemResponse`
- `AdminMediaOutboxRetryResponse`
- `AdminMediaCleanupRunResponse` (nếu bật endpoint trigger cleanup)

---

## 7. Service và Repository design (`PROPOSED DESIGN`)

- `AdminMediaController` (`com.smartshop.modules.media.controller`): mỏng, validate query params/pageable, clamp `size` (1..100), whitelist sort fields (`id`, `createdAt`, `updatedAt`, `sizeBytes`, `nextRetryAt`, `retryCount`).
- `AdminMediaService` (`com.smartshop.modules.media.service`):
  - `getStats()`, `listMedia(...)`, `getMediaDetail(mediaId)`, `listOutbox(...)` dùng `@Transactional(readOnly = true)`.
  - `retryOutbox(Long adminUserId, Long outboxId)` dùng `@Transactional`:
    - Lock outbox row hoặc check `status == FAILED` (từ chối ngay `PROCESSING`/`PENDING`/`DONE` để không phá worker lease/fencing).
    - Lock `MediaFile` (`findAllByIdInForUpdateOrderByIdAsc`) và gọi `MediaReferenceSafetyService.verifyBeforePhysicalDelete(media)`:
      - `REATTACHED_ACTIVE` → set `MediaFile.status = ATTACHED`, mark outbox `DONE` (hủy xóa an toàn).
      - `RETAIN_SNAPSHOT` → set `snapshotProtected = true`, `MediaFile.status = RETAINED`, mark outbox `DONE`.
      - `ABORT_REFERENCED` → giữ outbox `FAILED`, cập nhật `lastError`, trả `409 MEDIA_STILL_REFERENCED`.
      - `SAFE_TO_DELETE` → atomic conditional update `WHERE id = :id AND status = 'FAILED'` đặt `status = PENDING`, `retryCount = 0` (cấp lại full budget `outboxMaxRetries = 10` sau khi Admin đã xử lý sự cố), `nextRetryAt = now`, `claimToken = NULL`, `lockedUntil = NULL`, `lockedBy = NULL`, `lastError = NULL`.
- Repository bổ sung trong `MediaFileRepository` & `MediaDeleteOutboxRepository`:
  - Aggregate queries (`GROUP BY status`, `GROUP BY mediaType`, `GROUP BY purpose`) thay vì load entity.
  - `@EntityGraph` / `JOIN FETCH` hoặc batch fetch `owner` và `media` để tránh N+1 khi phân trang.
  - `@Modifying` conditional update `requeueFailedIfFailed(...)` trên `MediaDeleteOutboxRepository`.

---

## 8. Security và Audit design (`PROPOSED DESIGN`)

- `SecurityConfig` đã bảo vệ `/api/v1/admin/**` với `hasRole("ADMIN")`; bổ sung `@PreAuthorize("hasRole('ADMIN')")` trên `AdminMediaController`.
- Tách biệt quyền xem metadata (`AdminMediaController`) và quyền xem file `PRIVATE` (`MediaAccessService` chỉ cấp presigned URL cho chủ thể nghiệp vụ của `RETURN_EVIDENCE`/`CHAT_MEDIA`).
- Ghi structured SLF4J audit log (`ADMIN_MEDIA_OUTBOX_RETRY`, `ADMIN_MEDIA_CLEANUP_RUN`) kèm `adminUserId`, `outboxId`/`mediaId`, `outcome`; không log secrets, credentials, `uploadToken`, `claimToken`, hay signed URLs.

---

## 9. Transaction, Locking và Concurrency (`PROPOSED DESIGN`)

- `retryOutbox` không bao giờ chạm `PROCESSING` (worker lease đang giữ `claim_token` + `locked_until`), tránh ghi đè fencing token.
- Thứ tự khóa trong `retryOutbox`: `media_delete_outbox` (conditional update `status = 'FAILED'`) hoặc lock outbox -> `media_files (FOR UPDATE)` -> `verifyBeforePhysicalDelete`.
- `triggerManualCleanup` (nếu bật) dùng chung `MediaCleanupService` & `MediaDeleteOutboxService` nên nếu chạy đồng thời với `@Scheduled` job thì hai bên vẫn điều phối an toàn qua `claimForProcessing` (`claim_token` + lease).

---

## 10. Query performance và Index (`VERIFIED FROM SOURCE` + `PROPOSED DESIGN`)

- Index hiện có (`V6__add_media_management.sql`):
  - `media_files`: `uk_media_files_storage_key`, `idx_media_files_status_expires (status, expires_at)`, `idx_media_files_owner_status_created (owner_user_id, status, created_at)`.
  - `media_delete_outbox`: `uk_media_outbox_media (media_id)`, `idx_media_outbox_pending (status, next_retry_at)`, `idx_media_outbox_processing_lease (status, locked_until)`.
- **Kết luận index:** Không bắt buộc tạo migration mới ở `MEDIA-CLEANUP-03` cho quy mô MVP (các query outbox đã có index `status`, và danh sách media giới hạn page size tối đa 100). Nếu bảng `media_files` tăng lớn sau này, có thể bổ sung migration `idx_media_files_stats (status, media_type, purpose, size_bytes)` riêng.

---

## 11. Test Matrix (`PROPOSED DESIGN`)

### Bắt buộc
1. Admin gọi các endpoint `/api/v1/admin/media/**` thành công (`200`).
2. User thường (`CUSTOMER`/`SELLER`) bị từ chối `403`.
3. Chưa xác thực bị `401`.
4. `GET /stats` tính chính xác số lượng và `SUM(sizeBytes)` trên nhiều trạng thái/type/purpose/outbox.
5. `GET /media` filter (`status`, `purpose`, `mediaType`, `visibility`, `keyword`) và pagination + sort whitelist hoạt động đúng.
6. `GET /media/{mediaId}` trả metadata/links/outbox đầy đủ nhưng **không** lộ `uploadToken`, `claimToken`, hay signed URL cho `PRIVATE`.
7. `GET /outbox` filter theo `status` và pagination hoạt động đúng.
8. `POST /outbox/{id}/retry` thành công với `FAILED` khi không còn reference (đặt lại `PENDING`, `retryCount = 0`), và sau đó worker xóa được.
9. `POST /outbox/{id}/retry` từ chối `PROCESSING`, `PENDING`, `DONE` (`409`).
10. `POST /outbox/{id}/retry` khi media đã re-attach (`REATTACHED_ACTIVE`) hoặc `snapshot_protected` (`RETAIN_SNAPSHOT`) → chuyển `ATTACHED`/`RETAINED` + đóng outbox `DONE`, không xóa R2.
11. `POST /outbox/{id}/retry` khi còn tham chiếu legacy (`ABORT_REFERENCED`) → giữ `FAILED`, trả `409`.
12. `POST /outbox/{id}/retry` fail-closed khi DB verification lỗi.

### Bổ sung
13. `POST /cleanup/run` (nếu bật) không bypass grace period và `Pre-Delete Verification Gate`, không chấp nhận `storageKey` từ client.
14. N+1 query check / invalid sort param handling (`400`).

---

## 12. Risks và các quyết định cần PO phê duyệt (`NEED PO DECISION`)

1. **`NEED PO DECISION #1` – Scope của `POST /api/v1/admin/media/cleanup/run`:** Cho phép Admin trigger `MediaCleanupService` + `MediaDeleteOutboxService` ở v1 (giới hạn `batchSize`), hay chỉ cung cấp read-only (`stats`, `media`, `detail`, `outbox`) + `retry` ở v1?
2. **`NEED PO DECISION #2` – Admin Audit Log:** Ghi structured SLF4J log (không cần migration), hay tạo thêm bảng DB `admin_media_audit_logs`? (Khuyến nghị: structured SLF4J log ở `03`, giữ không cần migration mới).
3. **`NEED PO DECISION #3` – `POST /api/v1/admin/media/reconcile/dry-run`:** Có bổ sung endpoint chạy đối soát chế độ `dry-run` ở `03` hay để sang `05`?

---

## 13. Implementation Plan chia thành các bước nhỏ (`PROPOSED DESIGN`)

1. **`MEDIA-CLEANUP-03.1`:** Bổ sung aggregate/filter/fetch-join queries trong `MediaFileRepository`, `MediaDeleteOutboxRepository`, `MediaLinkRepository` và tạo DTOs trong `com.smartshop.modules.media.dto`.
2. **`MEDIA-CLEANUP-03.2`:** Triển khai `AdminMediaService` (`getStats`, `listMedia`, `getMediaDetail`, `listOutbox`, `retryOutbox`, và `triggerCleanup` nếu PO duyệt) tái sử dụng `MediaReferenceSafetyService` và `MediaCleanupService`/`MediaDeleteOutboxService`.
3. **`MEDIA-CLEANUP-03.3`:** Triển khai `AdminMediaController` (`/api/v1/admin/media`) với `@PreAuthorize("hasRole('ADMIN')")` và sort/pagination validation.
4. **`MEDIA-CLEANUP-03.4`:** Viết `AdminMediaControllerIntegrationTest` bao phủ toàn bộ Test Matrix và chạy kiểm thử.

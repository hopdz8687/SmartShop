# MEDIA-CLEANUP-03.3 – ADMIN MEDIA CONTROLLER

> **Task:** `MEDIA-CLEANUP-03.3`
> **Trạng thái:** `AWAITING PO REVIEW`
> **Phạm vi:** Triển khai `AdminMediaController` (`/api/v1/admin/media`) kết nối đúng 5 endpoints với `AdminMediaService`, kèm validation, sort whitelist, bảo mật `ROLE_ADMIN`, và `AdminMediaControllerIntegrationTest`.

---

## 1. Controller Mapping & 5 Endpoints

Controller: `backend/src/main/java/com/smartshop/modules/media/controller/AdminMediaController.java`
- `@RestController`, `@RequestMapping("/api/v1/admin/media")`, `@PreAuthorize("hasRole('ADMIN')")`, `@RequiredArgsConstructor`.
- Wrapper chuẩn: `ApiResponse.ok(message, data)`.

1. **`GET /api/v1/admin/media/stats`**
   - Gọi `adminMediaService.getStats()` → `200 OK`, `ApiResponse<AdminMediaStatsResponse>`.
2. **`GET /api/v1/admin/media`**
   - Query params: `status`, `purpose`, `mediaType`, `visibility`, `snapshotProtected`, `ownerUserId`, `keyword`, `page` (default `0`), `size` (default `20`), `sort`.
   - Gọi `adminMediaService.listMedia(...)` → `200 OK`, `ApiResponse<Page<AdminMediaItemResponse>>`.
3. **`GET /api/v1/admin/media/{mediaId}`**
   - Validate `mediaId > 0`, gọi `adminMediaService.getMediaDetail(mediaId)` → `200 OK`, `ApiResponse<AdminMediaDetailResponse>`.
4. **`GET /api/v1/admin/media/outbox`**
   - Query params: `status`, `mediaId`, `outboxId`, `page` (default `0`), `size` (default `20`), `sort`.
   - Gọi `adminMediaService.listOutbox(...)` → `200 OK`, `ApiResponse<Page<AdminMediaOutboxItemResponse>>`.
5. **`POST /api/v1/admin/media/outbox/{outboxId}/retry`**
   - Validate `outboxId > 0`, lấy `adminUserId` từ `@AuthenticationPrincipal CustomUserDetails currentUser` (không nhận từ request body/query param).
   - Gọi `adminMediaService.retryOutbox(adminUserId, outboxId)` → `200 OK`, `ApiResponse<AdminMediaOutboxRetryResponse>`.

---

## 2. Validation và Sort Whitelist

Vì `GlobalExceptionHandler` chưa xử lý `ConstraintViolationException`, Controller validate trực tiếp tham số và ném `BusinessException(HttpStatus.BAD_REQUEST, ...)` để trả `400 BAD_REQUEST` chuẩn `ApiResponse.error`:
- `page >= 0`; `1 <= size <= 100`; `mediaId > 0`; `outboxId > 0`; `ownerUserId > 0` (nếu truyền); `keyword.trim().length() <= 150`.
- Enum parsing không hợp lệ (`status`, `purpose`, `mediaType`, `visibility`) được `GlobalExceptionHandler.handleMethodArgumentTypeMismatch` xử lý thành `400 INVALID_REQUEST_PARAMETER` (không gây 500).
- **Sort whitelist:**
  - Media (`ALLOWED_MEDIA_SORT_FIELDS`): `id`, `createdAt`, `updatedAt`, `sizeBytes`, `status`, `purpose`, `mediaType`, `visibility`.
  - Outbox (`ALLOWED_OUTBOX_SORT_FIELDS`): `id`, `createdAt`, `updatedAt`, `nextRetryAt`, `retryCount`, `status`.
  - Mặc định: `createdAt DESC, id DESC`. Field ngoài whitelist trả `400 INVALID_SORT_FIELD`.

---

## 3. Security & HTTP Status / Error Mapping

- Bảo vệ kép bởi `SecurityConfig` (`/api/v1/admin/**` → `hasRole("ADMIN")`) và `@PreAuthorize("hasRole('ADMIN')")`: không token → `401`, user thường → `403`.
- Không sửa `SecurityConfig`, không expose `uploadToken`, `claimToken`, signed URL, hay R2 credentials.
- Giữ nguyên các mã lỗi từ Service: `404 MEDIA_NOT_FOUND`, `404 OUTBOX_NOT_FOUND`, `409 OUTBOX_INVALID_STATUS`, `409 MEDIA_STILL_REFERENCED`.

---

## 4. Kết quả kiểm thử

Lệnh đã chạy trên MariaDB test DB (`smartshop_test`):
`.\mvnw.cmd test "-Dtest=AdminMediaControllerIntegrationTest,AdminMediaServiceIntegrationTest"`

- Kết quả: **7 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)** (`AdminMediaControllerIntegrationTest`: 3/3, `AdminMediaServiceIntegrationTest`: 4/4).
- `git diff --check`: xác nhận sau khi hoàn tất tài liệu.

---

## 5. Vấn đề còn tồn tại

- Concurrency test chuyên sâu trên MySQL/InnoDB cho `retryOutbox` vs `attachMedia` / `claimTaskFailClosed` và verification tổng hợp thuộc `MEDIA-CLEANUP-03.4`.

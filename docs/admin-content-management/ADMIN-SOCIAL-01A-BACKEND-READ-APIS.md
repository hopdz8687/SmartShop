# ADMIN-SOCIAL-01A – ADMIN SOCIAL BACKEND READ APIs

- **Task ID:** `ADMIN-SOCIAL-01A`
- **Trạng thái:** `AWAITING PO REVIEW`
- **Tài liệu liên quan:** [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md)
- **Ngày hoàn thành:** 2026-12-08

---

## 1. Phạm vi thực hiện

Bổ sung các API đọc (Read-only) cấp `ROLE_ADMIN` cho phân hệ Social Feed:
- `GET /api/v1/admin/social/posts`: Danh sách bài đăng toàn hệ thống (bao gồm `PUBLISHED`, `HIDDEN`, `DELETED`), hỗ trợ lọc, tìm kiếm, phân trang và sắp xếp an toàn.
- `GET /api/v1/admin/social/posts/{postId}`: Chi tiết bài đăng, tác giả, thống kê tương tác, số lượng báo cáo, sản phẩm gắn thẻ và Media metadata an toàn.
- `GET /api/v1/admin/social/posts/{postId}/comments`: Danh sách bình luận dạng cây (`rootCommentId`, `parentCommentId`, `depth`, `replies`) bao gồm cả bình luận `VISIBLE`, `HIDDEN`, `DELETED`.
- Mở rộng `SocialModerationLogResponse` bổ sung `actorName` và `targetAuthorName` bằng batch-loading `User` (không N+1, giữ tương thích ngược).

**Ngoài phạm vi task này:** Admin Delete Post/Comment, thay đổi `SocialModerationAction`, Flyway migration, priority fields, thuật toán Public Feed, Frontend Admin Social, và module Media Storage/R2.

---

## 2. Source đã khảo sát

- Controller & Security: `AdminSocialModerationController.java`, `SecurityConfig.java`
- Services: `SocialModerationService.java`, `SocialPostService.java`, `SocialCommentService.java`
- Repositories: `SocialPostRepository.java`, `SocialCommentRepository.java`, `SocialReportRepository.java`, `SocialModerationLogRepository.java`, `SocialPostProductRepository.java`, `SocialPostReactionRepository.java`, `MediaLinkRepository.java`, `UserRepository.java`
- Entities & DTOs: `SocialPost.java`, `SocialComment.java`, `SocialModerationLog.java`, `SocialPostResponse.java`, `SocialCommentNodeResponse.java`, `SocialModerationLogResponse.java`, `SocialPostMediaItem.java`, `SocialPostProductItem.java`, `SocialAuthorSummary.java`
- Tests: `SocialModerationIntegrationTest.java`

---

## 3. Thiết kế API

Tất cả endpoint đặt tại `AdminSocialModerationController` (`/api/v1/admin/social`, `@PreAuthorize("hasRole('ADMIN')")`):

### 3.1. `GET /api/v1/admin/social/posts`
- **Query params:**
  - `keyword` (optional): tìm không phân biệt hoa thường trên `social_posts.content`, `users.full_name`, `users.email`, `users.username`.
  - `status` (optional `SocialPostStatus`: `PUBLISHED`, `HIDDEN`, `DELETED`): nếu bỏ trống sẽ trả **tất cả** trạng thái.
  - `authorUserId` (optional `Long`): lọc theo tác giả.
  - `hasMedia` (optional `Boolean`): lọc bài có/không có `MediaLink` (`SOCIAL_POST`) trực tiếp trong SQL.
  - `page` (default `0`, `>= 0`), `size` (default `20`, `1..50`).
  - `sort` (default `newest`): `newest` (`createdAt DESC, id DESC`), `oldest` (`createdAt ASC, id ASC`), `updated` (`updatedAt DESC, id DESC`).
- **Response:** `ApiResponse<Page<AdminSocialPostSummaryResponse>>`

### 3.2. `GET /api/v1/admin/social/posts/{postId}`
- **Response:** `ApiResponse<AdminSocialPostDetailResponse>` (trả `404 POST_NOT_FOUND` nếu không tồn tại hoặc `postId <= 0`).
- Bao gồm: `id`, `content`, `status`, `author`, `media` (`SocialPostMediaItem` chỉ gồm `mediaId`, `mediaType`, `mimeType`, `url`, `displayOrder`), `products` (`SocialPostProductItem`), `reactionCount`, `reactionBreakdown`, `commentCount`, `shareCount`, `pendingReportCount`, `totalReportCount`, `editedAt`, `createdAt`, `updatedAt`, `deletedAt`.

### 3.3. `GET /api/v1/admin/social/posts/{postId}/comments`
- **Query params:** `page` (default `0`), `size` (default `20`, `1..50`).
- **Response:** `ApiResponse<Page<AdminSocialCommentNodeResponse>>` phân trang theo bình luận gốc (`parentCommentId IS NULL`) và trả kèm toàn bộ cây `replies` (gồm cả `VISIBLE`, `HIDDEN`, `DELETED`).

### 3.4. `GET /api/v1/admin/social/moderation-logs` (cập nhật DTO)
- `SocialModerationLogResponse` bổ sung `actorName` và `targetAuthorName` (nullable, giữ nguyên `SocialModerationLogResponse.from(log)` cho tương thích ngược).

---

## 4. DTO / Repository / Service / Controller đã thay đổi

- **Tạo mới:**
  - `backend/src/main/java/com/smartshop/modules/social/dto/AdminSocialPostSummaryResponse.java`
  - `backend/src/main/java/com/smartshop/modules/social/dto/AdminSocialPostDetailResponse.java`
  - `backend/src/main/java/com/smartshop/modules/social/dto/AdminSocialCommentNodeResponse.java`
  - `backend/src/main/java/com/smartshop/modules/social/service/AdminSocialQueryService.java`
  - `backend/src/test/java/com/smartshop/modules/social/AdminSocialQueryIntegrationTest.java`
- **Cập nhật:**
  - `backend/src/main/java/com/smartshop/modules/social/dto/SocialModerationLogResponse.java`
  - `backend/src/main/java/com/smartshop/modules/social/repository/SocialPostRepository.java`
  - `backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentRepository.java`
  - `backend/src/main/java/com/smartshop/modules/social/repository/SocialReportRepository.java`
  - `backend/src/main/java/com/smartshop/modules/media/repository/MediaLinkRepository.java`
  - `backend/src/main/java/com/smartshop/modules/social/service/SocialModerationService.java`
  - `backend/src/main/java/com/smartshop/modules/social/controller/AdminSocialModerationController.java`

---

## 5. Quy tắc phân trang và lọc

- `page >= 0` (sai -> `400 INVALID_PAGE`).
- `1 <= size <= 50`, mặc định `20` (sai -> `400 INVALID_PAGE_SIZE`).
- Mọi sort đều có tie-breaker theo `id` (`DESC` hoặc `ASC`) để đảm bảo không trùng hoặc sót bản ghi giữa các trang.
- Toàn bộ lọc (`status`, `authorUserId`, `keyword`, `hasMedia`) thực hiện tại DB thông qua JPQL, không tải toàn bảng vào Java.

---

## 6. Quy tắc bảo mật

- Controller `AdminSocialModerationController` giữ `@PreAuthorize("hasRole('ADMIN')")` kết hợp `SecurityConfig` (`/api/v1/admin/**`).
- Service xác thực `adminUserId` từ `@AuthenticationPrincipal CustomUserDetails` qua `requireActiveUser(adminUserId)`.
- `CUSTOMER` và `SELLER` bị chặn với `403 Forbidden`.
- Media trả về qua `SocialPostMediaItem` dùng `storageProvider.buildPublicUrl(storageKey)`, tuyệt đối không trả `uploadToken`, `claimToken`, `storageKey` thô hay signed URL nội bộ.

---

## 7. Các quyết định kỹ thuật quan trọng

1. **Tách `AdminSocialQueryService` riêng khỏi `SocialModerationService`:** `SocialModerationService` đã dài (~850 dòng) và chuyên xử lý write/lock/moderation; tách `AdminSocialQueryService` (`@Transactional(readOnly = true)`) giúp code gọn, dễ bảo trì và không ảnh hưởng logic khóa dữ liệu hiện có.
2. **Chiến lược chống N+1:**
   - Danh sách bài đăng dùng `@EntityGraph(attributePaths = {"authorUser"})` + 2 batch query `COUNT` cho `MediaLink` và `SocialReport`.
   - Danh sách bình luận phân trang theo root comment, tải toàn bộ descendants của trang hiện tại bằng 1 query (`findByPostIdAndRootCommentIdInOrderByDepthAscCreatedAtAscIdAsc`), rồi batch-load `User`, `MediaLink`, và `SocialReport` theo `IN :ids`.
   - `getModerationLogs` batch-load `User` qua `userRepository.findAllById(...)`.
3. **Không làm thay đổi trạng thái/dữ liệu:** Toàn bộ API mới chỉ đọc (`readOnly = true`), không sửa `commentCount`, không đổi `status`, không đụng `MediaDeleteOutbox`.

### 7.4. Follow-up: Nhất quán điều kiện Media hợp lệ (`hasMedia`, `mediaCount`, Detail)
- **Invariant Media hợp lệ của Social Post:** `ml.entityType = SOCIAL_POST` AND `ml.media.visibility = PUBLIC` AND `ml.media.purpose = SOCIAL_POST` AND `ml.media.status = ATTACHED`.
- **Nguyên nhân sai lệch ban đầu:** `MediaLinkService.attachMedia` kiểm tra `purpose` tương thích (`SOCIAL_POST`) và đặt `status = ATTACHED`, nhưng không chặn `visibility = PRIVATE`; đồng thời dữ liệu bất thường/legacy có thể tồn tại `MediaLink` trỏ tới `MediaFile` không ở trạng thái `ATTACHED`. Trước follow-up, `SocialPostRepository.findAllForAdmin` chỉ kiểm tra tồn tại `MediaLink` (`entityType = SOCIAL_POST`), trong khi `mediaCount` và `media` (chi tiết) dùng `MediaLinkRepository.countEntityMediaLinksByEntityIds` / `findEntityMediaLinksByEntityIds` có lọc đủ `PUBLIC + SOCIAL_POST + ATTACHED`.
- **Khắc phục:** Đồng bộ `EXISTS` / `NOT EXISTS` trong `SocialPostRepository.findAllForAdmin` dùng cùng điều kiện `PUBLIC + SOCIAL_POST + ATTACHED`.

---

## 8. Test cases và kết quả thực tế

File test mới: `AdminSocialQueryIntegrationTest.java` (6 test methods bao phủ toàn bộ 11 yêu cầu kiểm thử):
1. `customerAndSellerCannotAccessAdminSocialReadEndpoints`: xác nhận `CUSTOMER` và `SELLER` nhận `403` trên cả 3 endpoint mới.
2. `adminListPostsIncludesAllStatusesAndFiltersAccurately`: xác nhận Admin xem được `PUBLISHED`, `HIDDEN`, `DELETED`; lọc `status`, `authorUserId`, `keyword`, `hasMedia=true/false`, `mediaCount`, `pendingReportCount`.
3. `paginationIsStableAndRejectsOversizedPage`: xác nhận phân trang `sort=oldest` qua 2 trang không trùng/sót và `size=51` trả `400 INVALID_PAGE_SIZE`.
4. `nonExistentPostReturns404AndDetailExposesSafeMetadataOnly`: xác nhận `404 POST_NOT_FOUND` và response không chứa `uploadToken`, `claimToken`, `signedUrl`.
5. `adminCommentsReturnFullTreeIncludingHiddenAndDeletedWithoutMutatingCommentCount`: xác nhận cây comment giữ nguyên cấu trúc đa tầng (`VISIBLE` -> `HIDDEN` -> `DELETED`), có media metadata, không làm sai lệch `commentCount`.
6. `moderationLogsIncludeActorNameAndTargetAuthorName`: xác nhận `actorName` và `targetAuthorName` được điền đúng.

Kết quả chạy thực tế:
- `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop" "-Dtest=AdminSocialQueryIntegrationTest,SocialModerationIntegrationTest"`: **11/11 pass** (`BUILD SUCCESS`).
- `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop" "-Dtest=*Social*IntegrationTest"`: **64/64 pass** (`BUILD SUCCESS`, bao gồm `SocialUpgradeFoundationIntegrationTest`, `AdminSocialQueryIntegrationTest` (7/7), `SocialCommentIntegrationTest`, `SocialCommentReactionIntegrationTest`, `SocialModerationIntegrationTest`, `SocialPostIntegrationTest`, `SocialPostMediaIntegrationTest`, `SocialProductTaggingIntegrationTest`, `SocialRankedFeedIntegrationTest`, `SocialReactionIntegrationTest`, `SocialShareIntegrationTest`).

---

## 9. Các điểm chưa triển khai và lý do

- **`priorityOnly`, `most_reported`, `most_engaged`:** Chưa triển khai vì chưa có cột priority trên `social_posts` (chờ PO duyệt schema migration ở Master Plan) và chưa có yêu cầu sort theo report count trên `SocialPostRepository`.
- **Admin Delete Post/Comment:** Theo giới hạn task, chờ PO phê duyệt mở rộng `SocialModerationAction` và audit log.

---

## 10. Rủi ro còn lại

- Khi 1 root comment có số lượng replies quá lớn, việc tải toàn bộ descendants của `size` root comments trên 1 trang có thể trả payload lớn; có thể giới hạn `size` nhỏ hơn ở UI (ví dụ `10` hoặc `20`) khi hiển thị cây comment.

---

## 11. Checklist nghiệm thu

- [x] `GET /api/v1/admin/social/posts` hoạt động với `keyword`, `status`, `authorUserId`, `hasMedia`, `page`, `size <= 50`, `sort`.
- [x] `GET /api/v1/admin/social/posts/{postId}` trả chi tiết đầy đủ và an toàn Media metadata.
- [x] `GET /api/v1/admin/social/posts/{postId}/comments` trả cây bình luận gồm `VISIBLE`/`HIDDEN`/`DELETED`.
- [x] `SocialModerationLogResponse` có `actorName` và `targetAuthorName`.
- [x] Integration tests pass, không sửa migration/Public Feed/Media Storage.

# ADMIN-SOCIAL-01B – BACKEND WRITE APIs (ADMIN DELETE + PIN/PRIORITY)

- **Task ID:** `ADMIN-SOCIAL-01B`
- **Trạng thái:** `AWAITING PO REVIEW`
- **Tài liệu liên quan:** [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md), [ADMIN-SOCIAL-01A-BACKEND-READ-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-01A-BACKEND-READ-APIS.md)
- **Ngày hoàn thành:** 2026-12-08

---

## 1. Source Audit trước khi triển khai

- `V14__add_social_feed.sql`: `social_moderation_logs.action` là `VARCHAR(40) NOT NULL` (không có CHECK constraint trên `action`), `status_before`/`status_after` là `VARCHAR(20) NOT NULL`, `reason` là `VARCHAR(1000) NULL`.
- `SocialPost.java` & `SocialComment.java`: sử dụng `SocialPostStatus` (`PUBLISHED`, `HIDDEN`, `DELETED`) và `SocialCommentStatus` (`VISIBLE`, `HIDDEN`, `DELETED`).
- `SocialPostController.java` & `SocialPostService.java`: `GET /api/v1/social/feed` nhận `authorUserId` (nullable), và `GET /api/v1/social/posts/me` trả bài đăng cá nhân. Khi `authorUserId == null` là Global Public Feed (`RANKED`/`LATEST`); khi `authorUserId != null` hoặc `/posts/me` là Profile feed.
- `MediaLinkService.java`: `detachAllMediaForCascadeCleanup(entityType, entityIds)` xóa `media_links`, giữ `ATTACHED` nếu còn liên kết khác, chuyển `RETAINED` nếu `snapshotProtected == true`, và đưa vào `MediaDeleteOutbox` (`PENDING`) nếu đủ điều kiện để Pre-Delete Verification Gate kiểm tra trước khi xóa R2.

---

## 2. API Design (yêu cầu `@PreAuthorize("hasRole('ADMIN')")`)

1. **`DELETE /api/v1/admin/social/posts/{postId}`** (body optional `{ reason }`)
   - Trả `ApiResponse<SocialModerationLogResponse>` (`action = ADMIN_DELETE_POST`).
   - Lỗi: `404 POST_NOT_FOUND`, `409 POST_ALREADY_DELETED`, `400 MODERATION_NOTE_TOO_LONG`.
2. **`DELETE /api/v1/admin/social/comments/{commentId}`** (body optional `{ reason }`)
   - Trả `ApiResponse<SocialModerationLogResponse>` (`action = ADMIN_DELETE_COMMENT`).
   - Lỗi: `404 COMMENT_NOT_FOUND`, `404 POST_NOT_FOUND`, `409 POST_ALREADY_DELETED`, `409 COMMENT_ALREADY_DELETED`.
3. **`PUT /api/v1/admin/social/posts/{postId}/pin`** (body `{ pinned, priorityUntil?, clearPriorityUntil?, reason? }`)
   - Trả `ApiResponse<AdminSocialPostPriorityResponse>` (`PIN_POST` / `UNPIN_POST`).
4. **`PUT /api/v1/admin/social/posts/{postId}/priority`** (body `{ pinned?, priorityLevel? (0..1000), priorityUntil?, clearPriorityUntil?, reason? }`)
   - Trả `ApiResponse<AdminSocialPostPriorityResponse>` (`UPDATE_PRIORITY`).
5. **`POST /api/v1/admin/social/posts/{postId}/priority/reset`** (body optional `{ reason }`)
   - Đặt `pinned = false`, `priorityLevel = 0`, `priorityUntil = null`, trả `ApiResponse<AdminSocialPostPriorityResponse>` (`RESET_PRIORITY`).

*(Các DTO đọc `AdminSocialPostSummaryResponse` và `AdminSocialPostDetailResponse` cũng được bổ sung `pinned`, `priorityLevel`, `priorityUntil`, `priorityActive`.)*

---

## 3. Database Changes / Migration

Tạo migration mới: `backend/src/main/resources/db/migration/V24__add_social_post_pin_priority.sql`
- Thêm vào `social_posts`:
  - `is_pinned TINYINT(1) NOT NULL DEFAULT 0`
  - `priority_level INT NOT NULL DEFAULT 0` + `CHECK (priority_level >= 0 AND priority_level <= 1000)`
  - `priority_until DATETIME(3) NULL`
  - `priority_updated_at DATETIME(3) NULL`
  - `priority_updated_by BIGINT NULL` + FK `fk_social_posts_priority_updated_by -> users(id)`
  - Index `idx_social_posts_feed_priority (status, deleted_at, is_pinned, priority_level, priority_until, created_at, id)`
- **Rollback/Forward note:** Dữ liệu cũ tự động nhận giá trị mặc định `is_pinned=0`, `priority_level=0`, `priority_until=NULL` không mất dữ liệu; rollback bằng cách drop index, FK, CHECK và 5 cột mới trên `social_posts`.

---

## 4. Chính sách Delete & Tích hợp Media Cleanup

- **Admin Delete Post:** Soft Delete (`status = DELETED`, `deletedAt = now`), đồng thời clear `pinned = false`, `priorityLevel = 0`, `priorityUntil = null`. Khóa `social_posts -> social_comments (id ASC)`, gọi `mediaLinkService.detachAllMediaForCascadeCleanup(SOCIAL_POST, [postId])` và `(SOCIAL_COMMENT, commentIds)` **trước** khi chuyển trạng thái `DELETED`. Giữ nguyên toàn bộ `social_reports` và `social_moderation_logs`.
- **Admin Delete Comment:** Khóa `social_posts -> root tree (id ASC)`. Thu thập toàn bộ subtree chưa `DELETED` (`VISIBLE` + `HIDDEN`), gọi `detachAllMediaForCascadeCleanup(SOCIAL_COMMENT, deletedCommentIds)`, đánh dấu `DELETED`, xóa `hiddenByLogId = null`, chỉ trừ `post.commentCount` theo đúng số node đang `VISIBLE` (không trừ trùng node đã `HIDDEN`).
- **An toàn R2:** Tuyệt đối không gọi `StorageProvider.deleteObject()` trực tiếp; mọi file `snapshotProtected` chuyển `RETAINED`, file chưa bảo vệ/không còn liên kết vào `MediaDeleteOutbox` chờ Pre-Delete Verification Gate.

---

## 5. Pin / Priority & Feed Sorting Behavior

- **Validation:** `priorityLevel` trong `0..1000`; `priorityUntil` (nếu có) phải ở tương lai (`> now`); từ chối ghim/nâng ưu tiên bài `HIDDEN` (`409 POST_HIDDEN_CANNOT_PRIORITIZE`) hoặc `DELETED` (`409 POST_ALREADY_DELETED`).
- **Audit Log:** Mở rộng `SocialModerationAction` thêm `ADMIN_DELETE_POST`, `ADMIN_DELETE_COMMENT`, `PIN_POST`, `UNPIN_POST`, `UPDATE_PRIORITY`, `RESET_PRIORITY`. Mọi thao tác Pin/Priority/Reset lưu `before[pinned,level,until] -> after[pinned,level,until]` + `reason` vào `social_moderation_logs`.
- **Feed Sorting (`SocialPostRepository` & `SocialPostService`):**
  - Chỉ áp dụng cho Global Public Feed (`authorUserId == null`) ở cả `RANKED` và `LATEST`; **không** áp dụng cho Profile feed (`authorUserId != null` hoặc `/posts/me`).
  - Điều kiện hết hạn kiểm tra trực tiếp trong SQL/JPQL (`priority_until IS NULL OR priority_until > :now`): khi hết hạn mất hiệu lực ngay lập tức mà không cần cron job.
  - Sắp xếp tại DB trước `LIMIT/OFFSET`: nhóm `effectivePinned DESC` -> `effectivePriority DESC` -> thuật toán `RANKED` (hoặc `createdAt DESC` của `LATEST`) -> `id DESC`.

---

## 6. Security

- Tất cả endpoint nằm trong `AdminSocialModerationController` với `@PreAuthorize("hasRole('ADMIN')")`.
- Lấy `adminUserId` từ `@AuthenticationPrincipal CustomUserDetails` và xác thực `requireActiveUser(adminUserId)`.
- `CUSTOMER` và `SELLER` bị chặn (`403 Forbidden`).

---

## 7. Test Cases & Kết quả thực tế

File test mới: `AdminSocialWriteIntegrationTest.java` (5 integration test suites):
1. `customerAndSellerCannotCallAdminWriteEndpoints`: chặn `CUSTOMER`/`SELLER` (`403`).
2. `adminDeletePostSoftDeletesPreservesReportsLogsAndEnqueuesSafeMediaCleanup`: test `404`, `200 ADMIN_DELETE_POST`, `409` lặp lại, bảo tồn reports/logs, detach media + `PENDING_DELETE` + `MediaDeleteOutbox`, giữ `RETAINED` cho `snapshotProtected`, `verify(storageProvider, never()).deleteObject(...)`.
3. `adminDeleteCommentHandlesSubtreeCommentCountMediaAndConcurrency`: test xóa comment có con `VISIBLE` + `HIDDEN` + media, đồng thời 2 Admin xóa cùng lúc (`200` + `409`), `commentCount` giảm đúng 1 lần.
4. `pinPriorityValidationResetAndAuditLogWorkCorrectly`: test validation `0..1000`, `priorityUntil` quá khứ, bài `HIDDEN` không cho pin, pin/priority/reset, kiểm tra `social_moderation_logs`.
5. `rankedAndLatestFeedsRespectPinPriorityExpiryAndLeaveProfileFeedUnchanged`: test `RANKED`, `LATEST`, hết hạn `priorityUntil`, ẩn `HIDDEN`, và Profile feed (`authorUserId`) giữ nguyên thứ tự thời gian.
6. `latestFeedPaginationWithPinPriorityHasNoDuplicatesOrMissingPosts` (**Follow-up**): gọi `GET /api/v1/social/feed?sort=LATEST&page=0&size=2` và `page=1&size=2` (cùng các trang tiếp theo nếu DB có sẵn dữ liệu nền), kiểm chứng thứ tự ghim/ưu tiên, bài hết hạn `priorityUntil` rơi về nhóm thường, `totalElements`/`totalPages` chính xác, không trùng ID giữa các trang, không sót bài hợp lệ, không lộ `HIDDEN`/`DELETED`.
7. `rankedFeedPaginationWithPinPriorityRespectsRankingTieBreakerAndCutoff` (**Follow-up**): gọi `GET /api/v1/social/feed?sort=RANKED&page=0&size=2` và `page=1&size=2`, kiểm chứng nhóm ghim > không ghim, `priorityLevel` cao > thấp, tie-breaker theo điểm `RANKED` (`reactionCount` 25 > 0) khi cùng `pinned`/`priorityLevel`, bài ngoài cutoff 30 ngày nhưng còn hiệu lực ghim vẫn hiển thị còn bài hết hạn ngoài cutoff bị loại, `totalElements`/`totalPages` chính xác, không trùng ID giữa các trang, không lộ `HIDDEN`/`DELETED`.

Kết quả chạy thực tế:
- `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop" "-Dtest=AdminSocialWriteIntegrationTest,SocialPostIntegrationTest"`: **11/11 pass** (`AdminSocialWriteIntegrationTest` **7/7**, `SocialPostIntegrationTest` **4/4** — `BUILD SUCCESS`).
- `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop" "-Dtest=*Social*IntegrationTest"`: **70/71 pass** (`AdminSocialWriteIntegrationTest` **7/7 pass**, `AdminSocialQueryIntegrationTest` **7/7 pass**, và các test Social khác pass; riêng `SocialPostIntegrationTest.feedOrderingVisibilityAndMyPostsAccessControl` fail 1 case khi chạy chung suite do có các bài `PUBLISHED` tồn dư từ các test chạy trước đó với `created_at > now - 2m` đẩy `pOld` ra khỏi trang `size=10` đầu tiên — không phải lỗi từ code `ADMIN-SOCIAL-01B`).
- `.\mvnw.cmd package -DskipTests -o "-Daether.syncContext.named.factory=noop"`: **`BUILD SUCCESS`**.

---

## 8. Giới hạn còn lại

- Chưa triển khai giao diện Frontend cho Delete và Pin/Priority (thuộc task sau khi PO duyệt `ADMIN-SOCIAL-01B`).
- Chưa chạy kiểm thử trình duyệt/E2E (`ADMIN-SOCIAL-03`).

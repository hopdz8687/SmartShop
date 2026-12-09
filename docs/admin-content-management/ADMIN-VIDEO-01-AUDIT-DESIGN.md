# ADMIN-VIDEO-01 – AUDIT & DESIGN ADMIN VIDEO MANAGEMENT

- **Task ID:** `ADMIN-VIDEO-01`
- **Loại task:** Audit & Design Only (không sửa source code, không tạo migration)
- **Trạng thái:** `AWAITING PO REVIEW`
- **Branch đối chiếu:** `main` (migration mới nhất hiện có: `V24__add_social_post_pin_priority.sql`)
- **Ngày lập:** 2026-12-09

> **Quy ước nhãn bằng chứng:**
> - `[ĐÃ XÁC MINH TỪ SOURCE]`: Xác nhận trực tiếp từ mã nguồn hoặc migration trên branch `main`.
> - `[ĐỀ XUẤT THIẾT KẾ]`: Phương án kiến trúc/API/schema/UI đề xuất, chưa triển khai.
> - `[CẦN PO PHÊ DUYỆT]`: Điểm cần Project Owner chốt trước khi triển khai code.

---

## 1. Executive Summary

- `[ĐÃ XÁC MINH TỪ SOURCE]` Phân hệ Short Video (`com.smartshop.modules.video` và `frontend/src/features/video/`) hiện đã hoàn chỉnh các luồng người dùng (`CUSTOMER`/`SELLER`) và public feed, nhưng **chưa có bất kỳ API Admin (`/api/v1/admin/videos/**`), bảng audit log, cơ chế Pin/Priority hay giao diện `/admin/videos` nào**.
- `[ĐÃ XÁC MINH TỪ SOURCE]` Khác với Social Feed (`Soft Delete`), Video và Video Comment hiện đang dùng **Hard Delete** thực sự trên DB (`video_likes` → `video_comment_likes` → `video_comments` replies → root comments → `videos`), kết hợp `MediaLinkService.detachAllMediaForCascadeCleanup` để đưa file vào `MediaDeleteOutbox`.
- `[ĐỀ XUẤT THIẾT KẾ]` Thiết kế này bám sát các quyết định PO đã chốt (Hard Delete cho Video/Comment, Pin/Priority kết hợp `is_pinned` + `priority_level` `0..1000` + `priority_until`, bảng `video_moderation_logs` riêng, tách biệt khỏi Product/Social/Media Storage) và giải quyết triệt để bài toán nâng cấp **Keyset Cursor Pagination** của Public Video Feed mà không làm hỏng client đang dùng.

---

## 2. Hiện trạng kiến trúc Video

- `[ĐÃ XÁC MINH TỪ SOURCE]` **Backend (`backend/src/main/java/com/smartshop/modules/video/`):**
  - Controller duy nhất: `VideoController` (`@RequestMapping("/api/v1")`), không có `@PreAuthorize`, phân quyền qua `SecurityConfig.java`.
  - Services: `VideoService` (feed, detail, my/user videos, publish, deleteVideo), `VideoInteractionService` (like/unlike video, comments, replies, create/delete comment, like/unlike comment).
  - Repositories: `VideoRepository`, `VideoCommentRepository`, `VideoLikeRepository`, `VideoCommentLikeRepository`.
  - Entities: `Video`, `VideoComment`, `VideoLike`, `VideoCommentLike`. Không có enum trạng thái hay bảng moderation log.
- `[ĐÃ XÁC MINH TỪ SOURCE]` **Frontend (`frontend/src/features/video/`):**
  - `videoApi.js`, `useVideos.js` (`useInfiniteQuery` với `videoKeys.feed(size)` truyền `cursor`), `VideoFeedPage.jsx`, `VideoDetailPage.jsx`, `MyVideosPage.jsx`, `VideoCreatePage.jsx`, `DeleteVideoDialog.jsx`, `VideoCommentsPanel.jsx`, `VideoCommentItem.jsx`.
  - `AppRouter.jsx` và `navigationConfig.js` chưa có route `/admin/videos`.

---

## 3. Sơ đồ quan hệ Entity / Database

`[ĐÃ XÁC MINH TỪ SOURCE]` (theo `V9__add_video_shopping.sql` và `V15__add_social_upgrade_foundation.sql`):
- **`videos`**: `id` (PK), `user_id` (FK → `users.id`), `product_id` (nullable FK → `products.id`), `caption` (`VARCHAR(2000)`), `created_at` (`DATETIME(3)`), `updated_at` (`DATETIME(3)`).
  - Indexes: `idx_videos_feed_created_id (created_at, id)`, `idx_videos_user_created_id (user_id, created_at, id)`, `idx_videos_product (product_id)`.
- **`video_likes`**: `id` (PK), `video_id` (FK → `videos.id`), `user_id` (FK → `users.id`), unique `(video_id, user_id)`.
- **`video_comments`**: `id` (PK), `video_id` (FK → `videos.id`), `user_id` (FK → `users.id`), `parent_comment_id` (nullable self-FK → `video_comments.id`), `depth` (`INT`, `CHECK (depth IN (0, 1))`), `content` (`VARCHAR(1000)`), `created_at`, `updated_at`.
- **`video_comment_likes`**: `id` (PK), `comment_id` (FK → `video_comments.id`), `user_id` (FK → `users.id`), unique `(comment_id, user_id)`.
- **Media (`V6`):** `media_links` tham chiếu logic (`entity_type = 'VIDEO'` hoặc `'VIDEO_COMMENT'`, `entity_id`), **không có FK vật lý** tới `videos` hay `video_comments`.
- **Rà soát FK toàn DB (`V1`–`V24`):** `[ĐÃ XÁC MINH TỪ SOURCE]` Chỉ có `video_likes` và `video_comments` giữ FK tới `videos`; không có bảng đơn hàng (`order_items`), thanh toán hay review nào tham chiếu `videos`. Do đó **Hard Delete `videos` không gây vi phạm FK hay mất dữ liệu giao dịch/đơn hàng**.

---

## 4. Luồng tạo, đọc, sửa và xóa Video hiện tại

- `[ĐÃ XÁC MINH TỪ SOURCE]` **Tạo Video (`POST /api/v1/videos`):** `VideoService.publishVideo` kiểm tra `MediaType.VIDEO` (`VIDEO_SHOPPING`), gắn `product` nếu hợp lệ công khai, lưu `Video` và gọi `mediaLinkService.attachMedia(publisherUserId, VIDEO, saved.getId(), ...)`. Không có API sửa Video.
- `[ĐÃ XÁC MINH TỪ SOURCE]` **Đọc Video:**
  - Public Feed (`GET /api/v1/videos/feed`), Public Detail (`GET /api/v1/videos/{videoId}`), My Videos (`GET /api/v1/users/me/videos`), User Videos (`GET /api/v1/users/{userId}/videos`).
  - `hydrateVideos` batch-load `MediaLink` (`PUBLIC`, `VIDEO_SHOPPING`, `ATTACHED`), like counts, comment counts (`videoCommentRepository.countByVideoIdIn`), likedByMe, và product info (không N+1).
- `[ĐÃ XÁC MINH TỪ SOURCE]` **Xóa Video hiện tại (`DELETE /api/v1/videos/{videoId}` → `VideoService.deleteVideo`):**
  1. `videoRepository.lockByIdForUpdate(videoId)` (`404 VIDEO_NOT_FOUND` nếu không tồn tại).
  2. Kiểm tra `video.getUser().getId().equals(actorUserId)` (`403 ACCESS_DENIED` nếu khác).
  3. Gọi `mediaLinkService.detachMedia(actorUserId, MediaEntityType.VIDEO, videoId, mediaIds)` → **lưu ý quan trọng:** `detachMedia` khóa và kiểm tra lại ownership `actorUserId`, nên **Admin không thể gọi trực tiếp `detachMedia(adminId, ...)`**.
  4. Tìm `commentIds = videoCommentRepository.findIdsByVideoIdOrderByIdAsc(videoId)` và gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIds)`.
  5. Hard delete theo thứ tự: `videoLikeRepository.deleteByVideoId` → `videoCommentLikeRepository.deleteByVideoId` → `videoCommentRepository.deleteRepliesByVideoId` → `videoCommentRepository.deleteByVideoId` → `videoRepository.delete(video)` + `flush()`.

---

## 5. Luồng Comment, Reply và Interaction

- `[ĐÃ XÁC MINH TỪ SOURCE]` **Cấu trúc cây:** Hỗ trợ tối đa 1 cấp reply (`depth IN (0, 1)` theo `V15` CHECK constraint). `createComment` khóa `videos FOR UPDATE` trước, sau đó khóa `parentComment` (nếu reply) và kiểm tra `parent.parentCommentId == null && parent.depth == 0`.
- `[ĐÃ XÁC MINH TỪ SOURCE]` **Không có cột `comment_count` lưu trữ trên `videos`:** Số lượng bình luận (`commentCount`) và `replyCount` được tính động bằng `COUNT` (`countByVideoIdIn`, `countDirectRepliesByParentIds`). Do đó khi xóa cứng comment/replies trong DB, `commentCount` và `replyCount` tự động phản ánh chính xác mà không có nguy cơ lệch counter lưu trữ.
- `[ĐÃ XÁC MINH TỪ SOURCE]` **Xóa Comment hiện tại (`VideoInteractionService.deleteComment`):**
  - Khóa `comment` (`lockByIdForUpdate`), kiểm tra `videoId` và `comment.user.id == userId`.
  - Nếu là comment gốc (`parentCommentId == null`), khóa toàn bộ replies (`lockByParentCommentIdOrderByIdAsc`) và gom vào `commentIdsToDelete`.
  - Gọi `detachAllMediaForCascadeCleanup(VIDEO_COMMENT, commentIdsToDelete)`, xóa `video_comment_likes`, xóa replies (`deleteByIdIn`), xóa comment.
  - **Điểm cần lưu ý về lock order:** `createComment` khóa `videos` → `video_comments`, trong khi `deleteComment` hiện tại khóa `video_comments` trước. Ở luồng Admin Delete Comment, nên khóa `videos` (`lockByIdForUpdate`) trước khi khóa `video_comments` để đồng bộ lock order với `createComment` và `deleteVideo`.

---

## 6. Public Video Feed và Keyset Cursor hiện tại

- `[ĐÃ XÁC MINH TỪ SOURCE]` `VideoService.getPublicFeed(cursor, size, viewerUserId)`:
  - `size` mặc định `6`, tối đa `20` (`resolveBoundedSize`).
  - Query `findFeedFirstPage` / `findFeedAfterCursor` sắp xếp theo `ORDER BY v.createdAt DESC, v.id DESC`.
  - Fetch `size + 1` dòng để xác định `hasNext`.
  - Cursor hiện tại: `Base64URL(createdAt.toString() + "|" + id)` (không padding).
  - Frontend (`useVideoFeed` trong `useVideos.js`) dùng `useInfiniteQuery` với `initialPageParam: null`, `getNextPageParam: (lastPage) => (lastPage?.hasNext ? lastPage.nextCursor : undefined)`.

---

## 7. Media Cleanup và R2 Safety

- `[ĐÃ XÁC MINH TỪ SOURCE]` Bắt buộc tái sử dụng:
  1. **Xóa bản ghi nghiệp vụ:** Xóa dòng trong `videos` / `video_comments` (và likes).
  2. **Xóa liên kết Media (`MediaLinkService.detachAllMediaForCascadeCleanup`):** Xóa `media_links` cho `VIDEO` và `VIDEO_COMMENT` (bỏ qua kiểm tra ownership tác giả, khóa `media_files` theo `id ASC`).
  3. **Đưa Media vào Outbox:** Nếu không còn `MediaLink` nào khác và `snapshotProtected == false`, `MediaFile` chuyển `PENDING_DELETE` và tạo bản ghi `MediaDeleteOutbox` (`PENDING`, `nextRetryAt = now + deleteGraceMinutes`). Nếu `snapshotProtected == true` → chuyển `RETAINED`.
  4. **Pre-Delete Verification Gate (`MediaReferenceSafetyService.verifyBeforePhysicalDelete`):** Worker `MediaDeleteOutboxService` kiểm tra lại `media_links`, `snapshotProtected`, và legacy tables (`order_items`, `product_images`, `users`, `stores`, `return_requests`) trước khi gọi `storageProvider.deleteObject()`.
  5. **Xóa vật lý R2:** Chỉ diễn ra bất đồng bộ tại worker sau khi qua Safety Gate. Không gọi R2 từ Controller, Service Video hay Frontend.

---

## 8. Thiết kế Admin Video APIs

`[ĐỀ XUẤT THIẾT KẾ]` Đặt tại `AdminVideoController` (`/api/v1/admin/videos`, `@PreAuthorize("hasRole('ADMIN')")`):

| Method & URL | Query / Request Body | Response DTO | Validation & Errors | Side Effects |
|---|---|---|---|---|
| `GET /api/v1/admin/videos` | `keyword?`, `userId?`, `productId?`, `pinnedOnly?`, `page=0`, `size=20 (max 50)`, `sort=newest\|oldest\|priority` | `Page<AdminVideoSummaryResponse>` | `page >= 0`, `1 <= size <= 50` (`INVALID_PAGE`, `INVALID_PAGE_SIZE`, `INVALID_SORT`) | Read-only; batch load media, counts, product, publisher |
| `GET /api/v1/admin/videos/{videoId}` | Path `videoId` | `AdminVideoDetailResponse` | `videoId > 0`, `404 VIDEO_NOT_FOUND` | Read-only; đầy đủ metadata + pin/priority + safe media URL |
| `GET /api/v1/admin/videos/{videoId}/comments` | Path `videoId`, `page=0`, `size=20 (max 50)` | `Page<VideoCommentResponse>` (hoặc `AdminVideoCommentResponse`) | `404 VIDEO_NOT_FOUND` | Read-only; phân trang root comments + replies |
| `DELETE /api/v1/admin/videos/{videoId}` | Body optional `{ reason? }` (max 1000) | `VideoModerationLogResponse` | `404 VIDEO_NOT_FOUND`, `400 MODERATION_NOTE_TOO_LONG` | Ghi `ADMIN_DELETE_VIDEO` log trước khi xóa; detach `VIDEO` + `VIDEO_COMMENT` media; hard delete likes, comments, video |
| `DELETE /api/v1/admin/videos/{videoId}/comments/{commentId}` | Body optional `{ reason? }` (max 1000) | `VideoModerationLogResponse` | `404 VIDEO_NOT_FOUND` / `VIDEO_COMMENT_NOT_FOUND` | Ghi `ADMIN_DELETE_COMMENT` log; detach `VIDEO_COMMENT` media; hard delete likes, replies, comment |
| `PUT /api/v1/admin/videos/{videoId}/priority` | `{ pinned?, priorityLevel? (0..1000), priorityUntil?, clearPriorityUntil?, reason? }` | `AdminVideoPriorityResponse` | `0 <= priorityLevel <= 1000`, `priorityUntil > now` (`INVALID_PRIORITY_LEVEL`, `INVALID_PRIORITY_UNTIL`) | Cập nhật pin/priority + ghi `PIN_VIDEO`/`UNPIN_VIDEO`/`UPDATE_PRIORITY` vào `video_moderation_logs` |
| `POST /api/v1/admin/videos/{videoId}/priority/reset` | Body optional `{ reason? }` | `AdminVideoPriorityResponse` | `404 VIDEO_NOT_FOUND` | Đặt `isPinned=false, priorityLevel=0, priorityUntil=null` + ghi `RESET_PRIORITY` log |
| `GET /api/v1/admin/videos/moderation-logs` | `targetType?`, `targetId?`, `actorUserId?`, `action?`, `page=0`, `size=20` | `Page<VideoModerationLogResponse>` | `page >= 0`, `1 <= size <= 50` | Read-only; batch load `actorName` & `targetAuthorName` |

---

## 9. Thiết kế Hard Delete Video và Comment

- `[ĐỀ XUẤT THIẾT KẾ]` **Admin Hard Delete Video (`@Transactional`):**
  1. Xác thực `admin = requireActiveUser(adminUserId)` từ `CustomUserDetails`.
  2. Khóa `Video video = videoRepository.lockByIdForUpdate(videoId)` (`404 VIDEO_NOT_FOUND`).
  3. Chụp snapshot metadata ngắn trước khi xóa (caption truncated 200 chars, `publisherUserId`, `productId`) để lưu vào `video_moderation_logs` (`action = ADMIN_DELETE_VIDEO`).
  4. Lưu `VideoModerationLog` **trước** (hoặc trong cùng transaction) với `targetType = VIDEO`, `targetId = videoId`, `targetAuthorUserId = video.getUser().getId()`, `actorUser = admin`, `beforeState`, `afterState = "DELETED"`, `reason`. *(Lưu ý: `video_moderation_logs.target_id` không đặt FK tới `videos`, nên bản ghi log vẫn tồn tại sau khi `videos` bị xóa!)*
  5. Khóa danh sách comment IDs thuộc video (`SELECT vc.id FROM video_comments vc WHERE vc.video_id = :videoId ORDER BY vc.id ASC FOR UPDATE`).
  6. Gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO, List.of(videoId))` và nếu `!commentIds.isEmpty()`, gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIds)`.
  7. Xóa DB theo đúng thứ tự FK: `videoLikeRepository.deleteByVideoId(videoId)` → `videoCommentLikeRepository.deleteByVideoId(videoId)` → `videoCommentRepository.deleteRepliesByVideoId(videoId)` → `videoCommentRepository.deleteByVideoId(videoId)` → `videoRepository.delete(video)` + `flush()`.
- `[ĐỀ XUẤT THIẾT KẾ]` **Admin Hard Delete Comment (`@Transactional`):**
  1. Khóa `Video` (`lockByIdForUpdate(videoId)`) → khóa `VideoComment` (`lockByIdForUpdate(commentId)`), kiểm tra thuộc `videoId`.
  2. Nếu là comment gốc (`parentCommentId == null`), khóa toàn bộ replies (`lockByParentCommentIdOrderByIdAsc(commentId)`).
  3. Lưu `VideoModerationLog` (`action = ADMIN_DELETE_COMMENT`, `targetType = VIDEO_COMMENT`, `targetId = commentId`, `beforeState` gồm content preview & số replies bị xóa).
  4. Gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIdsToDelete)`.
  5. Xóa `videoCommentLikeRepository.deleteByCommentIdIn(commentIdsToDelete)` → `deleteByIdIn(replyIds)` → `delete(comment)` + `flush()`.

---

## 10. Thiết kế Pin / Priority và Feed Ordering

- `[ĐỀ XUẤT THIẾT KẾ]` Áp dụng trên `videos`: `is_pinned` (`TINYINT(1)`), `priority_level` (`INT`, `0..1000`), `priority_until` (`DATETIME(3) NULL`), `priority_updated_at`, `priority_updated_by`.
- **Thứ tự Public Video Feed (`GET /api/v1/videos/feed`):**
  - Tính tại thời điểm truy vấn `:now`:
    - `effectivePinned = CASE WHEN v.is_pinned = 1 AND (v.priority_until IS NULL OR v.priority_until > :now) THEN 1 ELSE 0 END`
    - `effectivePriority = CASE WHEN v.priority_level > 0 AND (v.priority_until IS NULL OR v.priority_until > :now) THEN v.priority_level ELSE 0 END`
  - `ORDER BY effectivePinned DESC, effectivePriority DESC, v.createdAt DESC, v.id DESC`
- **Trang cá nhân (`/api/v1/users/me/videos`, `/api/v1/users/{userId}/videos`):** Giữ nguyên `findByUserIdOrderByCreatedAtDescIdDesc`, **không** áp dụng Pin/Priority.

---

## 11. Thiết kế Cursor Pagination mới

- `[ĐỀ XUẤT THIẾT KẾ]` **Cấu trúc cursor v2:**
  - Format trước khi Base64URL encode: `v2|<effectivePinned>|<effectivePriority>|<createdAt>|<id>` (ví dụ `v2|1|300|2026-12-09T10:15:30.123|45`).
  - **Backward compatibility:** Nếu `decodeCursor` gặp cursor v1 cũ (chỉ có 1 dấu `|`: `<createdAt>|<id>`), parse thành `(effectivePinned = 0, effectivePriority = 0, createdAt, id)` thay vì làm gãy client đang giữ cursor cũ.
- **Điều kiện Keyset `WHERE` cho trang tiếp theo (`findFeedAfterCursorV2`):**
  Với tuple `(P, L, C, I)` = `(effectivePinned, effectivePriority, v.createdAt, v.id)` và cursor `(cP, cL, cC, cI)`:
  ```sql
  (effectivePinned < :cP)
  OR (effectivePinned = :cP AND effectivePriority < :cL)
  OR (effectivePinned = :cP AND effectivePriority = :cL AND v.createdAt < :cC)
  OR (effectivePinned = :cP AND effectivePriority = :cL AND v.createdAt = :cC AND v.id < :cI)
  ```
- **Consistency khi Admin đổi Pin/Priority giữa lúc người dùng cuộn:**
  - Đây là giới hạn cố hữu của Keyset Pagination: nếu một video hết hạn hoặc bị Admin bỏ ghim *sau* khi user tải trang 1, thứ tự của nó rơi xuống nhóm `(0, 0)` nên có thể xuất hiện lại ở trang sau; ngược lại, video mới được ghim sau khi user đã qua nhóm `(1, ...)` sẽ chỉ thấy khi user refresh feed.
  - **Khuyến nghị Frontend:** Deduplicate `items` theo `video.id` khi nối các trang trong `useVideoFeed` để đảm bảo UI không bao giờ render trùng video.

---

## 12. Thiết kế `video_moderation_logs`

`[ĐỀ XUẤT THIẾT KẾ]` Tạo bảng mới `video_moderation_logs`:
- `id BIGINT AUTO_INCREMENT PRIMARY KEY`
- `target_type VARCHAR(30) NOT NULL` (`VIDEO`, `VIDEO_COMMENT`)
- `target_id BIGINT NOT NULL` *(không đặt FK vật lý để giữ log sau khi Hard Delete)*
- `target_author_user_id BIGINT NOT NULL` (FK → `users.id`)
- `actor_user_id BIGINT NOT NULL` (FK → `users.id`)
- `action VARCHAR(40) NOT NULL` (`ADMIN_DELETE_VIDEO`, `ADMIN_DELETE_COMMENT`, `PIN_VIDEO`, `UNPIN_VIDEO`, `UPDATE_PRIORITY`, `RESET_PRIORITY`)
- `before_state VARCHAR(500) NULL` (VD: `pinned=false,level=0,until=NULL` hoặc `caption="..."`)
- `after_state VARCHAR(500) NULL` (VD: `DELETED` hoặc `pinned=true,level=200,until=...`)
- `reason VARCHAR(1000) NULL`
- `created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
- Indexes: `idx_video_mod_logs_target (target_type, target_id, created_at)`, `idx_video_mod_logs_actor (actor_user_id, created_at)`.

---

## 13. Thiết kế Admin Frontend `/admin/videos`

`[ĐỀ XUẤT THIẾT KẾ]` Tuân thủ chuẩn `AdminSocialModerationPage` và `AdminMediaStoragePage`:
- Route `/admin/videos` trong `AppRouter.jsx` (`<ProtectedRoute allowedRoles={['ADMIN']} />`), menu `Quản lý Video` (icon `Video`) trong `navigationConfig.js`.
- `AdminVideosPage.jsx` với 2 tab:
  1. **Video ngắn:** Bộ lọc (`keyword`, `userId`, `productId`, `pinnedOnly`, `sort`, `size`), danh sách card/bảng hiển thị trạng thái Pin/Priority, thông tin người đăng, sản phẩm gắn thẻ, thống kê like/comment, nút `Xem chi tiết`, `Pin / Ưu tiên`, `Xóa`.
  2. **Nhật ký kiểm duyệt:** Lọc theo `targetType`, `targetId`, `actorUserId`, `action`.
- Modal chi tiết video (`AdminUserModalFrame`) xem trước video player (dùng URL do backend trả, không gọi R2 trực tiếp), cây bình luận (`root` + `replies`) kèm nút `Xóa` từng bình luận (cảnh báo xóa kèm replies), dialog chỉnh Pin/Priority (`Asia/Ho_Chi_Minh`) + Reset Priority.

---

## 14. Security và Authorization

- `[ĐỀ XUẤT THIẾT KẾ]` `AdminVideoController` gắn `@PreAuthorize("hasRole('ADMIN')")` + được bảo vệ bởi `SecurityConfig` (`/api/v1/admin/**`).
- Lấy `adminUserId` từ `@AuthenticationPrincipal CustomUserDetails`, xác thực `requireActiveUser(adminUserId)`.
- Không lộ `storageKey`, `uploadToken`, `claimToken`, hay signed URL nội bộ.

---

## 15. Transaction, Locking, Concurrency và Idempotency

- **Lock order chuẩn chống deadlock:** `videos (FOR UPDATE)` → `video_comments (ORDER BY id ASC FOR UPDATE)` → `media_files (ORDER BY id ASC FOR UPDATE)`.
- **Concurrent Delete / Comment:** Khóa `videos` trước khi xóa video hoặc xóa comment đảm bảo `VideoInteractionService.createComment` (cũng khóa `videos` trước) không thể chèn comment mồ côi vào video đang bị xóa; nếu 2 Admin xóa cùng lúc, Admin thứ 2 nhận `404 VIDEO_NOT_FOUND` hoặc `VIDEO_COMMENT_NOT_FOUND`.
- **Rollback:** Toàn bộ xóa DB + `detachAllMediaForCascadeCleanup` + ghi `video_moderation_logs` nằm trong 1 `@Transactional`.

---

## 16. Test Matrix

| Nhóm | Kịch bản kiểm thử bắt buộc |
|---|---|
| **Security** | Guest, `CUSTOMER`, `SELLER` gọi `/api/v1/admin/videos/**` nhận `401`/`403`. |
| **Admin Read** | List filter (`keyword`, `userId`, `productId`, `pinnedOnly`, `sort`), pagination `size <= 50`, detail `404`, comments tree. |
| **Hard Delete Video** | Xóa video có likes, comments, replies, comment likes → toàn bộ bị xóa; ghi `ADMIN_DELETE_VIDEO` log; `detachAllMediaForCascadeCleanup` cho cả `VIDEO` và `VIDEO_COMMENT`; `snapshotProtected` giữ `RETAINED`; `MediaDeleteOutbox` tạo đúng; `StorageProvider.deleteObject` không bị gọi trực tiếp. |
| **Hard Delete Comment** | Xóa comment gốc kèm replies + comment likes + comment media; xóa lặp lại trả `404`; concurrent delete 2 Admin; concurrent `createComment` khi đang xóa video/comment. |
| **Pin/Priority & Cursor** | Validate `0..1000`, `priorityUntil` quá khứ, reset, expiry tự mất hiệu lực trong query; cursor v2 qua nhiều trang không trùng/sót; tương thích ngược cursor v1; trang cá nhân `/users/me/videos` & `/users/{id}/videos` không bị đổi thứ tự; feed không thay đổi thứ tự khi không có Pin/Priority. |

---

## 17. Migration Plan

`[ĐỀ XUẤT THIẾT KẾ]` Tạo 1 migration mới (ví dụ `V25__add_video_admin_pin_priority_and_logs.sql`, sau `V24`):
1. `ALTER TABLE videos` thêm `is_pinned`, `priority_level` (`CHECK 0..1000`), `priority_until`, `priority_updated_at`, `priority_updated_by` (FK `users.id`), và index `idx_videos_feed_priority (is_pinned, priority_level, priority_until, created_at, id)`.
2. `CREATE TABLE video_moderation_logs` (theo Mục 12).
- **An toàn dữ liệu:** Không mất dữ liệu hiện hữu; rollback bằng cách drop `video_moderation_logs`, index/FK/CHECK và 5 cột mới trên `videos`.

---

## 18. Rủi ro và phương án xử lý

1. **Khác biệt `detachMedia` vs `detachAllMediaForCascadeCleanup`:** `VideoService.deleteVideo` dùng `detachMedia` (chặn non-owner). *Xử lý:* Admin Delete bắt buộc dùng `detachAllMediaForCascadeCleanup`.
2. **Trùng item khi cuộn Feed lúc Pin/Priority thay đổi:** *Xử lý:* Deduplicate theo `video.id` ở `useVideoFeed` Frontend.
3. **Hard Delete mất khả năng khôi phục video:** Đã được PO chốt Hard Delete; *Xử lý:* Chụp snapshot thông tin vào `video_moderation_logs` trước khi xóa và hiển thị cảnh báo rõ ràng trên UI xác nhận.

---

## 19. Roadmap chia task triển khai tiếp theo

- `ADMIN-VIDEO-01`: Audit & Master Design (`AWAITING PO REVIEW` — tài liệu này).
- `ADMIN-VIDEO-02A`: Backend Read + Write APIs (`V25` migration, `AdminVideoController`, `AdminVideoService`, `video_moderation_logs`, nâng cấp cursor v2, Integration Tests). *(Phụ thuộc: PO duyệt thiết kế `ADMIN-VIDEO-01`)*
- `ADMIN-VIDEO-02B`: Frontend `/admin/videos` (`adminVideoApi.js`, hooks, `AdminVideosPage.jsx`, modal chi tiết + bình luận + Pin/Priority + Delete). *(Phụ thuộc: `ADMIN-VIDEO-02A`)*
- `ADMIN-VIDEO-03`: Integration, Media Cleanup & Browser/E2E Verification cho Admin Video. *(Phụ thuộc: `ADMIN-VIDEO-02A` & `02B`)*

---

## 20. Những quyết định còn cần PO phê duyệt

`[CẦN PO PHÊ DUYỆT]`
1. Chấp nhận thiết kế schema `V25` (5 cột Pin/Priority trên `videos` + bảng `video_moderation_logs`) và cấu trúc API `/api/v1/admin/videos/**` ở Mục 8.
2. Chấp nhận nâng cấp Keyset Cursor lên `v2|<effectivePinned>|<effectivePriority>|<createdAt>|<id>` (giữ tương thích ngược cursor v1).
3. Chấp nhận xóa bỏ hoàn toàn khả năng khôi phục khi Admin xóa Video/Comment (Hard Delete) với việc lưu metadata snapshot vào `video_moderation_logs`.

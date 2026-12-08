# MEDIA-CLEANUP-02A – SOCIAL COMMENT MEDIA CASCADE CLEANUP

> **Task:** `MEDIA-CLEANUP-02A`  
> **Trạng thái:** `AWAITING REVIEW`  
> **Phạm vi:** Cascade detach toàn bộ `SOCIAL_COMMENT` media (comment gốc và mọi reply lồng nhau) khi xóa `SocialPost` trong `SocialPostService.deletePost`, tận dụng Media Lifecycle hiện có.

---

## 1. Mục tiêu

Khi chủ bài viết thực hiện xóa một `SocialPost` (`SocialPostService.deletePost`), hệ thống phải detach an toàn media của:
- `MediaEntityType.SOCIAL_POST` thuộc bài viết.
- Toàn bộ `MediaEntityType.SOCIAL_COMMENT` thuộc bài viết đó, bao gồm comment gốc và tất cả reply lồng nhau ở mọi độ sâu, không phân biệt tác giả comment.

Giữ nguyên toàn bộ bản ghi `SocialComment`, reply, `SocialReport`, `SocialModerationLog` và chính sách soft-delete / moderation hiện tại.

---

## 2. Source đã kiểm tra

- `backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java`
- `backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentRepository.java`
- `backend/src/main/java/com/smartshop/modules/social/service/SocialCommentService.java`
- `backend/src/main/java/com/smartshop/modules/social/entity/SocialComment.java`
- `backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java`
- `backend/src/test/java/com/smartshop/modules/media/SocialUpgradeFoundationIntegrationTest.java`

Xác nhận từ source thực tế:
- Mọi `SocialComment` (cả comment gốc `depth = 0` và reply mọi độ sâu) đều liên kết trực tiếp qua cột bắt buộc `post_id` (`@ManyToOne`, `nullable = false`).
- `MediaLinkService.detachMedia(actorUserId, MediaEntityType.SOCIAL_COMMENT, ...)` kiểm tra `comment.getAuthorUser().getId().equals(actorUserId)`, nên không dùng được cho cascade comment nhiều tác giả.
- `MediaLinkService.detachAllMediaForCascadeCleanup(entityType, entityIds)` là hợp đồng chuẩn (đã được dùng ở `SocialCommentService.deleteComment` và `VideoService.deleteVideo`), yêu cầu caller đã authorize và lock parent entity trong cùng transaction.

---

## 3. Những thay đổi đã thực hiện

1. **`SocialCommentRepository.java`:**
   - Bổ sung `lockIdsByPostIdOrderByIdAsc(@Param("postId") Long postId)`:
     `SELECT id FROM social_comments WHERE post_id = :postId ORDER BY id ASC FOR UPDATE`.
2. **`SocialPostService.java`:**
   - Inject `SocialCommentRepository`.
   - Trong `deletePost(Long actorUserId, Long postId)` (`@Transactional`):
     - Khóa `SocialPost` bằng `socialPostRepository.lockByIdForUpdate(postId)` và xác thực chủ sở hữu bài viết.
     - Khóa toàn bộ comment/reply thuộc `postId` theo thứ tự `id ASC` bằng `socialCommentRepository.lockIdsByPostIdOrderByIdAsc(postId)`.
     - Gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_POST, List.of(postId))`.
     - Nếu `!commentIds.isEmpty()`, gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_COMMENT, commentIds)`.
     - Chuyển `post.setStatus(SocialPostStatus.DELETED)` và `post.setDeletedAt(now)` rồi `saveAndFlush(post)`.
3. **`SocialUpgradeFoundationIntegrationTest.java`:**
   - Bổ sung 2 integration tests mới kiểm tra đầy đủ cascade detach đa tác giả, reply lồng nhau (`depth = 0, 1, 2`), comment không media, `snapshot_protected` (`RETAINED`), shared media (`ATTACHED`), và rollback khi `saveAndFlush` lỗi.

---

## 4. Luồng Locking và Transaction

Thứ tự khóa trong `SocialPostService.deletePost` (`@Transactional`):
1. `social_posts` (`lockByIdForUpdate(postId)`)
2. `social_comments` (`lockIdsByPostIdOrderByIdAsc(postId)`, `ORDER BY id ASC FOR UPDATE`)
3. `media_files` (bên trong `detachAllMediaForCascadeCleanup`, khóa `ORDER BY id ASC FOR UPDATE`)

Thứ tự khóa này khớp hoàn toàn với `SocialCommentService.deleteComment` (`social_posts` → `social_comments` → `media_files`), tránh chu trình deadlock AB-BA. Nếu bất kỳ bước nào thất bại (kể cả khi `saveAndFlush(post)` lỗi), toàn bộ transaction rollback, giữ nguyên `SocialPost`, `media_links`, `media_files`, và `media_delete_outbox`.

---

## 5. Cách Cascade Detach hoạt động

`MediaLinkService.detachAllMediaForCascadeCleanup` thực hiện:
- Truy vấn `media_links` theo `(entityType, entityIds)`.
- Khóa `media_files` theo `id ASC FOR UPDATE`, xóa `media_links` trong batch và flush.
- Gọi `enqueueDeleteOrRetainDetachedMedia`:
  - Nếu `media_links` vẫn còn tham chiếu từ entity khác (`existsByMediaId == true`) → giữ `ATTACHED`, không tạo outbox.
  - Nếu `snapshot_protected == true` → chuyển `RETAINED`, không tạo outbox.
  - Ngược lại → chuyển `PENDING_DELETE` và tạo `media_delete_outbox` (`PENDING`, `next_retry_at = now + deleteGraceMinutes`, mặc định `60` phút), được `Pre-Delete Verification Gate` kiểm tra lại trước khi xóa vật lý.

---

## 6. Kết quả kiểm thử

Lệnh đã chạy:
`.\mvnw.cmd test "-Dtest=SocialUpgradeFoundationIntegrationTest,SocialPostIntegrationTest,SocialPostMediaIntegrationTest,SocialCommentIntegrationTest,SocialModerationIntegrationTest"`

- Kết quả: **36 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)**.
- `git diff --check`: kiểm tra sau khi hoàn tất tài liệu.

---

## 7. Giới hạn và vấn đề còn tồn tại

- `StoreService.updateMyStore` (`MEDIA-CLEANUP-02B`) và `AdminUserService.softDeleteUser` (`MEDIA-CLEANUP-02C`) chưa nằm trong phạm vi task này.
- Với bài viết có số lượng bình luận cực lớn, việc khóa toàn bộ dòng `social_comments` theo `post_id` diễn ra trong một transaction (chấp nhận được ở quy mô MVP).

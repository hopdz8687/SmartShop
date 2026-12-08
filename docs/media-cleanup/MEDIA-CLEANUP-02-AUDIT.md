# MEDIA-CLEANUP-02 – AUDIT ORPHAN MEDIA GAPS

> **Task:** `MEDIA-CLEANUP-02`  
> **Trạng thái:** `Audit Completed – Awaiting Review`  
> **Phạm vi:** **AUDIT ONLY** trên branch `main` (chỉ kiểm toán source code hiện tại và đề xuất phương án; chưa sửa Java/React source code, chưa tạo migration, chưa thay đổi API hay dữ liệu).

---

## 1. Executive Summary

Qua kiểm toán trực tiếp source code trên branch `main` (sau khi `MEDIA-CLEANUP-01` đã hoàn thành), hệ thống Media Lifecycle (`media_files`, `media_links`, `media_delete_outbox`, `MediaLinkService`, `MediaDeleteOutboxService`, `MediaReferenceSafetyService`, `MediaBucketReconciliationService`) đã bảo vệ tốt luồng xóa vật lý và snapshot đơn hàng. Tuy nhiên, vẫn tồn tại **3 lỗ hổng orphan ở tầng domain service**:

1. **Social (`SocialPostService.deletePost`):** Chỉ detach `MediaEntityType.SOCIAL_POST`, bỏ sót toàn bộ `MediaEntityType.SOCIAL_COMMENT` của các bình luận (cả root comment và reply) thuộc bài viết đó → **Rủi ro Cao** (media bình luận bị kẹt ở `ATTACHED` vĩnh viễn trên DB và R2).
2. **Store (`StoreService.updateMyStore`):** Cho phép cập nhật/xóa `stores.logo_url` bằng chuỗi text qua endpoint legacy `PUT /api/v1/seller/stores/me` mà không khóa `Store` (`FOR UPDATE`) và không detach `MediaLink (STORE, STORE_LOGO)` cũ → **Rủi ro Trung bình – Cao** (lệch dữ liệu `stores.logo_url` ↔ `media_links`, media logo cũ bị kẹt `ATTACHED` hoặc race với `updateMyStoreLogo`).
3. **User (`AdminUserService.softDeleteUser`):** Đã ẩn danh email vĩnh viễn (`deleted.<id>.<uuid>@deleted.smartshop.invalid`), đặt `status = INACTIVE`, `deleted_at = now`, nhưng giữ nguyên `users.avatar_url` và `media_links (USER)` → **Rủi ro Trung bình** (cần Project Owner phê duyệt chính sách: hiện tại chưa có cơ chế khôi phục tài khoản hay job hard-delete/retention trong codebase).

---

## 2. Current Architecture

Kiến trúc Media Lifecycle hiện tại sau `MEDIA-CLEANUP-01`:
- **Lưu trữ & Tham chiếu:** `media_files` (metadata, `status`, `snapshot_protected`, `expires_at`), `media_links` (`entity_type`, `entity_id`, `uk_media_links_target`), `media_delete_outbox` (`status`, `retry_count`, `next_retry_at`, `claim_token`, `locked_until`).
- **Attach / Detach:**
  - `MediaLinkService.attachMedia(...)`: kiểm tra quyền sở hữu entity đích và `MediaFile`, hỗ trợ `PENDING_ATTACH` (và `PENDING_DELETE` còn trong grace period có outbox `PENDING`), chuyển `ATTACHED`.
  - `MediaLinkService.detachMedia(...)`: dành cho actor là chủ sở hữu entity đích.
  - `MediaLinkService.detachAllMediaForCascadeCleanup(entityType, entityIds)`: dành cho luồng cascade từ entity cha đã được xác thực và khóa trong cùng transaction (đang được dùng bởi `SocialCommentService.deleteComment`, `VideoService.deleteVideo`, `ChatService`).
  - `enqueueDeleteOrRetainDetachedMedia(...)`: nếu còn `media_links` khác → giữ `ATTACHED`; nếu `snapshot_protected = true` → chuyển `RETAINED`; ngược lại → `PENDING_DELETE` + tạo outbox với `next_retry_at = now + deleteGraceMinutes` (mặc định `60` phút).
- **Xóa vật lý an toàn (`MEDIA-CLEANUP-01`):**
  - `MediaDeleteOutboxService.claimTaskFailClosed(...)` khóa `MediaFile` (`FOR UPDATE`) và gọi `MediaReferenceSafetyService.verifyBeforePhysicalDelete(...)` kiểm tra `media_links`, `snapshot_protected`, `order_items.product_image`, `product_images.image_url`, `users.avatar_url`, `stores.logo_url`, `stores.cover_url`, `return_requests.evidence_urls` trước khi gọi `storageProvider.deleteObject(...)` (fail-closed khi lỗi DB).
  - `MediaBucketReconciliationService` bật `reconcile-dry-run = true` mặc định, bảo vệ `UPLOADING` còn hạn, `snapshot_protected = true`, và mọi URL còn trong các bảng legacy.

---

## 3. Social – `SOCIAL_COMMENT` Findings

- **File và phương thức liên quan:**
  - `backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java` → `deletePost(Long actorUserId, Long postId)` (dòng 231-263)
  - `backend/src/main/java/com/smartshop/modules/social/service/SocialCommentService.java` → `deleteComment(Long actorUserId, Long commentId)` (dòng 219-269)
  - `backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentRepository.java`
  - `backend/src/main/java/com/smartshop/modules/social/entity/SocialComment.java`
  - `backend/src/main/java/com/smartshop/modules/social/service/SocialModerationService.java`
- **Hành vi hiện tại được xác minh từ code:**
  - `SocialPostService.deletePost` khóa `SocialPost` bằng `socialPostRepository.lockByIdForUpdate(postId)` (`status != DELETED`), kiểm tra `post.getAuthorUser().getId().equals(actorUserId)`, detach `MediaEntityType.SOCIAL_POST` qua `mediaLinkService.detachMedia(...)`, rồi đặt `post.status = DELETED` và `post.deletedAt = now`.
  - Mọi `SocialComment` (cả comment gốc `depth = 0` và reply lồng nhau `rootCommentId != null`, `parentCommentId != null`) đều có cột bắt buộc `post_id` (`@ManyToOne SocialPost post`).
  - `SocialCommentRepository` hiện có `lockByRootCommentIdOrderByIdAsc(rootCommentId)` và `lockRootTreeByIdAsc(rootId)`, nhưng **chưa có** phương thức lấy/khóa toàn bộ comment thuộc một `post_id`.
  - `MediaLinkService.lockAndAuthorizeTargetEntity` cho `SOCIAL_COMMENT` yêu cầu `comment.getAuthorUser().getId().equals(actorUserId)`. Vì comment trên bài viết thuộc nhiều user khác nhau, `deletePost` **không thể** gọi `detachMedia(actorUserId, SOCIAL_COMMENT, ...)` mà phải dùng `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_COMMENT, commentIds)` (tương tự `VideoService.deleteVideo` dòng 227).
  - `SocialModerationService` chặn mọi thao tác `HIDE`/`RESTORE` trên bài viết đã `DELETED` (`POST_ALREADY_DELETED`).
- **Vấn đề thực tế:** Khi chủ bài viết xóa bài (`deletePost`), media của `SOCIAL_POST` được đưa vào outbox nhưng media của toàn bộ `SOCIAL_COMMENT` thuộc bài viết đó vẫn giữ trạng thái `ATTACHED` vĩnh viễn.
- **Mức độ rủi ro:** **Cao** (rò rỉ dung lượng R2 vĩnh viễn theo thời gian đối với mọi comment có ảnh/video trên bài viết đã xóa).
- **Phương án xử lý đề xuất:**
  1. Trong `SocialCommentRepository`, bổ sung query khóa và lấy danh sách `SocialComment` (hoặc ID) theo `post_id` theo thứ tự `id ASC`:
     `SELECT id FROM social_comments WHERE post_id = :postId ORDER BY id ASC FOR UPDATE` (hoặc lấy `List<Long>` đã khóa).
  2. Trong `SocialPostService.deletePost` (trong cùng `@Transactional`, **trước** khi set `post.status = DELETED`):
     - Sau khi `lockByIdForUpdate(postId)` và detach `SOCIAL_POST`, lấy toàn bộ `commentIds` thuộc `postId` theo thứ tự `id ASC` (`FOR UPDATE`).
     - Nếu `!commentIds.isEmpty()`, gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_COMMENT, commentIds)`.
  3. **Không** hard-delete `SocialComment`, `SocialReport`, hay `SocialModerationLog`; **không** thay đổi trạng thái moderation của comment/post; chỉ thu hồi `media_links` của `SOCIAL_COMMENT` và tận dụng grace period (60 phút) + `Pre-Delete Verification Gate`.
- **Test cần bổ sung:**
  - `deletePost` với bài viết có cả root comment + reply của nhiều tác giả khác nhau có gắn ảnh/video `SOCIAL_COMMENT` → toàn bộ `media_links (SOCIAL_COMMENT)` bị xóa, `MediaFile` chuyển `PENDING_DELETE` + tạo outbox với grace period, giữ nguyên bản ghi `social_comments`, `social_reports`, `social_moderation_logs`.
  - Bảo toàn `snapshot_protected` hoặc media đang được link khác tham chiếu; rollback toàn bộ nếu `saveAndFlush` hoặc `detachAllMediaForCascadeCleanup` lỗi.

---

## 4. Store – `STORE_LOGO` Findings

- **File và phương thức liên quan:**
  - `backend/src/main/java/com/smartshop/modules/store/service/StoreService.java` → `updateMyStore(Long sellerUserId, UpdateStoreRequest request)` (dòng 102-116) và `updateMyStoreMedia(Long sellerUserId, Long mediaId, MediaPurpose purpose)` (dòng 128-202)
  - `backend/src/main/java/com/smartshop/modules/store/dto/UpdateStoreRequest.java`
  - `frontend/src/features/store/api/storeApi.js` (vẫn gọi cả `/seller/stores/me` và `/seller/stores/me/logo`)
- **Hành vi hiện tại được xác minh từ code:**
  - `updateMyStoreLogo` / `updateMyStoreCover` gọi `updateMyStoreMedia`: khóa `Store` bằng `storeRepository.lockByIdForUpdate`, kiểm tra quyền sở hữu `targetMedia`, detach `media_links (STORE)` cũ cùng `purpose` (`STORE_LOGO` hoặc `STORE_COVER`), attach `mediaId` mới, rồi cập nhật `stores.logo_url` / `stores.cover_url`.
  - Ngược lại, endpoint legacy `PUT /api/v1/seller/stores/me` (`updateMyStore`) tìm `Store` bằng `findByUserId(sellerUserId)` **không khóa `FOR UPDATE`** và gán thẳng `store.setLogoUrl(trimToNull(request.getLogoUrl()))` mà **không** kiểm tra hay detach `media_links (STORE, STORE_LOGO)`.
- **Vấn đề thực tế:**
  1. Nếu seller đã gắn logo qua `updateMyStoreLogo` rồi gọi `updateMyStore` để xóa (`logoUrl = null`), đổi sang URL ngoài, hoặc đổi sang URL khác → `media_links` của logo R2 cũ vẫn ở trạng thái `ATTACHED` mãi mãi (orphan).
  2. Thiếu `lockByIdForUpdate` trong `updateMyStore` có thể gây race condition (lost update / lệch `stores.logo_url` với `media_links`) nếu gọi song song với `updateMyStoreLogo` hoặc `updateMyStoreCover`.
- **Mức độ rủi ro:** **Trung bình – Cao** (gây orphan `STORE_LOGO` và bất đồng bộ `stores.logo_url` ↔ `media_links`).
- **Phương án xử lý đề xuất (giữ nguyên API contract legacy):**
  1. Trong `StoreService.updateMyStore`: sau khi tìm `Store` theo `sellerUserId`, khóa `Store` bằng `storeRepository.lockByIdForUpdate(existingStore.getId())`.
  2. So sánh `String oldLogoUrl = trimToNull(store.getLogoUrl())` và `String newLogoUrl = trimToNull(request.getLogoUrl())`:
     - **Nếu `Objects.equals(oldLogoUrl, newLogoUrl)`:** không đụng tới `media_links` của `STORE_LOGO`.
     - **Nếu `newLogoUrl` khác `oldLogoUrl`:**
       - Lấy danh sách `media_links` hiện có của `(MediaEntityType.STORE, store.getId())` có `purpose == MediaPurpose.STORE_LOGO` (tuyệt đối không chạm `STORE_COVER`).
       - Nếu có link cũ và link đó **không** khớp với `newLogoUrl` (ví dụ `newLogoUrl == null`, URL ngoài, hoặc URL R2 khác) → gọi `mediaLinkService.detachMedia(sellerUserId, MediaEntityType.STORE, store.getId(), oldLogoMediaIds)`.
       - Nếu `newLogoUrl` là URL R2 thuộc SmartShop (kiểm tra qua `MediaReferenceSafetyService.extractStorageKeyIfManagedPublicUrl(newLogoUrl)`): tìm `MediaFile` theo `storageKey`; nếu hợp lệ (thuộc `sellerUserId`, `purpose == STORE_LOGO`, đang `PENDING_ATTACH` hoặc `PENDING_DELETE` trong grace period và chưa attach nơi khác) thì gọi `mediaLinkService.attachMedia(...)` để đồng bộ `media_links` với `stores.logo_url`. Nếu là URL ngoài (`extractStorageKeyIfManagedPublicUrl == null`) → không tạo `MediaFile` / không đưa vào quy trình xóa R2.
  3. Lưu `store.setLogoUrl(newLogoUrl)` và `saveAndFlush(store)`.
- **Test cần bổ sung:**
  - `updateMyStore` giữ nguyên `logoUrl` → `media_links` giữ nguyên, không tạo outbox.
  - `updateMyStore` xóa `logoUrl = null` hoặc đổi sang URL ngoài sau khi đã dùng `updateMyStoreLogo` → `media_links` cũ bị detach, tạo outbox (sau grace period), `STORE_COVER` vẫn nguyên vẹn, URL ngoài không bao giờ vào outbox.
  - `updateMyStore` đổi sang một R2 URL hợp lệ của chính seller → detach link cũ và attach link mới đồng bộ.

---

## 5. User – `USER_AVATAR` Policy Findings

- **File và phương thức liên quan:**
  - `backend/src/main/java/com/smartshop/modules/user/service/AdminUserService.java` → `softDeleteUser(Long actorUserId, Long targetUserId)` (dòng 192-224)
  - `backend/src/main/java/com/smartshop/modules/user/service/UserService.java` → `updateAvatar(Long userId, Long mediaId)` (dòng 118-163)
  - `backend/src/main/java/com/smartshop/modules/user/controller/AdminUserController.java`
- **Hành vi hiện tại được xác minh từ code:**
  - `UserService.updateAvatar` detach `media_links (USER)` cũ, attach `mediaId` mới (`USER_AVATAR`), và lưu URL công khai vào `users.avatar_url`.
  - `AdminUserService.softDeleteUser` khóa `User` bằng `lockByIdForUpdate(targetUserId)`, cấm tự xóa / xóa Admin cuối cùng, đặt:
    - `user.setEmail(buildAnonymizedEmail(user.getId()))` (`deleted.<id>.<uuid>@deleted.smartshop.invalid`)
    - `user.setStatus(UserStatus.INACTIVE)`
    - `user.setDeletedAt(LocalDateTime.now())`
    - tăng `tokenVersion`
  - **Không** chạm tới `users.avatar_url` và **không** detach `media_links (USER)`.
  - Kiểm tra toàn bộ module `user`: hiện tại **chưa có** endpoint hoặc service method khôi phục tài khoản (`restoreUser`), và **chưa có** job hard-delete/ẩn danh cuối cùng sau retention period. Mọi thao tác Admin khác (`updateUser`, `resetPassword`, `lockUser`, `unlockUser`) đều chặn user đã soft-delete bằng `ensureNotSoftDeleted(user)` (`USER_ALREADY_DELETED`).
  - Lưu ý kỹ thuật: `MediaLinkService.detachMedia(actorUserId, MediaEntityType.USER, targetUserId, ...)` kiểm tra `user.getId().equals(actorUserId)` và `user.getDeletedAt() == null && user.getStatus() == UserStatus.ACTIVE`. Vì `softDeleteUser` do Admin (`actorUserId != targetUserId`) thực hiện, không thể gọi `detachMedia` trực tiếp mà phải dùng `detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(targetUserId))` nếu quyết định detach.
- **Điểm chưa đủ căn cứ trong code & cần Project Owner phê duyệt:**
  - Codebase chưa định nghĩa chính sách **retention / khả năng khôi phục tài khoản** sau `softDeleteUser` (mặc dù email đã bị ẩn danh vĩnh viễn và không có API restore, vẫn có khả năng dữ liệu `users.avatar_url` được giữ lại phục vụ kiểm toán/giao diện quản trị hoặc dự phòng mở rộng tính năng khôi phục).
- **So sánh 3 lựa chọn chính sách:**
  1. **Lựa chọn 1 – Giữ avatar khi `softDeleteUser`:** Không xóa `avatar_url`, không detach `USER_AVATAR`. An toàn tuyệt đối cho kiểm toán/hiển thị lịch sử, nhưng nếu không có job dọn sau này thì file avatar R2 tồn tại vĩnh viễn.
  2. **Lựa chọn 2 – Detach avatar khi `softDeleteUser` (qua Outbox + Grace Period 60 phút):** Do `softDeleteUser` đã ẩn danh email vĩnh viễn và không có chức năng restore, đặt `user.setAvatarUrl(null)` và gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(targetUserId))`. Lưu ý: vẫn cần kiểm tra `Pre-Delete Verification Gate` (đã có `users.avatar_url` check trong `MEDIA-CLEANUP-01`, nên bắt buộc clear `user.setAvatarUrl(null)` cùng lúc nếu chọn detach, nếu không `MediaDeleteOutboxService` sẽ chặn xóa và đánh dấu `FAILED`).
  3. **Lựa chọn 3 – Giữ avatar khi soft-delete, chỉ xóa ở giai đoạn hard-delete/retention cleanup cuối cùng:** Phù hợp nhất nếu tương lai có quy trình khôi phục hoặc yêu cầu lưu hồ sơ N ngày (ví dụ 30-90 ngày) cho tranh chấp đơn hàng/review/khiếu nại trước khi ẩn danh toàn phần.
- **Đề xuất trình PO phê duyệt:** Nếu không có kế hoạch hỗ trợ khôi phục tài khoản sau `softDeleteUser`, khuyến nghị **Lựa chọn 2** (clear `avatar_url` + cascade detach với grace period); nếu cần giữ hồ sơ kiểm toán/tranh chấp trong N ngày, chọn **Lựa chọn 3** và tách thành task retention riêng.

---

## 6. Transaction, Locking và Race Condition Analysis

| Luồng | Transaction Boundary | Thứ tự khóa (`FOR UPDATE`) | Nguy cơ Deadlock / Race Condition & Cách kiểm soát |
|---|---|---|---|
| `SocialPostService.deletePost` | `@Transactional` bao trùm toàn bộ | 1. `social_posts (postId)`<br>2. `social_comments (post_id = postId ORDER BY id ASC)`<br>3. `media_files (ORDER BY id ASC)` | Khớp hoàn toàn với `SocialCommentService.deleteComment` (`social_posts` → `social_comments` → `media_files`) → **không tạo chu trình deadlock AB-BA**. |
| `StoreService.updateMyStore` | `@Transactional` bao trùm toàn bộ | 1. `stores (storeId)`<br>2. `media_files (ORDER BY id ASC)` | Hiện tại thiếu lock `Store`! Khi bổ sung `storeRepository.lockByIdForUpdate`, thứ tự khóa khớp với `updateMyStoreMedia` và `MediaLinkService` (`stores` → `media_files`), loại bỏ race với `updateMyStoreLogo`. |
| `AdminUserService.softDeleteUser` *(nếu chọn Lựa chọn 2)* | `@Transactional` bao trùm toàn bộ | 1. `users (targetUserId)`<br>2. `roles / active admins`<br>3. `media_files (ORDER BY id ASC)` | Khớp với `UserService.updateAvatar` (`users` → `media_files`). Phải set `user.setAvatarUrl(null)` trong cùng transaction nếu detach, để `Pre-Delete Verification Gate` không thấy `users.avatar_url` còn trỏ tới key. |
| Tương tác với Outbox & Reconciliation (`MEDIA-CLEANUP-01`) | Outbox tách transaction claim & R2 delete | `media_delete_outbox` → `media_files (FOR UPDATE)` | Cả 3 luồng chỉ gọi `MediaLinkService` để xóa `media_links` và enqueue outbox với `deleteGraceMinutes = 60`. Media dùng chung bởi link khác (`existsByMediaId`) hoặc `snapshot_protected = true` không bao giờ bị đưa vào outbox. URL bên ngoài không có `MediaLink` nên không bị xóa R2. |

---

## 7. Existing Test Coverage

- **Social:**
  - `SocialPostIntegrationTest`, `SocialPostMediaIntegrationTest`, `SocialCommentIntegrationTest`, `SocialModerationIntegrationTest`, `SocialUpgradeFoundationIntegrationTest` (đã test kỹ `VideoService.deleteVideo` cascade `VIDEO_COMMENT`, `SocialCommentService.deleteComment` cascade subtree, `deletePost` rollback khi lỗi, nhưng **chưa có** test verify `deletePost` cascade detach `SOCIAL_COMMENT`).
- **Store:**
  - `SellerStoreLogoIntegrationTest` (test kỹ `updateMyStoreLogo`, thay thế logo, idempotent, bảo toàn `STORE_COVER`), `StoreAndSellerIntegrationTest`, `PublicStorefrontIntegrationTest` (**chưa có** test kiểm tra `updateMyStore` đồng bộ/detach `STORE_LOGO` khi đổi hoặc xóa `logoUrl`).
- **User:**
  - `AdminUserIntegrationTest` (test `softDeleteUser` ẩn danh email, chặn tự xóa/Admin cuối cùng, suspend public store/products, nhưng **chưa có** test về `USER_AVATAR` / `media_links` khi soft-delete).
- **Media Core:**
  - `MediaLinkServiceIntegrationTest`, `MediaCleanupAndOutboxIntegrationTest`, `MediaCleanupSafetyGateIntegrationTest` (`MEDIA-CLEANUP-01`), `MediaBucketReconciliationTest`, `MediaBucketReconciliationIntegrationTest` (đã phủ đầy đủ `detachAllMediaForCascadeCleanup`, grace period, Pre-Delete Verification Gate, và reconciliation dry-run).

---

## 8. Risks and Recommendations

1. **Rủi ro quên đồng bộ `users.avatar_url` hoặc `stores.logo_url` khi detach:** Với `Pre-Delete Verification Gate` của `MEDIA-CLEANUP-01`, nếu DB vẫn giữ URL trong `users.avatar_url` hoặc `stores.logo_url` mà đã detach `media_links`, Outbox Worker sẽ từ chối xóa và đánh dấu `FAILED`. Do đó, mọi luồng detach avatar/logo bắt buộc phải cập nhật cột URL tương ứng trong cùng transaction.
2. **Rủi ro khóa quá nhiều dòng comment trên bài viết cực lớn:** Với bài viết có nhiều bình luận, query `SELECT id FROM social_comments WHERE post_id = :postId ORDER BY id ASC FOR UPDATE` giúp tuần tự hóa với `deleteComment` mà không cần tải toàn bộ entity `SocialComment` vào bộ nhớ.
3. **Khuyến nghị chung:** Không xây dựng cơ chế xóa riêng; tái sử dụng hoàn toàn `MediaLinkService` (`detachMedia` / `detachAllMediaForCascadeCleanup`), `deleteGraceMinutes`, và `MediaDeleteOutboxService`.

---

## 9. Implementation Plan đề xuất

Chia thành các bước nhỏ sau khi PO duyệt:
1. **Bước 1 – Social (`MEDIA-CLEANUP-02A`):** Bổ sung query lấy/khóa comment IDs theo `post_id` trong `SocialCommentRepository`; cập nhật `SocialPostService.deletePost` để cascade detach `SOCIAL_COMMENT` trước khi đặt `DELETED`; bổ sung integration test.
2. **Bước 2 – Store (`MEDIA-CLEANUP-02B`):** Bổ sung `lockByIdForUpdate` và logic đồng bộ `STORE_LOGO` trong `StoreService.updateMyStore` (giữ nguyên API contract, không ảnh hưởng `STORE_COVER` và URL ngoài); bổ sung integration test.
3. **Bước 3 – User (`MEDIA-CLEANUP-02C`, theo quyết định PO):** Nếu PO duyệt Lựa chọn 2, cập nhật `AdminUserService.softDeleteUser` để clear `avatar_url` và gọi `detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(targetUserId))` (hoặc giữ nguyên / mở task retention nếu chọn Lựa chọn 1/3); bổ sung integration test.
4. **Bước 4 – Verification:** Chạy toàn bộ test suite Social, Store, User, Media và `git diff --check`.

---

## 10. Danh sách file dự kiến cần sửa ở giai đoạn implementation

- `backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentRepository.java`
- `backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java`
- `backend/src/main/java/com/smartshop/modules/store/service/StoreService.java`
- `backend/src/main/java/com/smartshop/modules/user/service/AdminUserService.java` *(tùy quyết định của PO về chính sách `USER_AVATAR`)*
- Các file test tích hợp:
  - `backend/src/test/java/com/smartshop/modules/media/SocialUpgradeFoundationIntegrationTest.java` (hoặc `SocialPostMediaIntegrationTest.java`)
  - `backend/src/test/java/com/smartshop/modules/store/SellerStoreLogoIntegrationTest.java`
  - `backend/src/test/java/com/smartshop/modules/user/AdminUserIntegrationTest.java`

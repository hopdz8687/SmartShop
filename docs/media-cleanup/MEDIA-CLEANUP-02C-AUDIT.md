# MEDIA-CLEANUP-02C – USER AVATAR CLEANUP AUDIT

> **Task:** `MEDIA-CLEANUP-02C` (Audit-Only)  
> **Trạng thái:** `AUDIT COMPLETE – AWAITING PO REVIEW`  
> **Phạm vi:** Kiểm toán luồng `AdminUserService.softDeleteUser(...)`, vòng đời `USER_AVATAR`, khóa/transaction, và lập kế hoạch triển khai + kiểm thử theo quyết định của Project Owner (chưa sửa code).

---

## A. Current Soft-Delete Flow

1. **Endpoint & Phân quyền (`AdminUserController.java`):**
   - `DELETE /api/v1/admin/users/{userId}` yêu cầu `@PreAuthorize("hasRole('ADMIN')")` và truyền `currentUser.getUserId()` vào `adminUserService.softDeleteUser(actorUserId, targetUserId)`.
2. **Xử lý trong `AdminUserService.softDeleteUser(Long actorUserId, Long targetUserId)` (`@Transactional`):**
   - Chặn tự xóa chính mình (`actorUserId.equals(targetUserId)` → `409 CANNOT_DELETE_SELF`).
   - Khóa bi quan User bằng `lockUserOrThrow(targetUserId)` → `userRepository.lockByIdForUpdate(targetUserId)` (`SELECT * FROM users WHERE id = :id FOR UPDATE`).
   - Kiểm tra chưa bị soft-delete (`user.getDeletedAt() != null` → `409 USER_ALREADY_DELETED`).
   - Kiểm tra `ensureNotLastActiveAdmin(...)` → `userRepository.lockActiveAdminIds()` (cấm xóa Admin active cuối cùng, `409 CANNOT_DELETE_LAST_ADMIN`).
   - Cập nhật thông tin User:
     - `user.setEmail(buildAnonymizedEmail(user.getId()))` (`deleted.<id>.<uuid>@deleted.smartshop.invalid`)
     - `user.setStatus(UserStatus.INACTIVE)`
     - `user.setDeletedAt(LocalDateTime.now())`
     - `incrementTokenVersion(user)`
   - Lưu bằng `userRepository.saveAndFlush(user)` và trả về `AdminUserResponse`.
   - **Hiện trạng:** Chưa xóa `users.avatar_url` và chưa detach `media_links (USER, USER_AVATAR)`.

---

## B. Current Avatar Lifecycle

1. **Các điểm ghi `users.avatar_url` được xác minh trong codebase:**
   - `UserService.updateAvatar(Long userId, Long mediaId)` (`PUT /api/v1/users/me/avatar`):
     - Khóa User bằng `requireActiveUser(userId, true)` (`lockByIdForUpdate`, yêu cầu `deletedAt == null && status == ACTIVE`).
     - Detach các `media_links (MediaEntityType.USER)` cũ qua `mediaLinkService.detachMedia(...)`, attach `mediaId` mới (`MediaPurpose.USER_AVATAR`), và lưu URL R2 công khai vào `users.avatar_url`.
   - `GoogleAuthService` (dòng 187):
     - Khi đăng ký tài khoản mới qua Google OAuth, gán `.avatarUrl(sanitizePictureUrl(googleUser.picture()))` — đây là **external URL** (Google profile picture), không có bản ghi `MediaFile` hay `MediaLink`.
2. **Các điểm đọc `users.avatar_url`:**
   - `UserResponse`, `AdminUserResponse`, `ProfileService`, `ChatService` (`ConversationParticipantDto`), `SocialAuthorSummary`, `PublicStoreOwnerSummary`, `VideoService`, `VideoInteractionService`.
3. **Đồng bộ `avatar_url` ↔ `media_links`:**
   - Với `MediaLinkService.isPurposeCompatibleWithEntityType`, `MediaEntityType.USER` chỉ chấp nhận duy nhất `MediaPurpose.USER_AVATAR`.
   - Tuy nhiên, có thể tồn tại trạng thái: (a) User không có avatar (`avatar_url == null`, không có link), (b) User có external/Google avatar (`avatar_url != null`, không có `MediaFile`/`MediaLink`), (c) User có R2 avatar (`avatar_url` + `media_links`), hoặc (d) `MediaFile` đang `snapshot_protected = true` hoặc còn được tham chiếu bởi entity khác.
   - Do `Pre-Delete Verification Gate` (`MediaReferenceSafetyService`) kiểm tra `users.avatar_url`, nếu detach `media_links` mà quên clear `users.avatar_url = null`, Outbox Worker sẽ từ chối xóa R2 và đánh dấu outbox `FAILED`.

---

## C. Cascade Detach & Locking / Transaction Analysis

1. **Khả năng dùng `MediaLinkService.detachMedia(...)` vs `detachAllMediaForCascadeCleanup(...)`:**
   - `MediaLinkService.detachMedia(actorUserId, MediaEntityType.USER, targetUserId, ...)` gọi `lockAndAuthorizeTargetEntity`, yêu cầu `user.getId().equals(actorUserId)` và `user.getStatus() == UserStatus.ACTIVE`. Vì `softDeleteUser` do Admin (`actorUserId != targetUserId`) gọi, `detachMedia` sẽ ném `403 ACCESS_DENIED`.
   - `MediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(targetUserId))` được thiết kế riêng cho luồng cascade từ parent entity đã được caller authorize và lock trong cùng transaction:
     - Truy vấn `media_links` theo `(USER, targetUserId)`.
     - Khóa `media_files` theo `id ASC FOR UPDATE`, xóa `media_links` trong batch.
     - Gọi `enqueueDeleteOrRetainDetachedMedia(...)` (giữ `ATTACHED` nếu còn link khác, chuyển `RETAINED` nếu `snapshot_protected = true`, hoặc chuyển `PENDING_DELETE` + tạo outbox với `deleteGraceMinutes = 60`).
2. **Thứ tự khóa và phân tích Deadlock:**
   - Trong `AdminUserService.softDeleteUser`:
     1. `users` (`lockByIdForUpdate(targetUserId)`)
     2. `roles / active admins` (`lockActiveAdminIds()`)
     3. `media_files` (`ORDER BY id ASC FOR UPDATE` bên trong `detachAllMediaForCascadeCleanup`)
   - So sánh với `UserService.updateAvatar`:
     1. `users` (`lockByIdForUpdate(userId)`)
     2. `media_files` (`ORDER BY id ASC FOR UPDATE`)
   - Cả hai luồng cùng khóa `users` **đầu tiên** trước `media_files` → **không có chu trình deadlock AB-BA**, đồng thời `updateAvatar` bị chặn ngay khi User đã bị `softDeleteUser` (`deletedAt != null`, `status = INACTIVE`).
   - Toàn bộ nằm trong `@Transactional` của `softDeleteUser`; nếu `detachAllMediaForCascadeCleanup` hoặc `saveAndFlush` lỗi, transaction rollback hoàn toàn.

---

## D. Risks and Edge Cases

1. **External / Google Avatar URL:** `user.getAvatarUrl()` có thể là URL ngoài không có `MediaFile`/`MediaLink`. Khi gọi `user.setAvatarUrl(null)` và `detachAllMediaForCascadeCleanup(USER, List.of(targetUserId))`, không có link nào bị tìm thấy nên không tạo outbox giả và không gọi R2.
2. **Avatar `snapshot_protected = true` hoặc dùng chung:** `detachAllMediaForCascadeCleanup` tự động chuyển sang `RETAINED` (hoặc giữ `ATTACHED` nếu còn `media_links` ở entity khác), không tạo outbox xóa vật lý.
3. **Media khác của User (ví dụ `SOCIAL_POST`, `PRODUCT_REVIEW`, `VIDEO`):** Sử dụng `MediaEntityType` khác (`SOCIAL_POST`, `PRODUCT_REVIEW`, `VIDEO`, v.v.), nên `detachAllMediaForCascadeCleanup(MediaEntityType.USER, ...)` tuyệt đối không ảnh hưởng các media khác thuộc về User đó.
4. **Dữ liệu hiển thị lịch sử:** Theo quyết định PO, `users.avatar_url` được clear về `null` khi soft-delete; các DTO công khai/quản trị đã nhận `null` và UI fallback hiển thị mặc định, không làm thay đổi email anonymization, `tokenVersion`, `deleted_at`, hay chính sách lịch sử đơn hàng/review.

---

## E. Recommended Implementation (Chờ PO duyệt để triển khai)

1. Inject `MediaLinkService` vào `AdminUserService`.
2. Trong `AdminUserService.softDeleteUser(Long actorUserId, Long targetUserId)` (sau `lockUserOrThrow`, `deletedAt == null` check, và `ensureNotLastActiveAdmin`):
   - Gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(user.getId()))`.
   - Đặt `user.setAvatarUrl(null)`.
   - Giữ nguyên logic ẩn danh email, `status = INACTIVE`, `deletedAt = now`, `incrementTokenVersion(user)`, `saveAndFlush(user)`.
3. Không sửa schema, không thêm dependency, không sửa API contract.

---

## F. Detailed Test Plan

Bổ sung integration tests trong `AdminUserIntegrationTest` (sử dụng `@MockitoBean StorageProvider` nếu cần verify `never().deleteObject`):
1. Soft-delete User có R2 avatar (`MediaEntityType.USER`, `USER_AVATAR`): `users.avatar_url == null`, `media_links` bị xóa, `MediaFile.status == PENDING_DELETE`, có row trong `media_delete_outbox` với grace period 60 phút, không xóa R2 ngay.
2. Soft-delete User có avatar `snapshot_protected = true`: `users.avatar_url == null`, `media_links` bị xóa, `MediaFile.status == RETAINED`, không có outbox.
3. Soft-delete User có external/Google `avatar_url` (không có `MediaFile`/`MediaLink`): `users.avatar_url == null`, không phát sinh lỗi và không tạo outbox giả.
4. Soft-delete User không có avatar (`avatar_url == null`): hoạt động bình thường.
5. Media link khác không thuộc `MediaEntityType.USER` (ví dụ `SOCIAL_POST` hoặc `PRODUCT_REVIEW` của User đó): không bị detach.
6. Transaction rollback khi `detachAllMediaForCascadeCleanup` (hoặc `saveAndFlush`) ném lỗi: giữ nguyên `status`, `deletedAt`, `email`, `avatar_url`, `media_links`.
7. Regression & Authorization: giữ nguyên kiểm tra quyền `ADMIN`, cấm tự xóa, cấm xóa Admin cuối cùng, anonymize email, tăng `tokenVersion`, và suspend public store/products.

---

## G. Documentation Changed

- Tạo mới `docs/media-cleanup/MEDIA-CLEANUP-02C-AUDIT.md`.
- Append mục `TASK MEDIA-CLEANUP-02C – USER AVATAR CLEANUP AUDIT` vào cuối `docs/10-Progress-Log3.md`.

---

## H. Status

`AUDIT COMPLETE – AWAITING PO REVIEW`

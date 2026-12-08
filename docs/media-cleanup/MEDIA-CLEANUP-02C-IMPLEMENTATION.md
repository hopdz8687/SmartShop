# MEDIA-CLEANUP-02C – USER AVATAR CLEANUP IMPLEMENTATION

> **Task:** `MEDIA-CLEANUP-02C`  
> **Trạng thái:** `AWAITING REVIEW`  
> **Phạm vi:** Triển khai dọn `USER_AVATAR` và clear `users.avatar_url` khi Admin soft-delete User trong `AdminUserService.softDeleteUser(...)`, tái sử dụng hoàn toàn Media Lifecycle hiện tại.

---

## 1. Mục tiêu

Khi Admin thực hiện soft-delete User (`DELETE /api/v1/admin/users/{userId}` → `AdminUserService.softDeleteUser`):
- Clear `users.avatar_url` về `null`.
- Cascade detach media links thuộc `MediaEntityType.USER` (`USER_AVATAR`) qua `MediaLinkService.detachAllMediaForCascadeCleanup(...)`.
- Giữ nguyên email anonymization, `status = INACTIVE`, `deleted_at`, `tokenVersion`, không hard-delete User và không thay đổi API contract hoặc chính sách lịch sử dữ liệu.

---

## 2. Những thay đổi đã thực hiện

1. **`AdminUserService.java`:**
   - Inject `MediaLinkService`.
   - Trong `softDeleteUser(Long actorUserId, Long targetUserId)` (`@Transactional`), sau khi `lockUserOrThrow(targetUserId)`, kiểm tra `deletedAt == null`, và kiểm tra `ensureNotLastActiveAdmin(...)`:
     - Gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(user.getId()))`.
     - Gọi `user.setAvatarUrl(null)`.
     - Giữ nguyên logic ẩn danh email, `status = UserStatus.INACTIVE`, `deletedAt`, `incrementTokenVersion(user)`, và `saveAndFlush(user)`.
2. **`AdminUserIntegrationTest.java`:**
   - Bổ sung 2 integration tests mới (`softDeleteUserCleansUpR2AvatarPreservesProtectedAndOtherEntityMediaAndHandlesExternalOrEmptyAvatar` và `softDeleteUserRollsBackCompletelyWhenCascadeDetachFails`) bao phủ: R2 avatar thông thường (grace period 60 phút), `snapshot_protected` (`RETAINED`), external/Google avatar URL, user không có avatar, media entity khác (`SOCIAL_POST`), transaction rollback khi cascade detach thất bại, và regression.

---

## 3. Transaction & Locking

Thứ tự khóa trong `AdminUserService.softDeleteUser` (`@Transactional`):
1. `users`: `userRepository.lockByIdForUpdate(targetUserId)` (`SELECT * FROM users WHERE id = :id FOR UPDATE`).
2. `roles / active admins`: `userRepository.lockActiveAdminIds()`.
3. `media_files`: khóa theo `id ASC FOR UPDATE` bên trong `MediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(user.getId()))`.

Thứ tự `users -> media_files` đồng nhất với `UserService.updateAvatar` (cũng khóa `users` trước rồi mới khóa `media_files`), giúp tránh chu trình deadlock với luồng cập nhật avatar của chính User đó. Toàn bộ thao tác nằm trong cùng một transaction nên nếu cascade detach thất bại, toàn bộ soft-delete rollback.

---

## 4. Media Lifecycle Safety

- Chỉ truy vấn và detach `MediaEntityType.USER` (`USER_AVATAR`), không ảnh hưởng `SOCIAL_POST`, `PRODUCT_REVIEW`, `VIDEO`, v.v.
- `MediaFile` dùng chung hoặc có `snapshot_protected == true` không bị đưa vào `media_delete_outbox` (`ATTACHED` hoặc `RETAINED`).
- Media không còn tham chiếu chuyển sang `PENDING_DELETE` và tạo `media_delete_outbox` (`PENDING`, `next_retry_at = now + 60m`), tiếp tục đi qua `Pre-Delete Verification Gate`.
- External/Google URL không có `MediaLink` nên chỉ clear `users.avatar_url = null`, không tạo outbox giả.

---

## 5. Kết quả kiểm thử

Lệnh đã chạy:
`.\mvnw.cmd test "-Dtest=AdminUserIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupSafetyGateIntegrationTest"`

- Kết quả: **26 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)**, trong đó `AdminUserIntegrationTest` đạt **9/9 pass**.
- `git diff --check`: xác nhận sau khi hoàn tất tài liệu.

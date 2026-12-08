# ADMIN-SOCIAL-02B – FRONTEND WRITE CONTROLS (ADMIN DELETE + PIN/PRIORITY)

- **Task ID:** `ADMIN-SOCIAL-02B`
- **Trạng thái:** `AWAITING PO REVIEW`
- **Tài liệu liên quan:** [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md), [ADMIN-SOCIAL-01B-BACKEND-WRITE-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-01B-BACKEND-WRITE-APIS.md), [ADMIN-SOCIAL-02-FRONTEND.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-02-FRONTEND.md)
- **Ngày hoàn thành:** 2026-12-09

---

## 1. Source Audit

- Đã đối chiếu trực tiếp:
  - Backend: `AdminSocialModerationController.java`, `AdminSocialPostPriorityResponse.java`, `AdminDeleteSocialRequest.java`, `UpdateSocialPostPinRequest.java`, `UpdateSocialPostPriorityRequest.java`, `SocialModerationService.java`.
  - Frontend: `adminSocialApi.js`, `useAdminSocialModeration.js`, `AdminSocialModerationPage.jsx`, `AdminSocialPostsSection.jsx`, `AdminSocialPostCard.jsx`, `AdminSocialPostDetailDialog.jsx`, `AdminSocialCommentsTree.jsx`, `AdminSocialModerationLogsSection.jsx`, `socialFormatters.js`.
- Xác nhận convention unwrap: `apiClient` trả `AxiosResponse`, `adminSocialApi.*` trả `res.data` (`ApiResponse`), hooks unwrap `res.data` đúng 1 lần.

---

## 2. UI Components thay đổi / tạo mới

- **Tạo mới:**
  - `frontend/src/features/social/components/AdminSocialPinPriorityDialog.jsx`: Form chỉnh tổng hợp `pinned`, `priorityLevel` (`0..1000`), `priorityUntil` (`datetime-local` theo `Asia/Ho_Chi_Minh`, chuyển sang `LocalDateTime` `YYYY-MM-DDTHH:mm:ss` không thêm `Z`/offset), checkbox xóa thời hạn (`clearPriorityUntil`), ô lý do (max 1000 ký tự), kiểm tra no-op, và khu vực xác nhận `Reset Priority` riêng (`pinned=false, priorityLevel=0, priorityUntil=null`). Đối với bài `HIDDEN`: hiển thị cảnh báo yêu cầu khôi phục (`RESTORE`) tại tab Báo cáo trước khi ghim/ưu tiên lại, vô hiệu hóa các trường chỉnh sửa và ẩn nút `Lưu thay đổi`; chỉ cho phép `Reset Priority` khi bài viết đang có cấu hình ưu tiên cũ.
  - `frontend/src/features/social/components/AdminSocialDeleteDialog.jsx`: Modal xác nhận xóa cho cả `POST` và `COMMENT` (cảnh báo soft delete `DELETED`, Media Cleanup/Delete Outbox ở backend, và cảnh báo xóa subtree các replies chưa `DELETED` đối với comment).
- **Cập nhật:**
  - `frontend/src/features/social/components/AdminSocialPostCard.jsx`: Hiển thị badge `Đang ghim`/`Ghim (Hết hạn)`, `Ưu tiên: {level}`, thời hạn & trạng thái hiệu lực; bổ sung nút `Pin / Ưu tiên` và `Xóa` (ẩn hoàn toàn khi bài viết đã `DELETED`).
  - `frontend/src/features/social/components/AdminSocialPostDetailDialog.jsx`: Hiển thị trạng thái ghim/ưu tiên/thời hạn và nút `Pin / Ưu tiên`, `Xóa bài viết` (ẩn khi `DELETED`).
  - `frontend/src/features/social/components/AdminSocialCommentsTree.jsx`: Bổ sung nút `Xóa` cho từng comment chưa `DELETED` (ẩn khi `DELETED`).
  - `frontend/src/features/social/components/AdminSocialPostsSection.jsx`: Kết nối 4 mutations, thông báo thành công, đóng Detail Dialog nếu bài đang xem bị xóa, giữ dialog & input khi lỗi, khóa double submit.
  - `frontend/src/features/social/components/AdminSocialModerationLogsSection.jsx` & `socialFormatters.js`: Bổ sung nhãn tiếng Việt & badge cho `ADMIN_DELETE_POST`, `ADMIN_DELETE_COMMENT`, `PIN_POST`, `UNPIN_POST`, `UPDATE_PRIORITY`, `RESET_PRIORITY` và error codes (`POST_HIDDEN_CANNOT_PRIORITIZE`, `INVALID_PRIORITY_LEVEL`, `INVALID_PRIORITY_UNTIL`).

---

## 3. API Methods & Hooks

- **`adminSocialApi.js`:** `deletePost`, `deleteComment`, `updatePostPin`, `updatePostPriority`, `resetPostPriority`.
- **`useAdminSocialModeration.js`:**
  - `useAdminDeleteSocialPostMutation`
  - `useAdminDeleteSocialCommentMutation`
  - `useAdminUpdateSocialPostPinMutation`
  - `useAdminUpdateSocialPostPriorityMutation`
  - `useAdminResetSocialPostPriorityMutation`
  *(Tất cả đều đặt `retry: false`.)*

---

## 4. Payload & Response Contract

- `DELETE /api/v1/admin/social/posts/{postId}` (`{ reason? }`) → `SocialModerationLogResponse`.
- `DELETE /api/v1/admin/social/comments/{commentId}` (`{ reason? }`) → `SocialModerationLogResponse`.
- `PUT /api/v1/admin/social/posts/{postId}/pin` (`{ pinned, priorityUntil?, clearPriorityUntil?, reason? }`) → `AdminSocialPostPriorityResponse`.
- `PUT /api/v1/admin/social/posts/{postId}/priority` (`{ pinned?, priorityLevel?, priorityUntil?, clearPriorityUntil?, reason? }`) → `AdminSocialPostPriorityResponse`.
- `POST /api/v1/admin/social/posts/{postId}/priority/reset` (`{ reason? }`) → `AdminSocialPostPriorityResponse`.

---

## 5. Cache Invalidation

- **Delete Post:** invalidate `postsGroup()`, `postDetail(postId)`, `postCommentsGroup()`, `reportsGroup()`, `logsGroup()`, `socialKeys.feeds()`, `socialKeys.detail(postId)` (và refresh khi `409`/`404`).
- **Delete Comment:** invalidate `['admin', 'social', 'post-comments', postId]`, `postDetail(postId)`, `postsGroup()`, `reportsGroup()`, `logsGroup()`, `socialCommentKeys.all`, `socialKeys.detail(postId)`.
- **Pin / Priority / Reset:** invalidate `postsGroup()`, `postDetail(postId)`, `logsGroup()`, `socialKeys.feeds()`.

---

## 6. Error Handling

- Map đầy đủ trong `socialFormatters.js` (`POST_NOT_FOUND`, `POST_ALREADY_DELETED`, `COMMENT_NOT_FOUND`, `COMMENT_ALREADY_DELETED`, `POST_HIDDEN_CANNOT_PRIORITIZE`, `INVALID_PRIORITY_LEVEL`, `INVALID_PRIORITY_UNTIL`, `MODERATION_NOTE_TOO_LONG`) cùng xử lý `403`/network qua `mapSocialErrorMessage`.
- Khi mutation lỗi: giữ nguyên dialog và dữ liệu Admin đã nhập để chỉnh sửa/thử lại; không hiển thị thông báo thành công trước khi mutation hoàn tất.

---

## 7. Test / Build Results & Phần chưa kiểm thử

- `npm.cmd --prefix c:\Projects\SmartShop\frontend run lint` (`oxlint`): **0 errors**, 5 pre-existing warnings ở các file khác (`exit code 0`).
- `npm.cmd --prefix c:\Projects\SmartShop\frontend run build` (`vite build`): **`✓ 3419 modules transformed.`, `✓ built in 2.05s`** (`exit code 0`).
- `git diff --check`: **`exit code 0`**.
- **Chưa kiểm thử trong task này:** Chưa chạy kiểm thử trình duyệt/E2E runtime (cần PO / `ADMIN-SOCIAL-03` kiểm tra thực tế thao tác trên `/admin/social`).

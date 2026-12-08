# ADMIN-SOCIAL-02 – ADMIN SOCIAL FRONTEND (READ-ONLY POSTS MANAGEMENT)

- **Task ID:** `ADMIN-SOCIAL-02`
- **Trạng thái:** `AWAITING PO REVIEW`
- **Tài liệu liên quan:** [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md), [ADMIN-SOCIAL-01A-BACKEND-READ-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-01A-BACKEND-READ-APIS.md)
- **Ngày hoàn thành:** 2026-12-08

---

## 1. Phạm vi

Mở rộng trang `/admin/social` (`AdminSocialModerationPage.jsx`) thành 3 tab:
1. **Bài viết** (mặc định): Tra cứu toàn bộ bài viết hệ thống (chế độ chỉ đọc / Read-Only), lọc/tìm kiếm/phân trang server-side, xem chi tiết bài viết và cây bình luận đa tầng.
2. **Báo cáo**: Giữ nguyên toàn bộ chức năng xử lý báo cáo (`RESOLVE_HIDE`, `DISMISS`) và `HIDE`/`RESTORE` trực tiếp từ card báo cáo.
3. **Nhật ký kiểm duyệt**: Giữ nguyên bộ lọc và hiển thị nhật ký kiểm duyệt.

---

## 2. API sử dụng

Tất cả qua `frontend/src/features/social/api/adminSocialApi.js` (dùng `apiClient`):
- `adminSocialApi.getPosts({ keyword, status, authorUserId, hasMedia, page, size, sort })` → `GET /api/v1/admin/social/posts`
- `adminSocialApi.getPostDetail(postId)` → `GET /api/v1/admin/social/posts/{postId}`
- `adminSocialApi.getPostComments(postId, { page, size })` → `GET /api/v1/admin/social/posts/{postId}/comments`

---

## 3. Component và Hooks

- **Tạo mới (`frontend/src/features/social/components/`):**
  - `AdminSocialPostsSection.jsx`: Quản lý state lọc, debounce 300ms cho `keyword` và `authorUserId`, validate số nguyên dương cho `authorUserId`, reset `page = 0` khi đổi bộ lọc, hiển thị skeleton/error/empty/list/pagination và dialog chi tiết.
  - `AdminSocialPostFilters.jsx`: Thanh tìm kiếm `keyword`, input `authorUserId`, select `hasMedia`, select `sort` (`newest`, `oldest`, `updated`), pills lọc `status` (`Tất cả`, `PUBLISHED`, `HIDDEN`, `DELETED`), chọn `size` (`10`, `20`, `50`), nút `Xóa bộ lọc` và `Làm mới`.
  - `AdminSocialPostCard.jsx`: Hiển thị `#id`, badge trạng thái, badge số báo cáo chờ xử lý, tác giả, thời gian tạo/cập nhật, `contentPreview` dạng plain text, và các số liệu (`reactionCount`, `commentCount`, `shareCount`, `mediaCount`), nút `Xem chi tiết`.
  - `AdminSocialPostDetailDialog.jsx`: Modal chi tiết (`AdminUserModalFrame` `max-w-4xl`, key theo `postId`) hiển thị nội dung đầy đủ, tác giả, mốc thời gian, reaction breakdown, media đính kèm (ảnh/video dùng `item.url` do backend cung cấp + fallback khi lỗi, không lộ `storageKey`/`uploadToken`/`claimToken`), sản phẩm gắn thẻ và cây bình luận.
  - `AdminSocialCommentsTree.jsx`: Phân trang theo root comment (`AdminSocialPagination`), dựng đệ quy toàn bộ `replies` theo cấu trúc cây (`depth`, `parentCommentId`, `status` `VISIBLE`/`HIDDEN`/`DELETED`, `hiddenByLogId`, `media`, `pendingReportCount`), hỗ trợ thu gọn/mở rộng từng nhánh.
- **Cập nhật:**
  - `frontend/src/features/social/api/adminSocialApi.js`
  - `frontend/src/features/social/hooks/useAdminSocialModeration.js`
  - `frontend/src/features/social/pages/AdminSocialModerationPage.jsx`
  - `frontend/src/features/social/utils/socialFormatters.js` (bổ sung `INVALID_SORT`)

---

## 4. Query Key & Cache Strategy

Trong `adminSocialKeys` (`useAdminSocialModeration.js`):
- `postsGroup: () => ['admin', 'social', 'posts']`
- `posts: (filters) => ['admin', 'social', 'posts', keyword, status, authorUserId, hasMedia, page, size, sort]`
- `postDetailGroup: () => ['admin', 'social', 'post-detail']`
- `postDetail: (postId) => ['admin', 'social', 'post-detail', postId]`
- `postCommentsGroup: () => ['admin', 'social', 'post-comments']`
- `postComments: (postId, { page, size }) => ['admin', 'social', 'post-comments', postId, page, size]`

Quy tắc:
- Tách biệt hoàn toàn khỏi public `socialKeys`.
- `useAdminSocialPostsQuery` và `useAdminSocialPostCommentsQuery` dùng `placeholderData: keepPreviousData`.
- `useAdminSocialPostDetailQuery` và `useAdminSocialPostCommentsQuery` chỉ bật (`enabled`) khi có `postId` nguyên dương hợp lệ.
- `retry: shouldRetryAdminSocialQuery` (không retry lỗi `4xx`).
- Các mutation ở tab Báo cáo cũng invalidate `postsGroup()`, `postDetailGroup()`, `postCommentsGroup()` để đồng bộ dữ liệu khi chuyển tab.
- **Xác minh convention unwrap `ApiResponse`:** `apiClient` trả về `AxiosResponse`; `adminSocialApi.*` trả `res.data` (tức `ApiResponse { success, message, data }`); các hook trong `useAdminSocialModeration.js` trả `res.data` (tức `Page` hoặc `DTO` bên trong `ApiResponse.data`) — thống nhất 100% với `useAdminSocialReportsQuery`, `useAdminSocialModerationLogsQuery` và `useSocialFeedInfiniteQuery`, không bị unwrap 2 lần.

---

## 5. UI / UX đã triển khai

- Giao diện 100% tiếng Việt theo chuẩn shadcn/ui + Tailwind v4 hiện có, responsive trên desktop/tablet/mobile.
- Skeleton loading khi tải danh sách, chi tiết, bình luận hoặc đang chờ debounce.
- Empty state rõ ràng kèm nút xóa bộ lọc; Error state kèm thông báo tiếng Việt và nút `Thử lại`.
- Nội dung người dùng hiển thị dạng plain text (`whitespace-pre-wrap break-words`), không dùng `dangerouslySetInnerHTML`.
- Dialog hỗ trợ phím `Escape`, backdrop click và khôi phục focus qua `AdminUserModalFrame`.

---

## 6. Các giới hạn nghiệp vụ

- **Tuyệt đối Read-Only** trên tab `Bài viết`, modal chi tiết và cây bình luận: không có nút xóa bài/bình luận, không có nút chỉnh priority/pin, không gọi API chưa tồn tại.
- Không sửa Backend, SQL, Flyway migration, Media Storage/R2, hay Public Social Feed.
- Giữ nguyên tab `Báo cáo` và `Nhật ký kiểm duyệt`.

---

## 7. Test và kết quả thực tế

- `npm.cmd --prefix c:\Projects\SmartShop\frontend run lint` (`oxlint`): **0 errors**, 5 pre-existing warnings trên các file khác (`exit code 0`).
- `npm.cmd --prefix c:\Projects\SmartShop\frontend run build` (`vite build`): **`✓ 3417 modules transformed.`, `✓ built in 2.59s`** (`exit code 0`).
- `git diff --check`: **`exit code 0`**.
- **Lưu ý:** Dự án frontend chưa có unit/component test runner và chưa chạy kiểm thử trình duyệt/E2E runtime trong task này (dành cho `ADMIN-SOCIAL-03`).

---

## 8. Các điểm chưa hoàn thành (thuộc task sau)

- Kiểm thử trình duyệt/E2E runtime cho luồng `/admin/social` (`ADMIN-SOCIAL-03`).
- Chức năng Admin Delete Post/Comment & Priority (`ADMIN-SOCIAL-01B` / sau khi PO duyệt Master Plan).

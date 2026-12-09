# ADMIN-VIDEO-02B – Frontend Admin Video Management (`/admin/videos`)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Branch:** `main`
- **Phạm vi:** Frontend ReactJS + Vite cho trang quản trị Video `/admin/videos` (chỉ `ROLE_ADMIN`), tích hợp đầy đủ Read/Write APIs của `ADMIN-VIDEO-02A`. Không sửa Backend, không thêm dependency mới, không commit/push Git.

---

## 1. Kiến trúc và cấu trúc Frontend

Tuân thủ kiến trúc feature-based hiện tại của SmartShop (`frontend/src/features/video/`) và đồng bộ design system với `/admin/social` (`AppShell`, `AdminUserModalFrame`, `Card`, `Alert`, `Button`, `Input`, `Label`, `Skeleton`):

- **API Service:** [adminVideoApi.js](file:///c:/Projects/SmartShop/frontend/src/features/video/api/adminVideoApi.js)
- **Formatters & Error Mapping:** [adminVideoFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/video/utils/adminVideoFormatters.js) (tái sử dụng thêm `formatCompactCount`, `formatVideoPrice` từ [videoFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/video/utils/videoFormatters.js))
- **React Query Hooks:** [useAdminVideos.js](file:///c:/Projects/SmartShop/frontend/src/features/video/hooks/useAdminVideos.js)
- **Page:** [AdminVideosPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/pages/AdminVideosPage.jsx)
- **Components:**
  - [AdminVideoFilters.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoFilters.jsx)
  - [AdminVideoCard.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoCard.jsx)
  - [AdminVideoDetailDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoDetailDialog.jsx)
  - [AdminVideoCommentsTree.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoCommentsTree.jsx)
  - [AdminVideoPinPriorityDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoPinPriorityDialog.jsx)
  - [AdminVideoDeleteDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoDeleteDialog.jsx)
  - [AdminVideoModerationLogsSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoModerationLogsSection.jsx)
  - [AdminVideoPagination.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoPagination.jsx)
- **Route & Navigation:**
  - [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx): thêm `/admin/videos` trong `<ProtectedRoute allowedRoles={['ADMIN']} />`.
  - [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js): thêm mục `Quản lý Video` (`/admin/videos`) vào nhóm `Quản trị`.

---

## 2. API đã tích hợp

Tất cả qua `apiClient` (Axios trả về `res.data` là envelope `{ success, message, data }`; `adminVideoApi.js` dùng helper `unwrapApiResponse(res)` để unwrap đúng `res.data.data` một lần):
- `GET /api/v1/admin/videos` (`keyword`, `userId`, `productId`, `pinnedOnly`, `page`, `size <= 50`, `sort`: `newest` | `oldest` | `priority`)
- `GET /api/v1/admin/videos/{videoId}`
- `GET /api/v1/admin/videos/{videoId}/comments` (`page`, `size`)
- `GET /api/v1/videos/{videoId}/comments/{commentId}/replies` (`page`, `size` – tái sử dụng API phân trang replies hiện có của `VideoController` để tải đầy đủ phản hồi khi `hasMoreReplies = true`)
- `GET /api/v1/admin/videos/moderation-logs` (`targetType`, `targetId`, `actorUserId`, `action`, `page`, `size`)
- `DELETE /api/v1/admin/videos/{videoId}` (body optional `{ reason }`)
- `DELETE /api/v1/admin/videos/{videoId}/comments/{commentId}` (body optional `{ reason }`)
- `PUT /api/v1/admin/videos/{videoId}/priority` (`pinned`, `priorityLevel`, `priorityUntil`, `clearPriorityUntil`, `reason`)
- `POST /api/v1/admin/videos/{videoId}/priority/reset` (body optional `{ reason }`)

---

## 3. Luồng nghiệp vụ & UI/UX đã triển khai

### 3.1. Tổng quan & Danh sách Video (Video-first UI)
- Header `Quản lý Video` kèm 2 tab: **Danh sách Video** (mặc định) và **Nhật ký kiểm duyệt**.
- 3 thẻ thống kê chỉ dùng dữ liệu thật từ API (`totalElements`, số video đang ưu tiên trên trang hiện tại, và `page + 1 / totalPages`); **không** tự bịa số liệu thống kê toàn hệ thống khi API chưa cung cấp.
- Bộ lọc gọn: tìm kiếm `keyword` (debounce 300ms), `sort`, pill filter `pinnedOnly`, khu vực thu gọn `Lọc theo ID` (`userId`, `productId`), nút `Xóa bộ lọc` & `Làm mới`. Đổi filter tự động reset `page` về `0`.
- `AdminVideoCard`: hiển thị media preview theo đúng loại (`resolveMediaKind`: `<video>` cho `VIDEO`, `<img>` cho `IMAGE`, placeholder `<Film>`/`<FileText>` khi thiếu/lỗi/loại tệp khác), đọc đúng `video.media.url` (không dùng `mediaUrl` hay `durationMs`), badge `#id`, badge `Đang ghim` / `Đã ghim (hết hạn)` / `Ưu tiên: <level>` / `Hết hạn ưu tiên`, thời hạn `priorityUntil`, caption plain-text, người đăng, sản phẩm liên kết, lượt thích/bình luận và 3 nút thao tác (`Chi tiết`, `Pin / Ưu tiên`, `Xóa`).
- Tuyệt đối không hiển thị `storageKey`, `uploadToken`, `claimToken`, hoặc signed URL nội bộ.

### 3.2. Chi tiết Video, Mapping Media DTO & Cây bình luận
- **Mapping Media DTO thực tế:**
  - `VideoMediaSummary` (`AdminVideoSummaryResponse.media`, `AdminVideoDetailResponse.media`): `mediaId`, `url`, `mimeType`, `sizeBytes`.
  - `VideoCommentMediaSummary` (`VideoCommentResponse.media`): `mediaId`, `mediaType`, `mimeType`, `url`, `sizeBytes`.
  - `VideoProductSummary` (`product`): `id`, `name`, `slug`, `minPrice`, `primaryImageUrl`.
- `AdminVideoDetailDialog` dùng `AdminUserModalFrame` (`max-w-4xl`), render media theo `resolveMediaKind(detail.media)` (`<video controls>` / `<img>` / placeholder), hiển thị `mediaId`, `mimeType`, `formatMediaSize(sizeBytes)`, caption đầy đủ, người đăng, sản phẩm liên kết (`primaryImageUrl`), cấu hình Pin/Priority và nhúng `AdminVideoCommentsTree` (`key={detail.id}` để reset state khi chuyển video).
- `AdminVideoCommentsTree`:
  - Phân biệt trực quan `Bình luận gốc` và `Phản hồi`.
  - Hiển thị số lượng phản hồi thực tế theo `comment.replyCount`.
  - Khi `hasMoreReplies = true` (Backend mặc định preview tối đa 2 replies), cung cấp thao tác `Xem toàn bộ <replyCount> phản hồi` gọi `GET /api/v1/videos/{videoId}/comments/{commentId}/replies` qua `useInfiniteQuery` (`useAdminVideoCommentRepliesInfiniteQuery`), hỗ trợ `Tải thêm phản hồi` theo trang, deduplicate theo `id`, giữ nguyên dữ liệu đã tải khi thu gọn/mở lại, có loading & error retry state.
  - Media bình luận (`CommentMediaPreview`) phân biệt `IMAGE` (`<img>`), `VIDEO` (`<video controls>`), `OTHER` (icon + `mimeType`/`sizeBytes`), và không render thẻ media lỗi khi thiếu/hỏng URL.

### 3.3. Pin / Priority & Hard Delete Dialogs
- `AdminVideoPinPriorityDialog`: hỗ trợ `pinned`, `priorityLevel` (`0–1000`), `priorityUntil` (`datetime-local` theo `Asia/Ho_Chi_Minh`, không thêm `Z`), `clearPriorityUntil`, `reason` (max 1000 ký tự), cảnh báo khi cấu hình đã hết hạn, chặn submit nếu không có thay đổi (`hasChanges`), và nút `Reset Priority` có bước xác nhận riêng.
- `AdminVideoDeleteDialog`:
  - **Xóa Video:** cảnh báo rõ đây là **Hard Delete** (xóa vĩnh viễn video, likes, comments, replies) và nêu rõ media được xử lý qua **Media Cleanup / Delete Outbox ở Backend**, không xóa R2 trực tiếp từ Frontend.
  - **Xóa Bình luận:** cảnh báo nếu là bình luận gốc có phản hồi thì toàn bộ `replies` trong nhánh cũng bị xóa theo.

---

## 4. Query Keys & Mutation Invalidation

- `adminVideoKeys` tách biệt hoàn toàn với `videoKeys`:
  - `listGroup()` / `list(filters)`
  - `detailGroup()` / `detail(videoId)`
  - `commentsGroup()` / `comments(videoId, pagination)`
  - `commentRepliesGroup()` / `commentReplies(videoId, commentId, size)`
  - `logsGroup()` / `logs(filters)`
- Không retry các lỗi `4xx`. Không fetch `detail`/`comments` khi thiếu `videoId`.
- Sau mutation:
  - `deleteVideo`: invalidate `listGroup`, `logsGroup`, `videoKeys.all`, và `removeQueries` cho `detail(videoId)`, `comments`, `commentReplies` của video đó.
  - `deleteComment`: invalidate `commentsGroup`, `commentRepliesGroup`, `listGroup`, `logsGroup`, `detail(videoId)`, `videoKeys.all`.
  - `updateVideoPriority` / `resetVideoPriority`: invalidate `listGroup`, `logsGroup`, `detail(videoId)`, `videoKeys.all`.

---

## 5. Loading, Empty, Error & Kiểm thử

- **Loading:** Skeleton cho KPI, danh sách video, chi tiết video, cây bình luận, nhật ký kiểm duyệt; disabled button + spinner khi mutation đang pending.
- **Empty & Error:** Empty state phân biệt có/không có bộ lọc; Error state dùng `mapAdminVideoErrorMessage` kèm nút `Thử lại`.
- **Kiểm tra đã chạy:**
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 5 warnings có sẵn từ các file cũ (`StoreStatusBadge.jsx`, `button.jsx`, `SellerProductFormPage.jsx`, `ReviewReportDialog.jsx`, `AdminUserBadges.jsx`).
  - `npm.cmd --prefix frontend run build` (`vite build`): **`✓ built in 2.07s`**, exit code `0`.
  - Đã sửa lỗi API Response Envelope (`unwrapApiResponse(res)` trong `adminVideoApi.js`): trước đây trả `res.data` (envelope `{ success, message, data }`) thay vì `res.data.data`, khiến `AdminVideosPage` đọc `pageData.content` / `pageData.totalElements` bị `undefined` và hiển thị 0 video dù Backend trả 9 video.
  - `git diff --check`: exit code `0`.
- **Chưa kiểm tra:**
  - TypeScript check (`tsc`): project dùng JS/JSX thuần, không có cấu hình TypeScript trong `package.json`.
  - Browser / E2E runtime test cho `/admin/videos` (thuộc `ADMIN-VIDEO-03`).

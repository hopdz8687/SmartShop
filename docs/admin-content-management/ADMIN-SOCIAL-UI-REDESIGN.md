# ADMIN-SOCIAL-UI-REDESIGN – Redesign giao diện quản lý bài viết (`/admin/social`)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Branch:** `main`
- **Phạm vi:** Redesign UI/UX Frontend tại `/admin/social` (ưu tiên tab **Bài viết**). Không sửa Backend, không đổi API contract, không thêm dependency mới, không commit/push Git.

---

## 1. Files đã thay đổi

- [AdminSocialModerationPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/pages/AdminSocialModerationPage.jsx)
- [AdminSocialPostsSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostsSection.jsx)
- [AdminSocialPostFilters.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostFilters.jsx)
- [AdminSocialPostCard.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostCard.jsx)
- [AdminSocialPostDetailDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostDetailDialog.jsx)

---

## 2. Các cải tiến UI/UX đã triển khai

- **Bố cục rộng rãi & đồng bộ:** mở rộng container từ `max-w-5xl` lên `max-w-7xl px-4 py-6 sm:px-6` (đồng bộ với `/admin/products` và `/admin/videos`); cập nhật tiêu đề và mô tả rõ ràng.
- **KPI Summary Cards (dữ liệu thật từ API):**
  - `Tổng bài viết` / `Bài viết khớp bộ lọc` (`totalElements`).
  - `Đang ưu tiên (trang này)` (số bài `priorityActive` trên trang hiện tại).
  - `Có báo cáo chờ (trang này)` (số bài `pendingReportCount > 0` trên trang hiện tại).
  - `Phân trang hiện tại` (`page + 1 / totalPages`).
  - Không hardcode hay bịa số liệu thống kê toàn hệ thống.
- **Bộ lọc tối ưu:** đưa hàng nút trạng thái (`Tất cả`, `Đang hiển thị`, `Đã ẩn`, `Đã xóa`) cùng bộ chọn số bản ghi/trang (`10`/`20`/`50`), `Xóa bộ lọc` và `Làm mới` lên đầu Card bộ lọc; hàng dưới gồm `Tìm kiếm`, `Author User ID`, `Media đính kèm` (`hasMedia`), và `Sắp xếp`.
- **Horizontal Post Management Card (`AdminSocialPostCard`):**
  - Bố cục 2 cột trên desktop (`flex-col lg:flex-row`).
  - Cột chính bên trái: header badges (`#id`, trạng thái, Pin/Priority/Hết hạn, báo cáo chờ), tác giả kèm avatar chữ cái đầu & thời gian tạo/cập nhật, khung nội dung `contentPreview` bấm được để mở chi tiết, nút chỉ báo số lượng Media đính kèm (`mediaCount > 0`), và thời hạn ưu tiên.
  - Cột phải (`lg:w-64 lg:border-l`): lưới chỉ số gọn 2×2 (`Thích`, `Bình luận`, `Chia sẻ`, `Media`) và nhóm nút thao tác rõ phân cấp (`Xem chi tiết` nổi bật, `Pin / Ưu tiên`, `Xóa`).
- **Chi tiết bài viết (`AdminSocialPostDetailDialog`):** mở rộng modal lên `max-w-5xl`, giữ nguyên lazy-loading (`loading="lazy"` cho ảnh, `preload="metadata"` cho video), tagged products, reaction breakdown, cây bình luận và các thao tác kiểm duyệt.

---

## 3. Lưu ý dữ liệu DTO & nghiệp vụ được giữ nguyên

- `AdminSocialPostSummaryResponse` của Backend hiện chỉ trả `mediaCount` (không trả danh sách URL thumbnail hay `mediaType` ở cấp list) và chỉ hỗ trợ lọc `hasMedia` (không có filter `mediaType`). Do đó UI không tự tạo thumbnail giả hoặc bộ lọc không có API hỗ trợ; toàn bộ gallery ảnh/video được tải lazy bên trong `AdminSocialPostDetailDialog`.
- Toàn bộ API contract, debounce, React Query keys/mutations, tab **Báo cáo**, tab **Nhật ký kiểm duyệt**, quy tắc Pin/Priority, Delete và moderation giữ nguyên 100%.

---

## 4. Kiểm thử thực tế

- `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 5 warnings có sẵn từ các file cũ.
- `npm.cmd --prefix frontend run build` (`vite build`): **`✓ built in 2.22s`**, exit code `0`.
- `git diff --check`: exit code `0`.
- **Chưa kiểm thử:** kiểm thử trình duyệt/E2E runtime tương tác trực tiếp trên `/admin/social` (tab Bài viết, Báo cáo, Nhật ký, dialog Chi tiết, Pin/Priority, Xóa).

# ADMIN-PRODUCT-02B – Frontend Admin Product Management (`/admin/products`)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Branch:** `main`
- **Phạm vi:** Frontend ReactJS + Vite cho trang quản trị Sản phẩm `/admin/products` (chỉ `ROLE_ADMIN`), tích hợp đầy đủ các API Admin Product của `ADMIN-PRODUCT-02A`. Không sửa Backend, không thêm dependency mới, không commit/push Git.

---

## 1. Kiến trúc và cấu trúc Frontend

Tuân thủ kiến trúc feature-based (`frontend/src/features/catalog/`) và tái sử dụng các helper/UI có sẵn (`AppShell`, `AdminUserModalFrame`, `catalogFormatters.js`, `getProductGalleryImages` từ `productMedia.js`):

- **API Service:** [adminProductApi.js](file:///c:/Projects/SmartShop/frontend/src/features/catalog/api/adminProductApi.js) (có helper `unwrapApiResponse(res)` unwrap envelope `{ success, message, data }`)
- **Formatters & Error Mapping:** [adminProductFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/catalog/utils/adminProductFormatters.js)
- **React Query Hooks:** [useAdminProducts.js](file:///c:/Projects/SmartShop/frontend/src/features/catalog/hooks/useAdminProducts.js)
- **Page:** [AdminProductsPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/pages/AdminProductsPage.jsx)
- **Components:**
  - [AdminProductFilters.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/components/AdminProductFilters.jsx)
  - [AdminProductDetailDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/components/AdminProductDetailDialog.jsx)
  - [AdminProductStatusDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/components/AdminProductStatusDialog.jsx)
  - [AdminProductPinPriorityDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/components/AdminProductPinPriorityDialog.jsx)
  - [AdminProductDeleteDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/components/AdminProductDeleteDialog.jsx)
  - [AdminProductModerationLogsSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/components/AdminProductModerationLogsSection.jsx)
  - [AdminProductPagination.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/components/AdminProductPagination.jsx)
- **Route & Navigation:**
  - [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx): thêm `/admin/products` trong `<ProtectedRoute allowedRoles={['ADMIN']} />`.
  - [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js): thêm mục `Quản lý Sản phẩm` (`/admin/products`) vào nhóm `Quản trị`.

---

## 2. API đã tích hợp

- `GET /api/v1/admin/products` (`status`, `storeId`, `categoryId`, `keyword`, `includeDeleted`, `deletedOnly`, `pinnedOnly`, `page`, `size <= 50`, `sort`: `newest` | `oldest` | `updated` | `priority`)
- `GET /api/v1/admin/products/{id}`
- `PUT /api/v1/admin/products/{id}/status` (`{ status, reason? }`)
- `DELETE /api/v1/admin/products/{id}` (`{ reason? }`)
- `PUT /api/v1/admin/products/{id}/priority` (`{ pinned, priorityLevel, priorityUntil, clearPriorityUntil, reason }`)
- `POST /api/v1/admin/products/{id}/priority/reset` (`{ reason? }`)
- `GET /api/v1/admin/products/moderation-logs` (`productId`, `actorUserId`, `action`, `page`, `size`)
- `GET /api/v1/admin/categories` (tải danh sách danh mục thật cho dropdown bộ lọc)

---

## 3. Chức năng & UI/UX đã triển khai

- **Header & KPI Cards:** dùng dữ liệu thật từ API (`totalElements`, số sản phẩm đang ưu tiên trên trang hiện tại, `page + 1 / totalPages`).
- **2 Tab:** **Danh sách Sản phẩm** (mặc định) và **Nhật ký kiểm duyệt**.
- **Bảng quản lý sản phẩm ưu tiên hình ảnh:**
  - Thumbnail `64x64` (`object-cover`, có fallback `ImageOff`, làm mờ + grayscale với sản phẩm đã xóa mềm).
  - Tên sản phẩm nổi bật, `#id`, thương hiệu, số lượng biến thể; danh mục, tên cửa hàng & người bán; khoảng giá VND (`formatPriceRange`); tồn kho & lượt bán; badge trạng thái (`ACTIVE`, `PENDING`, `DRAFT`, `REJECTED`, `INACTIVE`, `DELETED`), badge `Ghim`, `priorityLevel`, `Hết hạn`; thời gian cập nhật; các nút thao tác (`Chi tiết`, `Pin / Ưu tiên`, `Xóa mềm`).
  - *Lưu ý DTO:* `AdminProductSummaryResponse` hiện không trả về danh sách SKU trên từng dòng list (chỉ có trong `AdminProductDetailResponse.variants`), nên cột danh sách hiển thị `#id · brand · variantCount` và toàn bộ SKU hiển thị rõ trong bảng biến thể ở dialog Chi tiết.
- **Bộ lọc:** tìm kiếm `keyword` (debounce 300ms, hỗ trợ tên/brand/SKU biến thể/cửa hàng theo Backend), dropdown Trạng thái (`Tất cả trạng thái`, `Đang bán`, `Ngừng bán`, `Đã xóa mềm` — đã bỏ checkbox `Hiển thị sản phẩm đã xóa mềm`; chọn `Đã xóa mềm` gửi `deletedOnly=true` chỉ lấy `deletedAt IS NOT NULL`, các option còn lại loại trừ sản phẩm đã xóa mềm), `categoryId`, `storeId`, `pinnedOnly`, `sort`, nút `Xóa bộ lọc` & `Làm mới`.
- **Dialogs nghiệp vụ:**
  - `AdminProductDetailDialog`: gallery ảnh kết hợp `mediaImages` + legacy `images` qua `getProductGalleryImages`, thông tin Store/Seller/Category, thống kê rating/đã bán/`orderItemCount`, bảng biến thể (`SKU`, tên, giá VND, tồn kho, trạng thái, badge mặc định).
  - `AdminProductPinPriorityDialog`: chặn sửa trên sản phẩm đã xóa mềm hoặc không `ACTIVE` (vẫn cho Reset cấu hình cũ nếu chưa xóa mềm), validate `0–1000`, `priorityUntil` theo `Asia/Ho_Chi_Minh`, `clearPriorityUntil`, xác nhận Reset.
  - `AdminProductStatusDialog`: đổi trạng thái kèm lý do, chặn khi đã xóa mềm.
  - `AdminProductDeleteDialog`: cảnh báo rõ soft delete không khôi phục, giữ nguyên `ProductVariant`/`product_images`/lịch sử đơn hàng, tách `MediaLink` vào hàng đợi Media Cleanup/Outbox ở Backend.
- **Bảo mật dữ liệu:** không hiển thị `storageKey`, `uploadToken`, `claimToken`.

---

## 4. Kiểm thử & Kết quả thực tế

- `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 5 warnings có sẵn từ các file cũ.
- `npm.cmd --prefix frontend run build` (`vite build`): **`✓ built in 2.71s`**, exit code `0`.
- `AdminProductIntegrationTest` (`mvnw.cmd test -o "-Daether.syncContext.named.factory=noop" "-Dtest=AdminProductIntegrationTest"`): **4/4 pass** (`BUILD SUCCESS`).
- `git diff --check`: exit code `0`.
- **Chưa kiểm thử:** kiểm thử trình duyệt/E2E runtime trên `/admin/products` (thuộc `ADMIN-PRODUCT-03`), và phần mở rộng Frontend `/admin/reviews` (chưa nằm trong phạm vi yêu cầu `ADMIN-PRODUCT-02B` này).

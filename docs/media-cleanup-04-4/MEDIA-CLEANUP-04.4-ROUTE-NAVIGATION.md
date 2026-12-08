# MEDIA-CLEANUP-04.4 – ADMIN MEDIA ROUTE & NAVIGATION INTEGRATION

- **Trạng thái:** `AWAITING PO REVIEW`
- **Ngày thực hiện:** 2026-12-08
- **Tài liệu tham chiếu:**
  - [MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04a/MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md)
  - [MEDIA-CLEANUP-04.2-ADMIN-MEDIA-DASHBOARD-LIST-DETAIL.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-2/MEDIA-CLEANUP-04.2-ADMIN-MEDIA-DASHBOARD-LIST-DETAIL.md)
  - [MEDIA-CLEANUP-04.3-ADMIN-MEDIA-OUTBOX-RETRY.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-3/MEDIA-CLEANUP-04.3-ADMIN-MEDIA-OUTBOX-RETRY.md)

---

## 1. Mục tiêu task

Đăng ký route và mục điều hướng chính thức để Admin truy cập giao diện quản lý Media Storage (`AdminMediaStoragePage`), hoàn tất chuỗi triển khai `MEDIA-CLEANUP-04.1` → `04.4`.

---

## 2. Route chính thức

- **Đường dẫn:** `/admin/media-storage`
- **Component:** `AdminMediaStoragePage` từ [AdminMediaStoragePage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/pages/AdminMediaStoragePage.jsx)
- Không tạo route `/admin/media` song song hoặc alias khác.
- Đã kiểm tra `AdminMediaStoragePage` có sẵn `<AppShell>` bên trong, không bọc `AppShell` lần thứ hai tại router.

---

## 3. Bảo vệ bằng ADMIN role

Trong [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx), route `/admin/media-storage` được đặt bên trong nhóm:

```jsx
<Route element={<ProtectedRoute allowedRoles={['ADMIN']} />}>
  ...
  <Route path="/admin/media-storage" element={<AdminMediaStoragePage />} />
  ...
</Route>
```

Đối chiếu với [ProtectedRoute.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/ProtectedRoute.jsx):
- **Guest (chưa đăng nhập):** chuyển hướng sang `/login`.
- **CUSTOMER / SELLER (không có role `ADMIN`):** chuyển hướng sang `/account`.
- **ADMIN:** được phép truy cập `/admin/media-storage`.

---

## 4. Mục Navigation đã thêm

Trong [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js):
- Import `HardDrive` từ `lucide-react`.
- Thêm `{ to: '/admin/media-storage', label: 'Quản lý Media', icon: HardDrive }` vào nhóm `admin` bên trong khối `if (isAdmin)` của `buildNavigationGroups()`.
- Không thêm mục này vào nhóm điều hướng của Customer hoặc Seller.
- Vì Desktop More và Mobile Navigation Drawer cùng sử dụng `buildNavigationGroups()`, mục mới tự động xuất hiện nhất quán cho Admin trên cả desktop và mobile.

---

## 5. Các file đã sửa

1. [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx): import `AdminMediaStoragePage` và đăng ký route `/admin/media-storage` trong `<ProtectedRoute allowedRoles={['ADMIN']} />`.
2. [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js): import `HardDrive` và thêm mục `Quản lý Media` vào nhóm `admin`.

---

## 6. Kết quả kiểm tra kỹ thuật

Chạy trong thư mục `frontend/` (và root repo cho `git diff --check`):

1. `npm.cmd run lint` (`oxlint`):
   - **Exit code:** `0`
   - **Kết quả:** `Found 5 warnings and 0 errors. Finished in 370ms on 270 files with 104 rules using 12 threads.` (5 warnings pre-existing ở các file cũ ngoài phạm vi task).
2. `npm.cmd run build` (`vite build`):
   - **Exit code:** `0`
   - **Kết quả:** `✓ 3412 modules transformed.`, `✓ built in 2.12s` (tăng từ 3403 lên 3412 modules do `AdminMediaStoragePage` và các component Media đã được liên kết vào bundle qua `AppRouter.jsx`).
3. `git diff --check`:
   - **Exit code:** `0` (không có lỗi whitespace).

---

## 7. Những nội dung chưa kiểm thử

- Chưa chạy kiểm thử trình duyệt / E2E runtime (theo đúng giới hạn phạm vi `04.4`): chưa xác minh thực tế trên browser luồng đăng nhập `ADMIN`/`CUSTOMER`/`SELLER`/Guest, hiển thị menu Desktop More / Mobile Drawer và tương tác API thật trên `/admin/media-storage`.

**Status: `AWAITING PO REVIEW`**

# MEDIA-CLEANUP-04.3 – ADMIN MEDIA DELETE OUTBOX & RETRY

- **Trạng thái:** `AWAITING PO REVIEW`
- **Ngày thực hiện:** 2026-12-08
- **Tài liệu tham chiếu:**
  - [MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04a/MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md)
  - [MEDIA-CLEANUP-04.1-DATA-LAYER.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-1/MEDIA-CLEANUP-04.1-DATA-LAYER.md)
  - [MEDIA-CLEANUP-04.2-ADMIN-MEDIA-DASHBOARD-LIST-DETAIL.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-2/MEDIA-CLEANUP-04.2-ADMIN-MEDIA-DASHBOARD-LIST-DETAIL.md)

---

## 1. Mục tiêu và phạm vi

Hoàn thiện giao diện quản trị Delete Outbox để Admin theo dõi các tác vụ xóa media bất đồng bộ trên Cloudflare R2, xem lỗi thất bại và thực hiện Retry thủ công cho các bản ghi `FAILED`, tích hợp trực tiếp vào `AdminMediaStoragePage`.

**Ngoài phạm vi task `04.3`:**
- Không đăng ký route `/admin/media` hay `/admin/media-storage` trong `AppRouter.jsx` và không thêm menu vào `navigationConfig.js`.
- Không sửa data layer `04.1` (`adminMediaApi.js`, `useAdminMedia.js`, `adminMediaFormatters.js`).
- Không sửa backend Java, database/migration, hay `package.json`.
- Không chạy kiểm thử trình duyệt/E2E ở task này.

---

## 2. Các component đã tạo / sửa

1. **Tạo mới:** [AdminMediaOutboxSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaOutboxSection.jsx)
   - Hiển thị header, mô tả Delete Outbox, bộ lọc (`status`, `mediaId`, `outboxId` với debounce 300ms và validation số nguyên dương).
   - Bảng responsive trên desktop (`md:block`) và card list trên mobile (`md:hidden`), phân trang Spring `Page` (`size = 20`).
   - Hỗ trợ `ExpandableErrorText` để giới hạn chiều cao `lastError` dài và cho phép mở rộng/thu gọn mà không phá vỡ layout.
   - Tích hợp dialog xác nhận Retry tái sử dụng `AdminUserModalFrame`.
2. **Chỉnh sửa:** [AdminMediaStoragePage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/pages/AdminMediaStoragePage.jsx)
   - Bổ sung thanh Tabs (`role="tablist"`, `role="tab"`, `role="tabpanel"`) chuyển đổi giữa:
     - `Tổng quan & Danh sách Media` (giữ nguyên Dashboard + List từ `04.2`).
     - `Hàng đợi xóa (Delete Outbox)` (`AdminMediaOutboxSection`).
   - Giữ `AdminMediaDetailDialog` ở cấp page để mở xem chi tiết Media từ cả hai tab.

---

## 3. API và hook được sử dụng

- `useAdminMediaOutboxQuery(params, options)` (gọi `GET /api/v1/admin/media/outbox` qua `adminMediaApi.getOutboxList`, hỗ trợ `page`, `size`, `status`, `mediaId`, `outboxId`, `placeholderData: keepPreviousData`).
  - Truyền `{ enabled: areIdFiltersValid }` để không gửi request khi `mediaId` hoặc `outboxId` nhập sai định dạng.
- `useRetryAdminMediaOutboxMutation()` (gọi `POST /api/v1/admin/media/outbox/{outboxId}/retry` qua `adminMediaApi.retryOutbox`, `retry: false`, tự động invalidate `adminMediaKeys.all` khi thành công).

---

## 4. Quy tắc hiển thị trạng thái

Sử dụng `OutboxStatusBadge` và `MEDIA_DELETE_OUTBOX_STATUS_META` cho đúng 4 enum backend:
- `PENDING` (*Chờ xử lý*)
- `PROCESSING` (*Đang xử lý*) — có thể kèm `lockedBy` ở dòng phụ khi đang giữ lease.
- `DONE` (*Hoàn tất*)
- `FAILED` (*Thất bại*)

Các trường hiển thị lấy đúng từ `AdminMediaOutboxItemResponse`: `id`, `mediaId`, `originalFilename`, `purpose`, `visibility`, `status`, `retryCount`, `nextRetryAt`, `lockedBy` (chỉ khi `PROCESSING`), `lastError`, `createdAt`, `updatedAt`.

---

## 5. Quy tắc Retry

- Nút **Retry** chỉ hiển thị khi `item.status === 'FAILED'`; các trạng thái `PENDING`, `PROCESSING`, `DONE` không có nút Retry.
- Khi bấm Retry, mở dialog xác nhận (`AdminUserModalFrame`) hiển thị `outboxId`, `mediaId`, `originalFilename`, `lastError` và cảnh báo Safety Gate.
- Trong lúc `retryMutation.isPending`:
  - Khóa dialog (`isBusy={retryMutation.isPending}`), disable nút Hủy/Xác nhận và nút Retry trên các dòng để ngăn gửi nhiều yêu cầu Retry đồng thời.
  - Hiển thị spinner trên nút tương ứng.
- Khi thành công: đóng dialog, hiển thị `Alert` thành công kèm `newStatus` và `resolutionNote` từ `AdminMediaOutboxRetryResponse`; TanStack Query tự động invalidate `adminMediaKeys.all` để cập nhật danh sách và stats.
- Khi thất bại (ví dụ `409 Conflict` hoặc `404`): giữ dialog mở và hiển thị lỗi trong `Alert variant="destructive"`; không tự động retry.

---

## 6. Các biện pháp bảo mật

- Tuyệt đối không hiển thị `claimToken`, token nội bộ, credentials, hoặc signed URL của R2.
- Không ẩn/hiển thị `storageKey` ra bảng Outbox chính; không preview Media `PRIVATE` và không gọi trực tiếp R2.
- Không có chức năng xóa Media trực tiếp từ frontend; mọi quyết định Retry và Safety Gate do backend xử lý.

---

## 7. Kết quả kiểm thử

Chạy trong thư mục `frontend/` (và root repo cho `git diff --check`):

1. `npm.cmd run lint` (`oxlint`):
   - **Exit code:** `0`
   - **Kết quả:** `Found 5 warnings and 0 errors. Finished in 325ms on 270 files with 104 rules using 12 threads.` (0 errors, 0 warnings trên các file `adminMedia*`; 5 warnings pre-existing ở các file cũ ngoài phạm vi).
2. `npm.cmd run build` (`vite build`):
   - **Exit code:** `0`
   - **Kết quả:** `✓ 3403 modules transformed.`, `✓ built in 2.02s`.
3. `git diff --check`:
   - **Exit code:** `0` (không có lỗi whitespace).

---

## 8. Những giới hạn chưa kiểm thử

- Chưa chạy kiểm thử trình duyệt / E2E runtime do route `/admin/media` chưa được đăng ký trong `AppRouter.jsx` và `navigationConfig.js` ở task `04.3`.
- Các kịch bản runtime với backend thật (Retry `FAILED` thành công, `409 Conflict` khi worker đang giữ lease, phân trang và bộ lọc Outbox) sẽ được kiểm chứng khi tích hợp route ở `MEDIA-CLEANUP-04.4`.

**Status: `AWAITING PO REVIEW`**

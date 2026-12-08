# MEDIA-CLEANUP-04A – ADMIN MEDIA STORAGE FRONTEND AUDIT & UI DESIGN

> **Task:** `MEDIA-CLEANUP-04A` (Audit & Design Only)
> **Trạng thái:** `READY FOR IMPLEMENTATION` – `AWAITING PO REVIEW`
> **Phạm vi:** Kiểm toán kiến trúc frontend hiện tại trên branch `main` và thiết kế phương án triển khai trang `/admin/media-storage` sử dụng 5 Admin Media API đã hoàn thành ở `MEDIA-CLEANUP-03`. Không sửa source code, không thêm dependency.

---

## 1. Executive Summary

Kiến trúc frontend hiện tại (`React 19`, `Vite 8`, `Tailwind CSS 4`, `TanStack Query v5`, `React Router v7`, `Axios apiClient`, `Lucide React`, `Framer Motion`) đã có sẵn khung layout `AppShell`, phân quyền `ProtectedRoute`, `navigationConfig.js`, và bộ pattern chuẩn từ `AdminUsersPage` (`AdminUserModalFrame`, `AdminUserConfirmActionDialog`). Không cần tạo `AdminLayout` mới hay cài thêm dependency nào; có thể tích hợp ngay trang `/admin/media-storage` trong `features/admin/` (hoặc `features/media/pages/` đặt route dưới `/admin/media-storage`) bám sát 5 endpoints v1 của `AdminMediaController`.

---

## 2. Frontend Architecture hiện tại

Xác minh từ `frontend/package.json` và cấu trúc `frontend/src/`:
- **Core Stack:** `react ^19.3.1`, `vite ^8.4.0`, `react-router-dom ^7.18.7`, `@tanstack/react-query ^5.108.4`, `axios ^1.21.1`, `tailwindcss ^4.3.5` (`@tailwindcss/vite`), `lucide-react ^1.82.0`, `framer-motion ^14.14.0`, `zod ^4.6.7`, `react-hook-form ^7.92.0`, `oxlint ^1.94.0`.
- **UI Primitives đã cài trong `frontend/src/components/ui/`:** `alert.jsx`, `badge.jsx`, `button.jsx`, `card.jsx`, `dropdown-menu.jsx`, `input.jsx`, `label.jsx`, `skeleton.jsx` (chưa có `dialog.jsx` hay `table.jsx` riêng; modal Admin dùng pattern `AdminUserModalFrame` dựa trên `framer-motion` + `Escape` + focus restore, bảng dùng Tailwind `overflow-x-auto` table).
- **Features liên quan:** `features/admin/` (`AdminUsersPage`, `adminUserApi`, `useAdminUsers`, `AdminUserModalFrame`, `AdminUserConfirmActionDialog`), `features/media/` (`mediaApi`, `MediaUploader`, `ReturnEvidenceGallery` — phục vụ upload/access user).

---

## 3. Routing & Navigation

- **`frontend/src/routes/ProtectedRoute.jsx`:** Kiểm tra `isLoading`, `isAuthenticated` (chuyển `/login`), và `allowedRoles` (chuyển `/account` nếu không có role).
- **`frontend/src/routes/AppRouter.jsx`:** Khai báo nhóm route Admin bên trong `<Route element={<ProtectedRoute allowedRoles={['ADMIN']} />}>` (dòng 122-138). Chưa có route `/admin/media-storage` (không bị trùng).
  - *Đề xuất:* Thêm `<Route path="/admin/media-storage" element={<AdminMediaStoragePage />} />` vào nhóm `allowedRoles={['ADMIN']}`.
- **`frontend/src/components/layout/navigationConfig.js`:** Nhóm `id: 'admin', label: 'Quản trị'` (dòng 95-112) hiển thị khi `isAdmin === true`, dùng chung cho cả desktop sidebar và mobile drawer trong `AppShell.jsx`.
  - *Đề xuất:* Thêm `{ to: '/admin/media-storage', label: 'Quản lý Media', icon: HardDrive }` (từ `lucide-react`) vào nhóm `Quản trị`.

---

## 4. API Client & Query Conventions

- **`frontend/src/services/apiClient.js`:**
  - `baseURL`: `import.meta.env.VITE_API_BASE_URL || '/api/v1'`.
  - Request interceptor tự gắn `Authorization: Bearer <token>`.
  - Response interceptor chuẩn hóa lỗi qua `normalizeApiError(error)` → `{ status, errorCode, message, fieldErrors }`, và chỉ clear token khi `401` kèm `errorCode === 'UNAUTHORIZED'` hoặc `/users/me`.
- **Convention từ `adminUserApi.js` & `useAdminUsers.js`:**
  - API module gọi `apiClient.get/post(...)` và trả `data` (`ApiResponse`).
  - Hooks dùng `queryKey` dạng phân cấp (`adminMediaKeys = { all: ['admin', 'media'], stats: ..., mediaLists: ..., mediaDetail: ..., outboxLists: ... }`), unwrap `res.data`, dùng `placeholderData: keepPreviousData` cho phân trang, và `queryClient.invalidateQueries({ queryKey: adminMediaKeys.all })` trong `useMutation` `onSuccess`.

---

## 5. UI/UX Conventions

Tham chiếu `AdminUsersPage.jsx`, `AdminUserModalFrame.jsx`, `AdminUserConfirmActionDialog.jsx`:
- Bố cục trang bọc trong `<AppShell>`, có Page Header (icon + tiêu đề + mô tả ngắn + nút `Làm mới`), `Alert` feedback thành công/lỗi ở đầu trang.
- Statistic cards dùng `Card` / `CardContent` + `Skeleton` khi loading.
- Filter bar dùng `Input` (debounce 300ms cho keyword) + `<select>` chuẩn Tailwind cho enum filters + nút đặt lại bộ lọc.
- Bảng dữ liệu dùng responsive `overflow-x-auto` table trên desktop và thanh phân trang `Trang X / Y` (`ChevronLeft` / `ChevronRight`).
- Badge trạng thái dùng `Badge` hoặc pill Tailwind với static class mapping (không ghép class động).
- Modal chi tiết & xác nhận dùng pattern `AdminUserModalFrame` (`role="dialog"`, `aria-modal="true"`, đóng bằng `Escape`/backdrop khi không `isBusy`).

---

## 6. Backend API Contract (`VERIFIED FROM SOURCE`)

5 endpoints trong `AdminMediaController` (`/api/v1/admin/media`, `@PreAuthorize("hasRole('ADMIN')")`):

1. **`GET /api/v1/admin/media/stats`** → `AdminMediaStatsResponse`:
   - `totalFiles`, `totalTrackedBytes` *(metadata DB, không phải dung lượng đo trực tiếp trên R2)*, `activeTrackedBytes` *(loại trừ `DELETED`)*, `snapshotProtectedCount`, `countsByStatus`, `bytesByStatus`, `countsByMediaType`, `bytesByMediaType`, `countsByPurpose`, `outboxCountsByStatus`.
2. **`GET /api/v1/admin/media`** → `Page<AdminMediaItemResponse>`:
   - Query params: `status` (`MediaStatus`), `purpose` (`MediaPurpose`), `mediaType` (`MediaType`), `visibility` (`MediaVisibility`), `snapshotProtected` (`boolean`), `ownerUserId` (`Long > 0`), `keyword` (`<= 150` ký tự), `page` (`>= 0`, default `0`), `size` (`1..100`, default `20`), `sort` (whitelist: `id`, `createdAt`, `updatedAt`, `sizeBytes`, `status`, `purpose`, `mediaType`, `visibility`; default `createdAt DESC, id DESC`).
3. **`GET /api/v1/admin/media/{mediaId}`** → `AdminMediaDetailResponse`:
   - Metadata file (`id`, `purpose`, `mediaType`, `visibility`, `storageKey`, `originalFilename`, `mimeType`, `sizeBytes`, `checksumSha256`, `status`, `snapshotProtected`, `createdAt`, `updatedAt`, `expiresAt`, `deletedAt`), `owner` (`userId`, `email`, `fullName` — nullable), `links` (`id`, `entityType`, `entityId`, `displayOrder`, `createdAt`), `outbox` (`id`, `status`, `retryCount`, `nextRetryAt`, `lockedUntil`, `lockedBy`, `lastError`, `createdAt`, `updatedAt` — nullable).
   - Không có `uploadToken`, `claimToken`, hay `signedUrl`.
4. **`GET /api/v1/admin/media/outbox`** → `Page<AdminMediaOutboxItemResponse>`:
   - Query params: `status` (`MediaDeleteOutboxStatus`), `mediaId` (`Long > 0`), `outboxId` (`Long > 0`), `page`, `size`, `sort` (whitelist: `id`, `createdAt`, `updatedAt`, `nextRetryAt`, `retryCount`, `status`).
5. **`POST /api/v1/admin/media/outbox/{outboxId}/retry`** → `AdminMediaOutboxRetryResponse`:
   - Không nhận body/adminUserId từ client. Chỉ retry bản ghi `FAILED`.
   - Response `200`: `outboxId`, `mediaId`, `previousStatus`, `newStatus` (`PENDING` hoặc `DONE` nếu `REATTACHED_ACTIVE`/`RETAIN_SNAPSHOT`), `retryCount`, `resolutionNote`.
   - Lỗi: `400` (`INVALID_REQUEST_PARAMETER` / `INVALID_SORT_FIELD`), `401`, `403`, `404` (`MEDIA_NOT_FOUND` / `OUTBOX_NOT_FOUND`), `409` (`OUTBOX_INVALID_STATUS`, `MEDIA_STILL_REFERENCED`).

---

## 7. Đề xuất UI/UX Admin Media Storage (`/admin/media-storage`)

1. **Overview (Statistic Cards):**
   - Tổng số file (`totalFiles`), Tổng dung lượng tracked DB (`totalTrackedBytes`, kèm chú thích rõ là metadata DB), Dung lượng active (`activeTrackedBytes`), Số file bảo vệ snapshot (`snapshotProtectedCount`).
   - Breakdown gọn theo `IMAGE`/`VIDEO` (`countsByMediaType`, `bytesByMediaType`), `MediaStatus`, và `Outbox` (`PENDING`, `PROCESSING`, `FAILED`, `DONE`).
2. **Tabs chuyển đổi:**
   - **Tab `Danh sách Media`:** Filter bar (`status`, `purpose`, `mediaType`, `visibility`, `snapshotProtected`, `keyword`, `ownerUserId` tùy chọn), bảng phân trang, nút `Xem chi tiết` mở `AdminMediaDetailDialog`. Badge phân biệt rõ `RETAINED` (đã giữ lại/bảo vệ snapshot) với `DELETED` (đã xóa).
   - **Tab `Delete Outbox`:** Filter `status` (`ALL`, `FAILED`, `PENDING`, `PROCESSING`, `DONE`), tìm theo `mediaId` / `outboxId`, hiển thị `retryCount`, `nextRetryAt`, `lockedUntil`, `lockedBy`, `lastError`. Nút `Retry` **chỉ hiển thị** khi `status === 'FAILED'`, mở hộp thoại xác nhận trước khi gọi mutation.
3. **Media Detail Dialog:**
   - Hiển thị metadata, `owner`, danh sách `links`, `snapshotProtected`, thông tin `outbox` (nếu có). Không hiển thị ảnh/video `PRIVATE`, không gọi signed URL.
4. **Trạng thái tương tác:**
   - `Loading`: `Skeleton` cho stats cards và table rows.
   - `Error`: `Alert` lỗi thân thiện theo `error.message` / `errorCode`.
   - `Empty`: Empty state rõ ràng kèm nút xóa bộ lọc.
   - `Retry`: Disable nút khi `isPending`, hiện spinner; thành công thì invalidate `adminMediaKeys.all` và hiện `Alert` kết quả (`REQUEUED` → `PENDING` hoặc `DONE` nếu đã re-attach/snapshot); nếu gặp `409` (`OUTBOX_INVALID_STATUS` / `MEDIA_STILL_REFERENCED`), hiển thị thông báo cụ thể và `invalidateQueries` để đồng bộ lại danh sách outbox/stats.

---

## 8. Đề xuất cấu trúc source files

Đặt trong `frontend/src/features/admin/` (nhất quán với `AdminUsersPage` đang nằm ở `features/admin/`, tách riêng khỏi `features/media/` vốn dành cho upload/access user):
- `frontend/src/features/admin/api/adminMediaApi.js`
- `frontend/src/features/admin/hooks/useAdminMedia.js`
- `frontend/src/features/admin/utils/adminMediaFormatters.js` (format bytes, date, enum labels, static badge class maps)
- `frontend/src/features/admin/components/AdminMediaStatsCards.jsx`
- `frontend/src/features/admin/components/AdminMediaListTab.jsx`
- `frontend/src/features/admin/components/AdminMediaOutboxTab.jsx`
- `frontend/src/features/admin/components/AdminMediaDetailDialog.jsx`
- `frontend/src/features/admin/components/AdminMediaRetryConfirmDialog.jsx`
- `frontend/src/features/admin/pages/AdminMediaStoragePage.jsx`
- Cập nhật `frontend/src/routes/AppRouter.jsx` và `frontend/src/components/layout/navigationConfig.js`.

---

## 9. Error Handling và Security Considerations

- Tuyệt đối không tạo chức năng ngoài 5 endpoint v1 (không retry hàng loạt, không cleanup thủ công, không reconcile/dry-run, không nhập `storageKey`, không gọi R2 trực tiếp).
- Không hiển thị/render `uploadToken`, `claimToken`, credentials hay signed URL; không preview trực tiếp file `PRIVATE`.
- Khi `409` xảy ra ở Retry, không auto-retry; hiển thị thông báo rõ ràng và refresh dữ liệu.

---

## 10. Implementation Plan chia task nhỏ

1. **`MEDIA-CLEANUP-04.1`:** Tạo `adminMediaApi.js`, `useAdminMedia.js`, `adminMediaFormatters.js` và các badge/helper.
2. **`MEDIA-CLEANUP-04.2`:** Xây dựng `AdminMediaStatsCards`, `AdminMediaListTab`, `AdminMediaDetailDialog`.
3. **`MEDIA-CLEANUP-04.3`:** Xây dựng `AdminMediaOutboxTab`, `AdminMediaRetryConfirmDialog`, `AdminMediaStoragePage`, tích hợp `AppRouter.jsx` và `navigationConfig.js`.
4. **`MEDIA-CLEANUP-04.4`:** Kiểm tra `npm run lint` (`oxlint`), `npm run build` (`vite build`), và kiểm thử trình duyệt/E2E với backend thật.

---

## 11. Test Checklist

- Route `/admin/media-storage` chặn user chưa đăng nhập (`/login`) và non-admin (`/account`).
- Menu `Quản lý Media` chỉ hiển thị cho `ADMIN`, hoạt động trên cả desktop sidebar và mobile drawer.
- Stats cards hiển thị đúng số liệu DB metadata và chú thích rõ `totalTrackedBytes`.
- Tab Media hỗ trợ filter, search, pagination, sort, xem detail (kể cả khi `outbox == null` hoặc `links` rỗng), phân biệt rõ `RETAINED` vs `DELETED`.
- Tab Outbox chỉ hiện nút `Retry` cho `FAILED`, disable khi đang gửi, xử lý đúng `200` (`PENDING` / `DONE`) và `409` (`OUTBOX_INVALID_STATUS` / `MEDIA_STILL_REFERENCED`) kèm refresh dữ liệu.

---

## 12. Risks / Open Questions

- Không có blocker kỹ thuật; mọi API backend đã sẵn sàng và được kiểm thử ở `MEDIA-CLEANUP-03`.
- Lưu ý `oxlint` và Tailwind CSS v4: sử dụng hoàn toàn static class mappings cho badge trạng thái để Tailwind nhận diện đầy đủ.

---

## 13. Final Verdict

- **Verdict:** `READY FOR IMPLEMENTATION`
- **Status:** `AWAITING PO REVIEW`

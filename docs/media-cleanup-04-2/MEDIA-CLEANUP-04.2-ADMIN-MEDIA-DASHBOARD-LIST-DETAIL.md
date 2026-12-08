# MEDIA-CLEANUP-04.2 – ADMIN MEDIA DASHBOARD, MEDIA LIST & DETAIL DIALOG

- **Trạng thái:** `AWAITING PO REVIEW`
- **Ngày thực hiện:** 2026-12-08
- **Tài liệu tham chiếu:**
  - [MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04a/MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md)
  - [MEDIA-CLEANUP-04.1-DATA-LAYER.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-1/MEDIA-CLEANUP-04.1-DATA-LAYER.md)

---

## 1. Các file đã tạo / sửa

**Tạo mới:**
1. [AdminMediaBadges.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaBadges.jsx)
2. [AdminMediaStatsDashboard.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaStatsDashboard.jsx)
3. [AdminMediaListSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaListSection.jsx)
4. [AdminMediaDetailDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaDetailDialog.jsx)
5. [AdminMediaStoragePage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/pages/AdminMediaStoragePage.jsx)

**Không sửa:**
- Không sửa `adminMediaApi.js`, `useAdminMedia.js`, `adminMediaFormatters.js`.
- Không sửa `AppRouter.jsx`, `navigationConfig.js` (dành cho task `04.3`).
- Không sửa backend Java, database/migration, hay `package.json`.

---

## 2. Cấu trúc component

```text
AdminMediaStoragePage (AppShell)
├── AdminMediaStatsDashboard
│   ├── Alert (TRACKED_BYTES_DISCLAIMER)
│   ├── 4 KPI Cards (totalFiles, totalTrackedBytes, activeTrackedBytes, snapshotProtectedCount)
│   └── 3 Breakdown Cards (Status + Bytes, MediaType + OutboxStatus, Purpose)
├── AdminMediaListSection
│   ├── Filter Bar (keyword, status, purpose, mediaType, visibility, snapshotProtected, ownerUserId)
│   ├── Desktop Table (md:block) / Mobile Card List (md:hidden)
│   └── Spring Page Pagination Footer
└── AdminMediaDetailDialog (AdminUserModalFrame)
    ├── Thông tin chung (metadata + status description + checksum)
    ├── Chủ sở hữu (owner summary hoặc fallback)
    ├── Liên kết thực thể (links table hoặc empty state)
    ├── Hàng đợi xóa Outbox (outbox summary hoặc empty state)
    └── Thông tin kỹ thuật nội bộ (storageKey, lockedBy, lastError)
```

---

## 3. Cách tích hợp hooks và formatters

- **Hooks từ [useAdminMedia.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/hooks/useAdminMedia.js):**
  - `AdminMediaStatsDashboard` gọi `useAdminMediaStatsQuery()`.
  - `AdminMediaListSection` gọi `useAdminMediaListQuery(params)` (tận dụng `placeholderData: keepPreviousData`).
  - `AdminMediaDetailDialog` gọi `useAdminMediaDetailQuery(mediaId, open)`.
- **Formatters & metadata từ [adminMediaFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/utils/adminMediaFormatters.js):**
  - `formatMediaBytes`, `formatMediaDateTime`, `TRACKED_BYTES_DISCLAIMER`.
  - `MEDIA_STATUS_META`, `MEDIA_TYPE_META`, `MEDIA_VISIBILITY_META`, `MEDIA_PURPOSE_META`, `MEDIA_DELETE_OUTBOX_STATUS_META`.
  - `getMediaStatusMeta`, `getMediaTypeMeta`, `getMediaVisibilityMeta`, `getMediaPurposeLabel`, `getOutboxStatusMeta`.
- **UI primitives tái sử dụng:** `AppShell`, `Card`, `Button`, `Input`, `Alert`, `Skeleton`, và `AdminUserModalFrame` (kế thừa sẵn xử lý `Escape`, `aria-modal`, khôi phục focus khi đóng).

---

## 4. Dashboard và filter behavior

- **Dashboard (`AdminMediaStatsDashboard`):**
  - Hiển thị disclaimer `TRACKED_BYTES_DISCLAIMER` ở đầu khu vực thống kê để làm rõ `totalTrackedBytes` và `activeTrackedBytes` là metadata DB, không phải dung lượng vật lý trên Cloudflare R2.
  - Có loading skeleton, error state kèm nút *Thử lại*, và xử lý an toàn khi map/count bằng `0` hoặc `undefined`.
- **Filters (`AdminMediaListSection`):**
  - Hỗ trợ đủ 7 tham số lọc: `keyword`, `status`, `purpose`, `mediaType`, `visibility`, `snapshotProtected` (`''` / `true` / `false`), `ownerUserId`.
  - `keyword` và `ownerUserId` được debounce 300ms để tránh gửi request liên tục theo từng ký tự.
  - `ownerUserId` được kiểm tra số nguyên dương (`parsePositiveOwnerId`); nếu nhập sai định dạng sẽ hiển thị thông báo lỗi inline và không gửi giá trị rác.
  - Khi thay đổi bất kỳ bộ lọc nào hoặc bấm *Xóa bộ lọc*, `page` tự động reset về `0`.

---

## 5. Pagination behavior

- Mặc định `page = 0`, `size = 20`.
- Đọc trực tiếp cấu trúc Spring `Page` (`content`, `totalElements`, `totalPages`, `number`, `size`).
- Giữ dữ liệu trang trước khi đang chuyển trang nhờ `placeholderData: keepPreviousData` trong `useAdminMediaListQuery`, kèm chỉ báo `(đang cập nhật...)` và disable nút *Trước* / *Sau* ở biên hoặc khi đang fetch.

---

## 6. Detail dialog behavior

- Mở bằng `AdminUserModalFrame` (`maxWidthClass="max-w-3xl"`), hỗ trợ đóng bằng nút Đóng, click backdrop, hoặc phím `Escape`.
- Khi `mediaId` thay đổi, chỉ render `detail` nếu `detailQuery.data?.id === Number(mediaId)` nhằm tránh hiển thị dữ liệu cũ của media trước đó khi đang tải media mới.
- Phân biệt rõ `RETAINED`, `PENDING_DELETE` và `DELETED` thông qua `getMediaStatusMeta(detail.status).description`.
- Xử lý đầy đủ các trường hợp `owner === null`, `links` rỗng/null, `outbox === null`, `expiresAt === null`, `deletedAt === null`.

---

## 7. Các biện pháp an toàn

- Không hiển thị `uploadToken`, `claimToken`, credentials hoặc signed URL.
- Không tự dựng URL preview từ `storageKey`; không preview Media `PRIVATE` (có nhãn cảnh báo *Không xem trước tệp riêng tư*).
- Không gọi trực tiếp Cloudflare R2 và không thêm nút xóa Media trực tiếp.
- Các trường nội bộ (`storageKey`, `outbox.lockedBy`, `outbox.lastError`) được tách xuống section riêng *Thông tin kỹ thuật nội bộ (chỉ đọc)* ở cuối dialog với style nhạt hơn.

---

## 8. Kết quả lint / build / diff-check

Chạy trong thư mục `frontend/` (và root repo cho `git diff --check`):

1. `npm.cmd run lint` (`oxlint`):
   - **Exit code:** `0`
   - **Kết quả:** `Found 5 warnings and 0 errors. Finished in 379ms on 269 files with 104 rules using 12 threads.` (5 warnings đều thuộc các file cũ ngoài phạm vi task; 5 file mới có **0 errors, 0 warnings**).
2. `npm.cmd run build` (`vite build`):
   - **Exit code:** `0`
   - **Kết quả:** `✓ 3403 modules transformed.`, `✓ built in 2.03s`.
3. `git diff --check`:
   - **Exit code:** `0` (không có lỗi whitespace).

---

## 9. Các kiểm thử thực tế đã chạy

- Đã chạy kiểm tra tĩnh (`oxlint`), đóng gói production (`vite build`) và kiểm tra diff (`git diff --check`).
- **Chưa chạy kiểm thử trình duyệt / E2E runtime** do `AdminMediaStoragePage` chưa được gắn vào `AppRouter.jsx` và `navigationConfig.js` trong task `04.2` (thuộc phạm vi `MEDIA-CLEANUP-04.3`).

---

## 10. Những giới hạn còn lại

- `AdminMediaStoragePage` chưa có route truy cập trên trình duyệt cho tới khi hoàn thành `MEDIA-CLEANUP-04.3`.
- Tab Delete Outbox và thao tác Retry `FAILED` chưa được triển khai trong task này (thuộc phạm vi `MEDIA-CLEANUP-04.3`).

---

## 11. Follow-up – Owner User ID Filter Validation

**Nguyên nhân (commit `52344a21`):**
- Trước đây `parsePositiveOwnerId(debouncedOwnerIdInput)` trả `{ valid: false, value: undefined }` khi Owner ID không hợp lệ, nhưng `useAdminMediaListQuery()` vẫn được gọi với `ownerUserId: undefined`, dẫn đến việc backend bỏ qua bộ lọc và trả về toàn bộ danh sách Media dù người dùng đang nhập một Owner ID sai.

**Cách khắc phục trong [AdminMediaListSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaListSection.jsx):**
1. Tách kiểm tra `liveOwnerIdCheck = parsePositiveOwnerId(ownerUserIdInput)` và `debouncedOwnerIdCheck = parsePositiveOwnerId(debouncedOwnerIdInput)`, tính `isOwnerIdValid = liveOwnerIdCheck.valid && debouncedOwnerIdCheck.valid`.
2. Truyền `{ enabled: isOwnerIdValid }` vào `useAdminMediaListQuery(params, { enabled: isOwnerIdValid })` để **không gửi request** khi Owner ID có nội dung nhưng không phải số nguyên dương (cả trước và sau 300ms debounce).
3. Khi `!liveOwnerIdCheck.valid`, hiển thị lỗi inline trên input (`aria-invalid`), vô hiệu hóa nút *Làm mới*, và thay thế phần danh sách bằng `Alert variant="destructive"` kèm nút *Xóa Owner ID* để không trình bày dữ liệu cũ/chưa lọc như kết quả lọc thành công.
4. Khi `liveOwnerIdCheck.valid && ownerUserIdInput.trim() !== debouncedOwnerIdInput` (đang trong cửa sổ debounce 300ms cho giá trị hợp lệ mới), hiển thị `TableSkeletonRows` cùng thông báo *"Đang áp dụng bộ lọc Owner User ID..."* thay vì giữ hiển thị kết quả của Owner ID cũ, tránh gây hiểu nhầm.
5. Khi Owner ID hợp lệ hết debounce 300ms và thay đổi so với giá trị trước đó, tự động reset `page` về `0` và gửi `ownerUserId` dạng số nguyên dương; khi xóa trống thì bỏ `ownerUserId` và hoạt động bình thường với các bộ lọc còn lại.

**Kết quả kiểm tra sau follow-up:**
- `npm.cmd run lint` (`oxlint`): **Exit code `0`** (0 errors, 5 pre-existing warnings ở các file cũ ngoài phạm vi).
- `npm.cmd run build` (`vite build`): **Exit code `0`** (`✓ 3403 modules transformed.`, `✓ built in 2.02s`).
- `git diff --check`: **Exit code `0`**.

**Status: `AWAITING PO RE-REVIEW`**

# MEDIA-CLEANUP-04.1 – ADMIN MEDIA DATA LAYER

- **Trạng thái:** `AWAITING PO REVIEW`
- **Ngày thực hiện:** 2026-12-08
- **Tài liệu tham chiếu:**
  - [MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04a/MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md)
  - [AdminMediaController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/controller/AdminMediaController.java)

---

## 1. Tóm tắt phạm vi đã làm

Triển khai hoàn chỉnh tầng dữ liệu (data layer) cho Admin Media Storage trên frontend theo đúng thiết kế đã duyệt tại `MEDIA-CLEANUP-04A`:

- API client cho 5 endpoint Admin Media sử dụng `apiClient` hiện có.
- TanStack Query v5 query keys, 4 query hooks, và 1 retry mutation hook.
- Pure formatters (bytes, date/time) và enum metadata/badge class maps tĩnh tương thích Tailwind CSS v4.
- **Không** triển khai UI components, **không** sửa backend/config, **không** thêm dependency, **không** commit/push.

---

## 2. Danh sách file đã tạo

1. [adminMediaApi.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/api/adminMediaApi.js)
2. [useAdminMedia.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/hooks/useAdminMedia.js)
3. [adminMediaFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/utils/adminMediaFormatters.js)

---

## 3. API client contract

`adminMediaApi` sử dụng `apiClient` (`baseURL = import.meta.env.VITE_API_BASE_URL || '/api/v1'`) từ [apiClient.js](file:///c:/Projects/SmartShop/frontend/src/services/apiClient.js), trả về envelope `ApiResponse` (`data`), giữ nguyên JWT interceptor và error normalization của hệ thống.

| Method | HTTP & Path | Query / Path Params | Response `data` DTO |
|---|---|---|---|
| `getStats()` | `GET /admin/media/stats` | — | `AdminMediaStatsResponse` |
| `getMediaList(params)` | `GET /admin/media` | `page` (default `0`), `size` (default `20`), `sort`, `status`, `purpose`, `mediaType`, `visibility`, `snapshotProtected`, `ownerUserId`, `keyword` | `Page<AdminMediaItemResponse>` |
| `getMediaDetail(mediaId)` | `GET /admin/media/{mediaId}` | `mediaId` (positive integer guard) | `AdminMediaDetailResponse` |
| `getOutboxList(params)` | `GET /admin/media/outbox` | `page` (default `0`), `size` (default `20`), `sort`, `status`, `mediaId`, `outboxId` | `Page<AdminMediaOutboxItemResponse>` |
| `retryOutbox(outboxId)` | `POST /admin/media/outbox/{outboxId}/retry` | `outboxId` (positive integer guard), không có body | `AdminMediaOutboxRetryResponse` |

**Quy tắc tham số:**
- `cleanParams()` loại bỏ các key có giá trị `undefined`, `null`, hoặc `''` để tránh gửi query param rỗng lên backend (với `snapshotProtected`, giá trị boolean `false` được giữ nguyên).
- `assertValidPositiveId()` kiểm tra `Number.isInteger(parsed) && parsed > 0` trước khi gọi `getMediaDetail` hoặc `retryOutbox`.

---

## 4. Query keys và chiến lược invalidation

`adminMediaKeys` trong [useAdminMedia.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/hooks/useAdminMedia.js):

```js
export const adminMediaKeys = {
  all: ['admin-media'],
  stats: () => [...adminMediaKeys.all, 'stats'],
  lists: () => [...adminMediaKeys.all, 'list'],
  list: (params = {}) => [...adminMediaKeys.lists(), params],
  details: () => [...adminMediaKeys.all, 'detail'],
  detail: (mediaId) => [...adminMediaKeys.details(), Number(mediaId)],
  outboxLists: () => [...adminMediaKeys.all, 'outbox'],
  outboxList: (params = {}) => [...adminMediaKeys.outboxLists(), params],
};
```

**Hooks:**
- `useAdminMediaStatsQuery(options)` — unwrap `res.data`.
- `useAdminMediaListQuery(params, options)` — unwrap `res.data`, dùng `placeholderData: keepPreviousData` để tránh giật UI khi phân trang/lọc.
- `useAdminMediaDetailQuery(mediaId, enabled = true, options)` — unwrap `res.data`, bật khi `isValidPositiveId(mediaId) && enabled`.
- `useAdminMediaOutboxQuery(params, options)` — unwrap `res.data`, dùng `placeholderData: keepPreviousData`.
- `useRetryAdminMediaOutboxMutation(options)` — thực thi `adminMediaApi.retryOutbox(outboxId)`, `retry: false`, khi `onSuccess` gọi `queryClient.invalidateQueries({ queryKey: adminMediaKeys.all })` để đồng bộ lại toàn bộ stats, media list, media detail và outbox list.

---

## 5. Formatters và enum mapping

Tất cả helper và metadata map nằm tại [adminMediaFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/utils/adminMediaFormatters.js):

- **Formatters:**
  - `formatMediaBytes(bytes)`: định dạng theo hệ 1024 (`B`, `KB`, `MB`, `GB`, `TB`), trả về `'0 B'` cho `0` và `'—'` cho giá trị `null`/`undefined`/không hợp lệ.
  - `formatMediaDateTime(value)`: định dạng `vi-VN` (`dd/mm/yyyy, HH:mm:ss`, `hour12: false`), trả về `'—'` khi rỗng hoặc không hợp lệ.
- **Tracked Bytes Disclaimer (`TRACKED_BYTES_DISCLAIMER`):**
  - Ghi rõ `totalTrackedBytes` và `activeTrackedBytes` được tính từ metadata media đã theo dõi trong cơ sở dữ liệu, không phải dung lượng thực tế trực tiếp trên Cloudflare R2.
- **Static Tailwind v4 badge classes:** toàn bộ `badgeClass` là chuỗi class tĩnh hoàn chỉnh (không nối chuỗi động).
- **Enum mappings (khớp 100% backend Java enums):**
  - `MEDIA_STATUS_META`: `UPLOADING`, `PENDING_ATTACH`, `ATTACHED`, `RETAINED`, `PENDING_DELETE`, `DELETED`. Phân biệt rõ:
    - `RETAINED` (*Giữ lại (Snapshot)*): đã tách khỏi thực thể chính nhưng được bảo vệ bởi snapshot lịch sử, không bị xóa.
    - `PENDING_DELETE` (*Chờ xóa*): không còn tham chiếu hoạt động, đang chờ worker xóa trên R2 qua outbox.
    - `DELETED` (*Đã xóa*): đã xử lý xóa hoàn tất.
  - `MEDIA_TYPE_META`: `IMAGE`, `VIDEO`.
  - `MEDIA_VISIBILITY_META`: `PUBLIC`, `PRIVATE`.
  - `MEDIA_PURPOSE_META`: đủ 12 giá trị (`USER_AVATAR`, `STORE_LOGO`, `STORE_COVER`, `PRODUCT_IMAGE`, `PRODUCT_REVIEW`, `STORE_REVIEW`, `RETURN_EVIDENCE`, `VIDEO_SHOPPING`, `CHAT_MEDIA`, `SOCIAL_POST`, `SOCIAL_COMMENT`, `VIDEO_COMMENT`).
  - `MEDIA_DELETE_OUTBOX_STATUS_META`: `PENDING`, `PROCESSING`, `DONE`, `FAILED`.

---

## 6. Ràng buộc an toàn và error handling

- **Không gọi trực tiếp R2:** mọi request đều đi qua `apiClient` tới `/admin/media/*`.
- **Không lộ token/credentials:** chỉ tiêu thụ các trường trong 5 DTO đã duyệt; không tự gắn JWT hay lưu trữ/hiển thị `uploadToken`, `claimToken`, `signedUrl`.
- **Không nuốt lỗi mutation:** `useRetryAdminMediaOutboxMutation` để caller (`mutateAsync` / `error`) nhận đầy đủ normalized error từ `apiClient` (ví dụ `409 Conflict` khi outbox không còn ở trạng thái `FAILED` hoặc đã được worker claim, `404` khi không tồn tại), và đặt `retry: false` để tránh tự động retry request lỗi 4xx.
- **Bảo vệ ID đầu vào:** `useAdminMediaDetailQuery` chặn gọi API khi `mediaId` không phải số nguyên dương; `adminMediaApi.getMediaDetail` và `retryOutbox` cũng kiểm tra lại trước khi gửi request.

---

## 7. Kết quả build / lint thực tế

Chạy trong thư mục `frontend/`:

1. `npm.cmd run lint` (`oxlint`):
   - **Exit code:** `0`
   - **Kết quả:** `Found 5 warnings and 0 errors. Finished in 418ms on 264 files with 104 rules using 12 threads.` (5 warnings đều thuộc các file cũ không nằm trong phạm vi task: `button.jsx`, `ReviewReportDialog.jsx`, `SellerProductFormPage.jsx`, `AdminUserBadges.jsx`, `StoreStatusBadge.jsx`; 3 file mới có **0 errors, 0 warnings**).
2. `npm.cmd run build` (`vite build`):
   - **Exit code:** `0`
   - **Kết quả:** `✓ 3403 modules transformed.`, `✓ built in 3.09s`.

---

## 8. Rủi ro hoặc giả định còn lại

- Các hook và formatters mới chưa được mount vào UI component trong task `04.1` (theo đúng phạm vi data-layer-only); kiểm thử runtime E2E trên trình duyệt sẽ thực hiện khi ghép UI ở các task `04.2`–`04.4`.
- `AdminMediaItemResponse` và `AdminMediaOutboxItemResponse` phân trang theo contract Spring `Page` (`content`, `totalElements`, `totalPages`, `number`, `size`), giả định UI ở `04.2`–`04.3` đọc đúng cấu trúc này từ `query.data`.

---

## 9. Kết luận

Tầng dữ liệu Admin Media Storage (`adminMediaApi.js`, `useAdminMedia.js`, `adminMediaFormatters.js`) đã được triển khai đầy đủ theo `MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md`, vượt qua `oxlint` (0 errors) và `vite build` (exit 0).

---

## 10. Follow-up Correction – Query Guard & Mutation Retry Options

Sau review trên GitHub `main`, đã cập nhật [useAdminMedia.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/hooks/useAdminMedia.js) để khóa chặt thứ tự spread `options`:

1. **`useAdminMediaDetailQuery(mediaId, enabled = true, options = {})`:**
   - Đặt `...options` trước `queryKey`, `queryFn` và `enabled` để caller không thể ghi đè `queryKey`, `queryFn` hoặc vượt qua ID guard.
   - Tính `enabled` cuối cùng bằng `isValidPositiveId(mediaId) && Boolean(enabled) && options?.enabled !== false` (và bổ sung guard `typeof value === 'boolean'` trong `isValidPositiveId`).
2. **`useRetryAdminMediaOutboxMutation(options = {})`:**
   - Đặt `...restOptions` trước `mutationFn`, `retry: false` và `onSuccess` để `retry` luôn giữ `false` (kể cả khi caller truyền `retry: true`), `mutationFn` không bị ghi đè, và `queryClient.invalidateQueries({ queryKey: adminMediaKeys.all })` luôn chạy trước `onSuccess` của caller mà không nuốt lỗi.
   - Wrapper `onSuccess` nhận và chuyển tiếp đủ 4 tham số TanStack Query v5: `(data, variables, onMutateResult, context)`.
3. **Kiểm tra:**
   - Frontend chưa có test runner/hook test convention (`vitest`/`jest` không có trong `package.json`, không thêm dependency mới).
   - Đã chạy lại `npm.cmd run lint` (`oxlint`: 0 errors, 5 pre-existing warnings), `npm.cmd run build` (`vite build`: `✓ built in 2.00s`, exit 0) và `git diff --check` (exit 0).

**Status: `AWAITING PO REVIEW`**

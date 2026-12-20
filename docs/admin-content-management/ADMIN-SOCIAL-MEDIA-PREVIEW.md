# ADMIN-SOCIAL-MEDIA-PREVIEW – Hiển thị ảnh/video trong Post Card (`/admin/social`)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Branch:** `main`
- **Phạm vi:** Bổ sung `mediaPreviews` (batch fetch tối đa 4 media/bài) vào Backend API `GET /api/v1/admin/social/posts` và hiển thị lưới thumbnail ảnh/video trong `AdminSocialPostCard.jsx`. Không thêm dependency mới, không commit/push Git.

---

## 1. Files đã thay đổi

- **Backend:**
  - [AdminSocialPostSummaryResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/AdminSocialPostSummaryResponse.java): bổ sung `@Builder.Default List<SocialPostMediaItem> mediaPreviews = List.of()` và overload `from(post, mediaCount, pendingReportCount, mediaPreviews)` (giữ nguyên overload cũ).
  - [AdminSocialQueryService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/AdminSocialQueryService.java): thay `loadMediaCounts(...)` trong `getPostsForAdmin` bằng **một** batch query `mediaLinkRepository.findEntityMediaLinksByEntityIds(...)` để đồng thời tính chính xác `mediaCount` và lấy tối đa `MEDIA_PREVIEW_LIMIT = 4` phần tử `SocialPostMediaItem` đầu tiên theo thứ tự `displayOrder ASC, id ASC`.
  - [AdminSocialQueryIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/AdminSocialQueryIntegrationTest.java): thêm `listPostsReturnsOrderedMediaPreviewsCappedAtFourWithTrueMediaCount`.
- **Frontend:**
  - [AdminSocialPostCard.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostCard.jsx): bổ sung `MediaPreviewTile` và `PostCardMediaGallery` ngay bên dưới nội dung bài viết.

---

## 2. Cấu trúc Response bổ sung

Tái sử dụng DTO sẵn có `SocialPostMediaItem` (`mediaId`, `mediaType`, `mimeType`, `url`, `displayOrder`), **không** expose `storageKey`, `uploadToken`, hay `claimToken`:

```json
{
  "id": 42,
  "mediaCount": 5,
  "mediaPreviews": [
    {
      "mediaId": 101,
      "mediaType": "IMAGE",
      "mimeType": "image/jpeg",
      "url": "https://cdn.example.com/public/...",
      "displayOrder": 0
    },
    {
      "mediaId": 102,
      "mediaType": "VIDEO",
      "mimeType": "video/mp4",
      "url": "https://cdn.example.com/public/...",
      "displayOrder": 1
    }
  ]
}
```

- `mediaPreviews` luôn được cắt tối đa 4 item đầu tiên (`displayOrder ASC, id ASC`).
- `mediaCount` vẫn giữ tổng số Media hợp lệ thực tế (`PUBLIC` + `SOCIAL_POST` + `ATTACHED`).

---

## 3. Chiến lược tránh N+1

- Sử dụng lại query `mediaLinkRepository.findEntityMediaLinksByEntityIds(...)` (`JOIN FETCH ml.media m`) — chạy **đúng 1 câu SQL** cho toàn bộ `postIds` của trang hiện tại, thay vì query riêng từng bài.
- Đồng thời giảm được 1 câu SQL `COUNT` cũ vì `mediaCount` được cộng trực tiếp từ kết quả batch fetch này.

---

## 4. UI Media Preview trong `AdminSocialPostCard.jsx`

- **1 Media:** 1 ô vuông (`max-w-[180px]`).
- **2 Media:** 2 ô cạnh nhau (`grid-cols-2 max-w-[340px]`).
- **3 Media:** 3 ô (`grid-cols-3 max-w-[440px]`).
- **4 Media:** lưới 2×2 trên mobile / 4 ô trên `sm+`.
- **> 4 Media:** tối đa 4 ô; ô thứ 4 có overlay `+N` (`mediaCount - 4`).
- **Ảnh:** `<img loading="lazy" className="object-cover" />`.
- **Video:** `<video preload="metadata" muted playsInline />` (không autoplay) kèm icon `Play` và badge `VIDEO`.
- **Click:** mở `AdminSocialPostDetailDialog` để xem gallery đầy đủ.
- **Fallback:** hiển thị placeholder gọn khi thiếu URL, lỗi tải hoặc loại tệp khác.

---

## 5. Kết quả kiểm thử thực tế

- **Backend (`AdminSocialQueryIntegrationTest`):** `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`).
  - Xác nhận bài 0 media trả `mediaCount=0`, `mediaPreviews=[]`.
  - Xác nhận bài 5 media (gồm ảnh & video) trả `mediaCount=5`, `mediaPreviews` đúng 4 phần tử theo thứ tự `displayOrder ASC`, không lộ `uploadToken`/`storageKey`/`claimToken`.
- **Frontend lint (`npm.cmd --prefix frontend run lint`):** `Found 5 warnings and 0 errors.` (5 warnings có sẵn từ các file cũ).
- **Frontend build (`npm.cmd --prefix frontend run build`):** `✓ built in 3.12s`, exit code `0`.
- **Chưa kiểm thử:** kiểm thử trình duyệt/E2E runtime thực tế các case 1/2/3/4/>4 media và fallback lỗi ảnh/video trên `/admin/social`.

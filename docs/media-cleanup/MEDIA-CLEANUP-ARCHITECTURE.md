# MEDIA-CLEANUP-ARCHITECTURE – KIỂM TOÁN LƯU TRỮ & THIẾT KẾ DỌN DẸP MEDIA AN TOÀN

> **Task:** `MEDIA-CLEANUP-00`  
> **Trạng thái:** Audit Completed – Awaiting Review  
> **Phạm vi:** Chỉ kiểm toán source code hiện tại và đề xuất kiến trúc; chưa sửa code, chưa tạo migration, chưa xóa object trên Cloudflare R2.

---

## 1. Hiện trạng lưu trữ media

### 1.1. Tích hợp Cloudflare R2 (`backend/src/main/java/com/smartshop/modules/media/`)
- **SDK & Client (`MediaStorageConfig.java`):** Sử dụng AWS SDK for Java v2 (`software.amazon.awssdk:s3:2.29.52`) tương thích S3 API cho Cloudflare R2, kích hoạt khi `app.media.r2.enabled=true` (`R2_ENABLED`).
  - `S3Client` và `S3Presigner` cấu hình với `StaticCredentialsProvider` (`R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`), `pathStyleAccessEnabled(true)`, `region` (`R2_REGION`, mặc định `auto`), `endpoint` (`R2_ENDPOINT` hoặc `https://<R2_ACCOUNT_ID>.r2.cloudflarestorage.com`).
  - Khi `app.media.r2.enabled=false` (mặc định dev), `UnconfiguredStorageProvider` được nạp và trả về `503 MEDIA_STORAGE_NOT_CONFIGURED`.
- **Buckets & Visibility (`MediaR2Properties.java`, `MediaVisibility.java`):**
  - `PUBLIC` (`R2_PUBLIC_BUCKET`): dùng cho `USER_AVATAR`, `STORE_LOGO`, `STORE_COVER`, `PRODUCT_IMAGE`, `PRODUCT_REVIEW`, `STORE_REVIEW`, `VIDEO_SHOPPING`, `SOCIAL_POST`, `SOCIAL_COMMENT`, `VIDEO_COMMENT`. URL công khai được tạo qua `CloudflareR2StorageProvider.buildPublicUrl(storageKey)` = `${R2_PUBLIC_BASE_URL}/${storageKey}`.
  - `PRIVATE` (`R2_PRIVATE_BUCKET`): dùng cho `RETURN_EVIDENCE`, `CHAT_MEDIA`. Truy cập qua Presigned GET URL (`generatePresignedGetUrl`, TTL mặc định `600s` qua `GET /api/v1/media/{mediaId}/access-url`).
- **Tạo Object Key (`MediaValidationService.buildStorageKey`):**
  - Định dạng chuẩn: `{public|private}/{purpose-kebab-case}/{UUID}.{ext}` (ví dụ: `public/product-image/<uuid>.jpg`, `private/return-evidence/<uuid>.png`).
  - Kiểm tra magic bytes 64 byte đầu (`jpg`, `png`, `webp`, `mp4`, `webm`), đối chiếu `Content-Type`, giới hạn dung lượng (5 MB ảnh / 50 MB video), và quota tạm thời mỗi user (`20` file / `150 MB` ở trạng thái `UPLOADING` hoặc `PENDING_ATTACH`).
- **Xóa vật lý & Quản lý tập trung hiện có (Flyway `V6__add_media_management.sql`):**
  - Hệ thống **đã có** nền tảng quản lý media tập trung gồm 3 bảng: `media_files`, `media_links`, `media_delete_outbox`, cùng `CloudflareR2StorageProvider.deleteObject(visibility, storageKey)` (idempotent với `404`/`NoSuchKeyException`) và 3 `@Scheduled` jobs (`MediaCleanupJob`, `MediaDeleteOutboxJob`, `MediaReconciliationJob`).
  - **Nhận diện file SmartShop vs URL ngoài:** Các bản ghi qua module `media` lưu `storage_key` trong `media_files` (chỉ có 1 dạng key chuẩn do SmartShop sinh). Tuy nhiên, các cột URL legacy (`product_images.image_url`, `stores.logo_url`, `return_requests.evidence_urls`, `order_items.product_image`) chỉ lưu chuỗi URL và có thể chứa URL ngoài hoặc URL cũ chưa nằm trong `media_files`.

---

## 2. Sơ đồ upload và tham chiếu file hiện tại

```mermaid
flowchart TD
    Client["Client (Web/Mobile)"] -->|"1. POST /api/v1/media/upload (multipart + purpose)"| MediaCtrl["MediaController"]
    MediaCtrl --> MediaSvc["MediaService"]
    MediaSvc -->|"Phase 1: Insert UPLOADING + check temp quota"| DBMedia[("media_files")]
    MediaSvc -->|"Phase 2: putObject"| R2[("Cloudflare R2 (PUBLIC / PRIVATE)")]
    MediaSvc -->|"Phase 3: Update PENDING_ATTACH (TTL 24h)"| DBMedia

    Client -->|"2. Submit form/entity kèm mediaId"| DomainSvc["Domain Services (User, Store, Product, Review, Social, Video, Chat, Return)"]
    DomainSvc -->|"attachMedia()"| LinkSvc["MediaLinkService"]
    LinkSvc -->|"status = ATTACHED"| DBMedia
    LinkSvc -->|"Insert row (entity_type, entity_id)"| DBLinks[("media_links")]

    DomainSvc -->|"Thay thế / Xóa / Thu hồi"| LinkSvc
    LinkSvc -->|"Xóa media_links & kiểm tra existsByMediaId"| DBLinks
    LinkSvc -->|"snapshot_protected = true -> RETAINED"| DBMedia
    LinkSvc -->|"Không còn link & không protected -> PENDING_DELETE"| Outbox[("media_delete_outbox")]

    Jobs["Scheduled Jobs: Cleanup / Outbox / Reconciliation"] -->|"Xác minh & deleteObject"| R2
```

---

## 3. Danh sách module, API, service, entity, bảng và cột liên quan

| Loại Media | Module | API Upload / Attach / Access | Service xử lý | Bảng & Cột lưu trữ / tham chiếu | Xử lý khi thay thế / xóa | Dùng chung nhiều bản ghi? |
|---|---|---|---|---|---|---|
| Ảnh đại diện User (`USER_AVATAR`) | `user` | `POST /api/v1/media/upload`, `PUT /api/v1/users/me/avatar` | `MediaService`, `UserService.updateAvatar`, `MediaLinkService` | `users.avatar_url`; `media_links (USER)` | `updateAvatar` gọi `detachMedia` (queue outbox) trước khi attach ảnh mới | Không (`uk_media_links_target` + check `MEDIA_ALREADY_ATTACHED`) |
| Logo & Cover Shop (`STORE_LOGO`, `STORE_COVER`) | `store` | `POST /api/v1/media/upload`, `PUT /api/v1/seller/stores/me/logo`, `.../cover`, legacy `PUT /api/v1/seller/stores/me` | `StoreService.updateMyStoreMedia`, `StoreService.updateMyStore` | `stores.logo_url`, `stores.cover_url`; `media_links (STORE)` | `/logo`, `/cover` gọi `detachMedia` theo `purpose`; legacy `PUT /seller/stores/me` sửa thẳng `logoUrl` | Không |
| Ảnh sản phẩm (`PRODUCT_IMAGE`) | `catalog` | `POST /api/v1/media/upload`, `POST/DELETE /api/v1/seller/products/{id}/media`, legacy `POST /seller/products/{id}/images`, `DELETE /seller/images/{imageId}` | `ProductService`, `MediaLinkService` | `product_images.image_url` (legacy); `media_links (PRODUCT)` | `detachProductMedia` gọi `detachMedia`; `deleteProduct` chỉ soft-delete `products.deleted_at` | Hiện tại `media_links` 1-1; URL có thể bị copy sang `order_items.product_image` |
| Snapshot ảnh đơn hàng | `order` | Tạo lúc `POST /api/v1/orders` | `CheckoutService.prepareCheckout` / `checkout` | `order_items.product_image` (chuỗi URL snapshot) | Không bao giờ xóa | **Có** (nhiều `order_items` có thể trỏ cùng URL với `product_images`/`media_files`) |
| Bằng chứng trả hàng (`RETURN_EVIDENCE`, `PRIVATE`) | `returns` | `POST /api/v1/media/upload`, `POST /api/v1/seller-orders/{id}/returns`, `GET /api/v1/returns/{id}/evidence-media`, `GET /api/v1/media/{id}/access-url` | `ReturnService`, `MediaAccessService`, `MediaLinkService` | `return_requests.evidence_urls` (legacy text); `media_links (RETURN_REQUEST)` | Không detach khi cancel/reject/refund | Không |
| Ảnh/Video đánh giá (`PRODUCT_REVIEW`, `STORE_REVIEW`) | `review` | `POST /api/v1/media/upload`, CRUD review | `ProductReviewService`, `StoreReviewService`, `ReviewModerationService` | `media_links (PRODUCT_REVIEW / STORE_REVIEW)` | `update*Review` diff & `detachMedia`; `delete*Review` detach trước khi xóa DB; `hideReview` giữ nguyên | Không |
| Ảnh/Video bài viết & bình luận MXH (`SOCIAL_POST`, `SOCIAL_COMMENT`) | `social` | `POST /api/v1/media/upload`, CRUD social post/comment | `SocialPostService`, `SocialCommentService`, `SocialModerationService` | `media_links (SOCIAL_POST / SOCIAL_COMMENT)` | `updatePost` diff & `detachMedia`; `deletePost` chỉ detach `SOCIAL_POST`; `deleteComment` cascade subtree `SOCIAL_COMMENT` | Không |
| Video ngắn & bình luận video (`VIDEO_SHOPPING`, `VIDEO_COMMENT`) | `video` | `POST /api/v1/media/upload`, publish/delete video & comment | `VideoService`, `VideoInteractionService` | `videos` (không có cột URL/thumbnail riêng); `media_links (VIDEO / VIDEO_COMMENT)` | `deleteVideo` detach cả `VIDEO` và toàn bộ `VIDEO_COMMENT`; `deleteComment` cascade `VIDEO_COMMENT` | Không |
| Media trong Chat (`CHAT_MEDIA`, `PRIVATE`) | `chat` | `POST /api/v1/media/upload`, send/recall/delete message/conversation, `GET /api/v1/media/{id}/access-url` | `ChatService`, `MediaAccessService` | `media_links (MESSAGE)` | `recallMessage` detach media; `deleteConversation` (khi cả 2 bên xóa) gọi `detachAllMediaForConversationCleanup` | Không |

---

## 4. Các luồng đang có khả năng gây orphan file (và lỗ hổng nghiêm trọng)

1. **LỖ HỔNG NGHIÊM TRỌNG – `order_items.product_image` chưa được bảo vệ (`snapshot_protected`):**
   - `CheckoutService` không bao giờ đặt `media_files.snapshot_protected = true` khi tạo `OrderItem`.
   - Nếu Seller gỡ ảnh sản phẩm (`ProductService.detachProductMedia`) sau khi khách đã mua hàng, `MediaLinkService` thấy `snapshot_protected == false` → đưa vào `media_delete_outbox` → **xóa vật lý file khỏi R2**, làm hỏng vĩnh viễn ảnh snapshot lịch sử đơn hàng (`order_items.product_image`).
2. **Xóa mềm bài viết MXH (`SocialPostService.deletePost`) không detach `SOCIAL_COMMENT`:**
   - `deletePost` chỉ detach `MediaEntityType.SOCIAL_POST`, không thu hồi `media_links` của các `SocialComment` thuộc bài viết đó → file comment bị kẹt ở trạng thái `ATTACHED` vĩnh viễn trên DB và R2.
3. **Soft-delete User (`AdminUserService.softDeleteUser`) không detach `USER_AVATAR`:**
   - Khi Admin xóa mềm user (`deleted_at != null`), `media_links (USER)` và `users.avatar_url` vẫn giữ nguyên ở `ATTACHED` → orphan vĩnh viễn nếu không khôi phục.
4. **Legacy `StoreService.updateMyStore` (`PUT /api/v1/seller/stores/me`):**
   - Cho phép ghi đè/xóa `stores.logo_url` bằng chuỗi text mà không detach `MediaEntityType.STORE` (`STORE_LOGO`) tương ứng.
5. **Xóa mềm sản phẩm (`ProductService.deleteProduct`) không xử lý `PRODUCT_IMAGE`:**
   - Chỉ đặt `products.deleted_at = now` và `status = INACTIVE`, giữ nguyên `media_links`. (Lưu ý: nếu giữ để hiển thị trong đơn hàng/review cũ thì hợp lý, nhưng nếu không có đơn hàng tham chiếu và hết hạn khôi phục thì sẽ tồn đọng lâu dài nếu không có chính sách TTL hoặc `snapshot_protected`).
6. **Cả hai người dùng xóa tin nhắn phía mình (`ChatService.deleteMessageForMe`):**
   - Tin nhắn ẩn khỏi cả hai phía nhưng `CHAT_MEDIA` vẫn `ATTACHED` cho tới khi cả hai xóa toàn bộ hội thoại (`deleteConversation`).
7. **Rủi ro ở `MediaBucketReconciliationService.reconcileBucket`:**
   - Hiện tại `reconcileBucket` chỉ giữ `PROTECTED_STATUSES = [ATTACHED, RETAINED, PENDING_ATTACH]`, **chưa** kiểm tra `UPLOADING` còn hạn và **chưa** đối chiếu ngược các URL còn tham chiếu ở bảng legacy (`order_items.product_image`, `product_images.image_url`, `stores.logo_url`, `stores.cover_url`, `users.avatar_url`, `return_requests.evidence_urls`). Nếu một object R2 nằm ngoài `media_files` (legacy upload) hoặc đã bị `PENDING_DELETE` nhưng còn trong `order_items.product_image`, reconciliation hiện tại có nguy cơ xóa nhầm!

---

## 5. Những tham chiếu không được phép xóa

1. **`order_items.product_image`:** Snapshot lịch sử giao dịch bất biến; tuyệt đối không được xóa file R2 khi `product_images` hoặc `media_links (PRODUCT)` không còn trỏ tới nó.
2. **`MediaEntityType.RETURN_REQUEST` (`RETURN_EVIDENCE`) & `return_requests.evidence_urls`:** Bằng chứng tranh chấp/hoàn tiền/kiểm toán (ADR-026), cần giữ nguyên sau khi tạo yêu cầu, hủy, từ chối hoặc hoàn tiền.
3. **Nội dung bị ẩn/kiểm duyệt tạm thời (`HIDDEN` / `INACTIVE` chưa xóa vĩnh viễn):**
   - Sản phẩm bị Admin/Seller ẩn (`ProductStatus.INACTIVE` khi chưa xóa).
   - Review bị ẩn (`ReviewModerationService.hideReview` -> `ReviewStatus.HIDDEN`).
   - Bài viết / bình luận MXH bị ẩn (`SocialModerationService` -> `HIDDEN`, có thể `RESTORE`).
4. **Object được dùng chung bởi nhiều bản ghi:** Bất kỳ `MediaFile` nào còn ít nhất 1 `media_links` hoặc còn tham chiếu URL hợp lệ trong bảng khác.
5. **URL bên ngoài (External URL):** Các URL không thuộc `${R2_PUBLIC_BASE_URL}` hoặc không có `storage_key` do SmartShop quản lý (ví dụ link ảnh nhập tay legacy).

---

## 6. So sánh các phương án cleanup

| Tiêu chí | Phương án A: Xóa trực tiếp có kiểm tra | Phương án B: Delayed Cleanup / Outbox | Phương án C: Quản lý Media tập trung + Outbox + Reconciliation *(Hiện tại)* |
|---|---|---|---|
| **Nguyên lý** | Khi xóa/thay thế, kiểm tra DB rồi gọi `R2.deleteObject()` ngay trong luồng API | Đánh dấu `PENDING_DELETE`, chờ grace period, Job nền kiểm tra lại rồi mới xóa R2 & retry | Bảng `media_files` (metadata, status, `snapshot_protected`) + `media_links` (ref) + `media_delete_outbox` (retry/lease) + Reconciliation Job |
| **Tính nhất quán DB ↔ R2** | Kém: DB và R2 không cùng transaction (R2 xóa xong nhưng DB rollback → mất file; DB commit nhưng R2 lỗi → orphan) | Cao: DB commit outbox trong cùng transaction, R2 xóa bất đồng bộ và retry idempotent | Cao nhất: kiểm soát cả lifecycle (`UPLOADING` → `PENDING_ATTACH` → `ATTACHED` / `RETAINED` → `PENDING_DELETE` → `DELETED`) |
| **Độ trễ API người dùng** | Chậm (chờ HTTP call tới R2) | Nhanh | Nhanh |
| **Chống xóa nhầm snapshot / dùng chung** | Dễ sót nếu check không đủ bảng | Tốt nếu job re-verify đủ tham chiếu | Tốt nhất nếu bổ sung đủ `snapshot_protected` & kiểm tra bảng legacy trước khi xóa |
| **Khả năng quan sát & Admin UI** | Không có | Có bảng outbox | Đầy đủ metadata (MIME, size, owner, status, retry, error) để thống kê dung lượng & quản trị |

---

## 7. Kiến trúc đề xuất và lý do lựa chọn

**Lựa chọn:** Tiếp tục sử dụng và **gia cố (Harden)** **Phương án C kết hợp Phương án B** đã có sẵn trên SmartShop (`media_files` + `media_links` + `media_delete_outbox` + Scheduled Jobs), thay vì xây mới hoặc quay về Phương án A.

### Các điểm gia cố bắt buộc trên kiến trúc hiện tại:
1. **Bảo vệ Snapshot Đơn hàng (`snapshot_protected`):**
   - Ngay trong `CheckoutService.checkout(...)` (cùng transaction tạo `OrderItem`), tìm các `MediaFile` tương ứng với `OrderItem.productImage` (hoặc `PRODUCT_IMAGE` đang gắn với `productId`) và cập nhật `snapshot_protected = true`.
   - Khi Seller gọi `detachProductMedia`, `MediaLinkService` sẽ tự động chuyển `MediaFile` sang trạng thái `RETAINED` thay vì `PENDING_DELETE`.
2. **Bảo vệ đa tầng trước khi xóa vật lý (`Pre-Delete Verification Gate`):**
   - Trong `MediaDeleteOutboxService` (trước `storageProvider.deleteObject`) và `MediaBucketReconciliationService` (trước khi xóa orphan):
     - Kiểm tra `media_links` còn tồn tại không.
     - Kiểm tra `media_files.snapshot_protected` và `status` (`ATTACHED`, `RETAINED`, `PENDING_ATTACH`, hoặc `UPLOADING` còn hạn).
     - Kiểm tra chéo URL công khai (`buildPublicUrl(storageKey)`) với `order_items.product_image`, `product_images.image_url`, `users.avatar_url`, `stores.logo_url`, `stores.cover_url`. Nếu còn bất kỳ tham chiếu hợp lệ nào → hủy xóa, chuyển `RETAINED` (nếu thuộc `order_items`) hoặc báo cảnh báo để đối soát.
3. **Grace Period trước khi xóa vật lý:**
   - Thêm khoảng chờ cấu hình được (ví dụ `delete-grace-minutes`, mặc định `60` phút hoặc `24` giờ cho nội dung người dùng vừa gỡ) bằng cách đặt `next_retry_at = now + gracePeriod` khi enqueue từ `detachMedia`, giúp giảm thiểu rủi ro khôi phục nhầm hoặc race condition.
4. **Đóng các lỗ hổng orphan ở các module:**
   - `SocialPostService.deletePost`: cascade detach `SOCIAL_COMMENT` của các comment thuộc bài viết.
   - `StoreService.updateMyStore`: đồng bộ/detach `STORE_LOGO` khi `logoUrl` thay đổi hoặc bị xóa; ưu tiên bỏ dần cập nhật URL text thô.
   - `AdminUserService.softDeleteUser`: quyết định rõ chính sách giữ hay đưa avatar vào hàng chờ có grace period dài (hoặc giữ nguyên đến khi hard-anonymize).

---

## 8. Đề xuất Database / Migration

Hiện tại `V6__add_media_management.sql` đã có đủ 3 bảng `media_files`, `media_links`, `media_delete_outbox` (gồm `snapshot_protected`, `size_bytes`, `mime_type`, `status`, `retry_count`, `claim_token`, `locked_until`, `last_error`).

**Đề xuất kiểm tra/bổ sung nhỏ ở phase triển khai (tạo migration mới `V24__...` khi được duyệt):**
- **Lý do:** Hỗ trợ truy vấn nhanh `order_items.product_image` khi đối soát hoặc tìm `MediaFile` theo `storage_key` / URL, và cho phép theo dõi thống kê Admin theo `status` + `media_type`.
- **Bảng/Cột ảnh hưởng:**
  - Có thể thêm index `idx_media_files_status_type_size (status, media_type, size_bytes)` trên `media_files` để tối ưu query thống kê Admin.
  - Có thể thêm cột `order_items.product_image_media_id BIGINT NULL` (không FK cứng hoặc FK nullable tới `media_files.id`) hoặc index `idx_order_items_product_image (product_image(255))` để kiểm tra bảo vệ snapshot nhanh chóng mà không full-table scan `order_items`.
- **Tác động dữ liệu & Rollback:** Không làm thay đổi dữ liệu cũ (`NULL` mặc định, chỉ `CREATE INDEX` / `ADD COLUMN NULL`), rollback đơn giản bằng `DROP INDEX` / `DROP COLUMN`.
- **Phương án thay thế:** Không thêm cột trên `order_items`, chỉ dùng `snapshot_protected = true` trong `CheckoutService` kết hợp tra cứu `storage_key` từ `buildPublicUrl` ở `CheckoutService` lúc đặt hàng (hiệu năng cao, không cần sửa `order_items`).

---

## 9. Đề xuất Scheduled Job và Retry

Hệ thống đã có 3 job với `@ConditionalOnProperty(name = "app.media.cleanup.enabled", havingValue = "true", matchIfMissing = true)`:
1. **`MediaCleanupJob` (`fixedDelay = 300_000 ms`):** Quét `UPLOADING` quá hạn (`15m + 2m grace`) và `PENDING_ATTACH` quá hạn (`24h`), chuyển `PENDING_DELETE` và tạo row `media_delete_outbox`.
2. **`MediaDeleteOutboxJob` (`fixedDelay = 30_000 ms`):**
   - Claim row bằng `claim_token` + `locked_until` (`5m` lease) theo cơ chế fail-closed để nhiều instance không xử lý trùng.
   - Gọi `storageProvider.deleteObject` (idempotent với 404).
   - **Retry:** Exponential backoff `min(3600s, 30s * 2^(retryCount - 1))`, tối đa `outboxMaxRetries = 10` lần; vượt ngưỡng chuyển `FAILED` để Admin kiểm tra/retry thủ công.
3. **`MediaReconciliationJob` (`fixedDelay = 3_600_000 ms`):**
   - Chỉ chạy khi `app.media.r2.enabled=true`.
   - Quét R2 object cũ hơn `reconcileMinAgeHours = 24h`.
   - **Cải tiến bắt buộc trước khi bật diện rộng:** Bổ sung `UPLOADING` vào `PROTECTED_STATUSES` (nếu chưa hết hạn) và kiểm tra chéo `order_items.product_image` + các cột URL legacy, đồng thời **hỗ trợ chế độ `dry-run` (`app.media.cleanup.reconcile-dry-run=true`)** để ghi log trước khi xóa thật.

---

## 10. Đề xuất Admin Media Storage (Thiết kế)

### 10.1. Backend Admin API (`/api/v1/admin/media`, `@PreAuthorize("hasRole('ADMIN')")` / `SecurityConfig` `/api/v1/admin/**`)
- `GET /api/v1/admin/media/stats`: tổng số file, tổng dung lượng (`SUM(size_bytes)`) phân theo `status` (`ATTACHED`, `RETAINED`, `PENDING_ATTACH`, `PENDING_DELETE`, `DELETED`), theo `mediaType` (`IMAGE`, `VIDEO`), theo `purpose`, và số lượng outbox `PENDING`/`FAILED`.
- `GET /api/v1/admin/media/outbox?status=PENDING|PROCESSING|FAILED|DONE&page=0&size=20`: danh sách hàng chờ xóa, `retryCount`, `nextRetryAt`, `lastError`, `storageKey` (không trả credentials hay signed URL nhạy cảm).
- `POST /api/v1/admin/media/outbox/{outboxId}/retry`: đặt lại `status = PENDING`, `nextRetryAt = now`, `retryCount = 0` cho bản ghi `FAILED` (có audit log Admin).
- `POST /api/v1/admin/media/outbox/retry-failed`: retry hàng loạt bản ghi `FAILED`.
- `POST /api/v1/admin/media/cleanup/run`: kích hoạt thủ công `MediaCleanupService` + `MediaDeleteOutboxService` theo batch giới hạn (yêu cầu xác nhận từ Admin UI).
- *(Tùy chọn)* `POST /api/v1/admin/media/reconcile/dry-run`: chạy đối soát R2 ở chế độ chỉ đọc để Admin xem danh sách orphan dự kiến trước khi xóa.

### 10.2. Frontend Admin UI (`/admin/media-storage`)
- Thêm mục **"Quản lý Media"** vào menu Admin (`navigationConfig.js`).
- **Cards thống kê:** Tổng dung lượng đang dùng, dung lượng ảnh/video, số file đang chờ xóa (`PENDING_DELETE`), số file lỗi (`FAILED`).
- **Tabs danh sách:** `Chờ xóa (Pending)` | `Xóa thất bại (Failed)` | `Đã bảo vệ (Retained)` | `Lịch sử đã xóa (Done)`.
- **Hành động:** Nút `Retry` từng dòng hoặc `Retry tất cả lỗi`, nút `Chạy dọn dẹp ngay` kèm hộp thoại xác nhận rõ ràng. Tuyệt đối không cho phép Admin nhập `storageKey` tùy ý từ client để xóa thẳng R2.

---

## 11. Rủi ro và phương án kiểm thử (13 tình huống bắt buộc)

| # | Tình huống | Rủi ro hiện tại & Cách xử lý an toàn |
|---|---|---|
| 1 | Người dùng thay avatar | `UserService.updateAvatar` detach `USER` link cũ → queue outbox → xóa R2 an toàn. Cần đảm bảo grace period nếu cần. |
| 2 | Seller thay/gỡ ảnh sản phẩm | `detachProductMedia` detach link cũ. **Rủi ro:** nếu ảnh đã nằm trong `order_items.product_image`, hiện tại vẫn bị xóa! Phải set `snapshot_protected = true` khi checkout. |
| 3 | Seller xóa sản phẩm | `deleteProduct` chỉ soft-delete (`deleted_at`). Không xóa ngay ảnh vì đơn hàng/review cũ có thể tham chiếu; giữ `ATTACHED` hoặc chỉ dọn khi xác nhận không còn `order_items` / hết hạn lưu trữ. |
| 4 | Admin/Seller ẩn sản phẩm | Chỉ đổi `status = INACTIVE`; **tuyệt đối không** detach hay xóa media. |
| 5 | Admin/User xóa bài viết MXH | `SocialPostService.deletePost` hiện chỉ detach `SOCIAL_POST`, **bỏ sót `SOCIAL_COMMENT`** → cần bổ sung cascade detach `SOCIAL_COMMENT`; nếu chỉ `HIDE` (`SocialModerationService`), giữ nguyên media. |
| 6 | Admin/User xóa video | `VideoService.deleteVideo` đã detach cả `VIDEO` và toàn bộ `VIDEO_COMMENT` an toàn. |
| 7 | Một ảnh được dùng bởi nhiều nội dung | `MediaLinkService` kiểm tra `mediaLinkRepository.existsByMediaId(mediaId)` sau khi xóa link; chỉ queue outbox khi `existsByMediaId == false`. |
| 8 | Ảnh sản phẩm đã thành snapshot đơn hàng | Bắt buộc đặt `snapshot_protected = true` trên `MediaFile` khi `CheckoutService` tạo `OrderItem`, cộng thêm bước kiểm tra chéo `order_items.product_image` trước khi xóa vật lý. |
| 9 | DB đã ghi nhận xóa (`PENDING_DELETE`) nhưng R2 lỗi | `MediaDeleteOutboxService` giữ outbox ở `PENDING`, tăng `retryCount`, áp dụng exponential backoff (tối đa 10 lần → `FAILED`), không đánh dấu `MediaFile` là `DELETED`. |
| 10 | R2 đã xóa thành công nhưng cập nhật DB thất bại | Lần retry tiếp theo gọi `R2.deleteObject` sẽ nhận 404/NoSuchKey (idempotent) và hoàn tất cập nhật `DONE` + `DELETED` trên DB. |
| 11 | Upload R2 thành công nhưng lưu DB thất bại | `MediaService.executePhase2OrCleanup` xóa bù ngay trên R2; nếu xóa bù cũng lỗi, `MediaReconciliationJob` (sau grace 24h) sẽ phát hiện object không có trong `media_files` và dọn sạch. |
| 12 | URL bên ngoài không thuộc Cloudflare R2 | Không có bản ghi trong `media_files`; mọi thao tác xóa chỉ chạy trên `storage_key` thuộc `media_files` và bucket cấu hình của SmartShop, bỏ qua hoàn toàn URL ngoài. |
| 13 | File không còn tham chiếu nhưng chưa có trong outbox | `MediaCleanupJob` xử lý `UPLOADING`/`PENDING_ATTACH` hết hạn; `MediaReconciliationJob` (kết hợp `dry-run` và kiểm tra chéo bảng legacy) xử lý orphan trên bucket. |

### Phương án kiểm thử đề xuất khi triển khai
- Unit tests cho `Pre-Delete Verification Gate`, `Grace Period`, `backoff`, và `snapshot_protected`.
- Integration tests với MariaDB: checkout tạo `OrderItem` → seller detach ảnh sản phẩm → xác minh `MediaFile.status == RETAINED` và không có row trong `media_delete_outbox`; `SocialPostService.deletePost` → xác minh `SOCIAL_COMMENT` cũng được queue cleanup; Admin API stats/retry/cleanup phân quyền `ADMIN` vs `CUSTOMER`/`SELLER` (403).

---

## 12. Lộ trình triển khai chia task nhỏ

1. **`MEDIA-CLEANUP-01` – Snapshot Protection & Pre-Delete Safety Gate:**
   - Cập nhật `CheckoutService` để set `snapshot_protected = true` cho `MediaFile` của sản phẩm trong đơn hàng.
   - Bổ sung kiểm tra chéo `order_items.product_image` & legacy URLs trong `MediaDeleteOutboxService` và `MediaBucketReconciliationService`, kèm cờ `reconcile-dry-run`.
   - Thêm grace period cấu hình được cho outbox khi detach.
2. **`MEDIA-CLEANUP-02` – Đóng các lỗ hổng Orphan trên các Module:**
   - `SocialPostService.deletePost`: cascade detach `SOCIAL_COMMENT`.
   - `StoreService.updateMyStore`: đồng bộ/detach `STORE_LOGO` khi thay đổi `logoUrl`.
   - Rà soát chính sách `AdminUserService.softDeleteUser` (`USER_AVATAR`).
3. **`MEDIA-CLEANUP-03` – Backend Admin Media Storage API:**
   - Migration index tối ưu (nếu cần), `AdminMediaController`, `AdminMediaService`, DTO thống kê dung lượng, xem outbox (`PENDING`/`FAILED`), retry và trigger cleanup thủ công.
4. **`MEDIA-CLEANUP-04` – Frontend Admin Media Storage UI:**
   - Trang `/admin/media-storage` hiển thị thống kê dung lượng, danh sách chờ xóa/lỗi, nút Retry và chạy dọn dẹp có xác nhận.
5. **`MEDIA-CLEANUP-05` – Kiểm thử tích hợp & đối soát thực tế (Dry-run → Production):**
   - Chạy `reconcile-dry-run` trên môi trường thật, đối soát log và bật cleanup tự động an toàn.

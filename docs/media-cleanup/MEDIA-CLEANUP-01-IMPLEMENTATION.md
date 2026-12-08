# MEDIA-CLEANUP-01 – SNAPSHOT PROTECTION & PRE-DELETE SAFETY GATE

> **Task:** `MEDIA-CLEANUP-01`  
> **Trạng thái:** `MEDIA-CLEANUP-01 – Awaiting Review`  
> **Phạm vi:** Gia cố bảo vệ snapshot đơn hàng khi checkout, Pre-Delete Verification Gate trong Outbox, Grace Period khi detach media, và Reconciliation Safety + Dry-Run mặc định.

---

## 1. Kiến trúc trước và sau khi sửa

### Trước khi sửa
- `CheckoutService.checkout(...)` sao chép URL ảnh sản phẩm vào `order_items.product_image` nhưng **không** đánh dấu `media_files.snapshot_protected = true`, khiến `ProductService.detachProductMedia` có thể đưa ảnh đang là snapshot đơn hàng vào `media_delete_outbox` và xóa vật lý khỏi Cloudflare R2.
- `MediaLinkService.enqueueDeleteOrRetainDetachedMedia(...)` đặt `next_retry_at = now` ngay lập tức (không có grace period) và `attachMedia(...)` không hỗ trợ khôi phục bản ghi `PENDING_DELETE` còn trong grace period.
- `MediaDeleteOutboxService.claimTaskFailClosed(...)` chỉ kiểm tra `MediaFile.status` (`ATTACHED`, `RETAINED`, `DELETED`) mà không lock `FOR UPDATE` trên `media_files`, không kiểm tra lại `media_links`, `snapshot_protected`, `order_items.product_image`, hoặc các bảng URL legacy.
- `MediaBucketReconciliationService.reconcileBucket(...)` chỉ bảo vệ `ATTACHED`, `RETAINED`, `PENDING_ATTACH`; chưa bảo vệ `UPLOADING` còn hạn, chưa đối chiếu URL legacy, và mặc định xóa thật thay vì `dry-run`.

### Sau khi sửa
- **Snapshot Protection:** `CheckoutService.checkout(...)` khóa `MediaFile` tương ứng với `OrderItem.productImage` theo thứ tự ID tăng dần (`FOR UPDATE`) và đặt `snapshot_protected = true` trong cùng transaction tạo đơn hàng.
- **Pre-Delete Verification Gate (`MediaReferenceSafetyService` + `MediaDeleteOutboxService`):** trước khi gọi `storageProvider.deleteObject(...)`, worker khóa `MediaFile` (`FOR UPDATE`) và xác minh lại `media_links`, `snapshot_protected`, `order_items.product_image`, `product_images.image_url`, `users.avatar_url`, `stores.logo_url`, `stores.cover_url`, và `return_requests.evidence_urls` theo nguyên tắc fail-closed.
- **Grace Period:** `MediaLinkService` đặt `next_retry_at = now + deleteGraceMinutes` (mặc định `60` phút) và cho phép `attachMedia(...)` khôi phục an toàn media `PENDING_DELETE` khi outbox vẫn đang `PENDING` trong thời gian grace period.
- **Reconciliation Safety & Dry-Run:** `MediaBucketReconciliationService` bảo vệ thêm `UPLOADING` còn hạn (`expires_at > now`), `snapshot_protected = true`, và mọi key còn được tham chiếu bởi bảng legacy; chế độ `reconcile-dry-run` mặc định là `true`.

---

## 2. Các file đã thay đổi / tạo mới

### Backend Source
- `backend/src/main/java/com/smartshop/modules/media/config/MediaCleanupProperties.java`
- `backend/src/main/resources/application.properties`
- `backend/src/main/java/com/smartshop/modules/media/repository/MediaFileRepository.java`
- `backend/src/main/java/com/smartshop/modules/media/repository/MediaDeleteOutboxRepository.java`
- `backend/src/main/java/com/smartshop/modules/order/repository/OrderItemRepository.java`
- `backend/src/main/java/com/smartshop/modules/catalog/repository/ProductImageRepository.java`
- `backend/src/main/java/com/smartshop/modules/user/repository/UserRepository.java`
- `backend/src/main/java/com/smartshop/modules/store/repository/StoreRepository.java`
- `backend/src/main/java/com/smartshop/modules/returns/repository/ReturnRequestRepository.java`
- `backend/src/main/java/com/smartshop/modules/media/service/MediaReferenceSafetyService.java` *(mới)*
- `backend/src/main/java/com/smartshop/modules/order/service/CheckoutService.java`
- `backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java`
- `backend/src/main/java/com/smartshop/modules/media/service/MediaDeleteOutboxService.java`
- `backend/src/main/java/com/smartshop/modules/media/service/MediaBucketReconciliationService.java`

### Backend Tests
- `backend/src/test/java/com/smartshop/modules/media/MediaCleanupSafetyGateIntegrationTest.java` *(mới)*
- `backend/src/test/java/com/smartshop/modules/media/service/MediaBucketReconciliationTest.java`
- `backend/src/test/java/com/smartshop/modules/media/MediaBucketReconciliationIntegrationTest.java`

### Tài liệu
- `docs/media-cleanup/MEDIA-CLEANUP-01-IMPLEMENTATION.md` *(mới)*
- `docs/10-Progress-Log3.md` *(mới)*

---

## 3. Cơ chế Snapshot Protection trong CheckoutService

1. Trong `CheckoutService.prepareCheckout(...)`:
   - Khi ảnh đại diện sản phẩm được lấy từ `MediaLink` (`PRODUCT_IMAGE`, `ATTACHED`), lưu trực tiếp `productImageMediaId` vào `CheckoutLineSnapshot`.
   - Khi ảnh đại diện lấy từ bảng legacy `product_images.image_url`, giữ nguyên URL snapshot trên `OrderItem.productImage`.
2. Trong `CheckoutService.checkout(...)` (cùng `@Transactional` tạo `Order`, `SellerOrder`, `OrderItem`):
   - Gọi `protectOrderItemSnapshotMedia(prepared.allLines())`.
   - Thu thập các `mediaId` từ `productImageMediaId` và trích xuất `storageKey` từ các `productImage` URL nếu URL bắt đầu bằng `${app.media.r2.public-base-url}/` (URL bên ngoài không khớp base URL sẽ trả về `null` và bị bỏ qua).
   - Loại trùng lặp bằng `Set<Long>`, sắp xếp tăng dần theo `mediaId`, khóa bi quan `findAllByIdInForUpdateOrderByIdAsc(sortedMediaIds)`, và đặt `snapshotProtected = true` cho các bản ghi chưa bị `DELETED`.
   - Chỉ ảnh thực sự dùng làm snapshot trong `OrderItem` mới được đánh dấu; các ảnh phụ khác của sản phẩm không bị đánh dấu.

---

## 4. Cơ chế Pre-Delete Verification Gate

Trong `MediaDeleteOutboxService.claimTaskFailClosed(...)`:
1. Claim outbox row bằng `claimForProcessing(...)` (`claim_token` + `locked_until` lease).
2. Khóa `MediaFile` bằng `findAllByIdInForUpdateOrderByIdAsc(List.of(mediaId))`.
3. Gọi `MediaReferenceSafetyService.verifyBeforePhysicalDelete(media)` để kiểm tra theo thứ tự:
   - `media_links` còn tồn tại → `REATTACHED_ACTIVE`: khôi phục `MediaFile.status = ATTACHED`, đánh dấu outbox `DONE`, không gọi R2.
   - `media.snapshotProtected == true` hoặc `order_items.product_image` còn tham chiếu → `RETAIN_SNAPSHOT`: đặt `snapshotProtected = true`, `MediaFile.status = RETAINED`, đánh dấu outbox `DONE`, không gọi R2.
   - `product_images.image_url`, `users.avatar_url`, `stores.logo_url`, `stores.cover_url`, hoặc `return_requests.evidence_urls` còn tham chiếu → `ABORT_REFERENCED`: ghi nhận `FAILED` kèm lý do vào `media_delete_outbox` để đối soát, tuyệt đối không gọi R2.
4. Nếu bất kỳ truy vấn DB nào ném `RuntimeException`, transaction `claimTaskFailClosed` rollback toàn bộ (bao gồm `claimForProcessing`) và trả về `null` (fail-closed), không gọi `storageProvider.deleteObject(...)`.

---

## 5. Xử lý Race Condition

- **Checkout vs Detach:** `CheckoutService` khóa `MediaFile` theo thứ tự ID tăng dần và đặt `snapshot_protected = true`; `MediaLinkService.detachMedia` khóa target entity trước rồi khóa `MediaFile` theo thứ tự ID tăng dần. Ngay cả khi `detachMedia` chạy trước hoặc đồng thời, `Pre-Delete Verification Gate` kiểm tra chéo `order_items.product_image` trước khi xóa vật lý.
- **Re-attach trong Grace Period vs Outbox Worker:** `MediaLinkService.attachMedia(...)` và `MediaDeleteOutboxService.claimTaskFailClosed(...)` cùng khóa dòng `MediaFile` bằng `FOR UPDATE`. `attachMedia(...)` chỉ cho phép khôi phục `PENDING_DELETE` khi outbox vẫn là `PENDING` và còn hạn grace (`next_retry_at > now`), đồng thời xóa bản ghi outbox `PENDING` (`deletePendingByMediaId`) trong cùng transaction. Nếu worker đã claim (`PROCESSING`), `attachMedia` từ chối với `MEDIA_INVALID_STATUS`.
- **Multi-worker Outbox:** giữ nguyên cơ chế `claim_token`, `locked_until` lease, và fencing (`markDoneIfClaimed`, `releaseForRetryIfClaimed`, `markFailedIfClaimed`).

---

## 6. Cấu hình Grace Period và Dry-Run

Trong `MediaCleanupProperties` và `application.properties`:
- `app.media.cleanup.delete-grace-minutes` (`MEDIA_CLEANUP_DELETE_GRACE_MINUTES`, mặc định `60`): `MediaLinkService.enqueueDeleteOrRetainDetachedMedia(...)` đặt `next_retry_at = now + deleteGraceMinutes`. Các bản ghi outbox cũ có `next_retry_at <= now` vẫn được xử lý bình thường.
- `app.media.cleanup.reconcile-dry-run` (`MEDIA_RECONCILE_DRY_RUN`, mặc định `true`): khi bật, `MediaBucketReconciliationService` chỉ log `[DRY-RUN]` các object ứng viên và trả về `0`, tuyệt đối không gọi `storageProvider.deleteObject(...)`.

---

## 7. Migration

Không cần tạo Flyway migration mới. Bảng `media_files` (`snapshot_protected`), `media_links`, và `media_delete_outbox` (`next_retry_at`, `claim_token`, `locked_until`, `locked_by`, `status`, `retry_count`, `last_error`) từ `V6__add_media_management.sql` đã đáp ứng đầy đủ mà không làm thay đổi hay gián đoạn dữ liệu hiện có.

---

## 8. Kết quả kiểm thử

Các lệnh đã chạy trên backend (`Backend`, Java 21, MariaDB test DB `smartshop_test`):

1. `.\mvnw.cmd test "-Dtest=MediaBucketReconciliationTest,MediaCleanupSafetyGateIntegrationTest,MediaBucketReconciliationIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaLinkServiceIntegrationTest,CartAndCheckoutIntegrationTest"`
   - Kết quả: **35 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)**.
2. `.\mvnw.cmd test "-Dtest=MediaAccessUrlIntegrationTest,MediaPersistenceIntegrationTest,MediaUploadIntegrationTest,MediaServiceCleanupFailSafeTest,MediaValidationServiceTest,CloudflareR2StorageProviderTest,SellerProductMediaIntegrationTest"`
   - Kết quả: **45 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)**.
3. `git diff --check` (sẽ xác nhận lại sau khi hoàn tất tài liệu).

Frontend không thay đổi nên không ảnh hưởng.

---

## 9. Giới hạn và rủi ro còn tồn tại

- Các lỗ hổng orphan ở module ngoài phạm vi task này (`SocialPostService.deletePost` chưa cascade detach `SOCIAL_COMMENT`, `AdminUserService.softDeleteUser` chưa detach `USER_AVATAR`, legacy `StoreService.updateMyStore`) vẫn giữ nguyên cho `MEDIA-CLEANUP-02`.
- Admin Media Storage API & UI chưa được triển khai (thuộc `MEDIA-CLEANUP-03` và `MEDIA-CLEANUP-04`).
- Khi `app.media.r2.public-base-url` chưa được cấu hình, việc ánh xạ URL legacy sang `storageKey` trong `CheckoutService` sẽ không nhận diện URL làm R2 key (fail-safe: không đánh dấu nhầm URL ngoài); trong `Pre-Delete Verification Gate` vẫn có fallback `LIKE '%/<storageKey>'`.

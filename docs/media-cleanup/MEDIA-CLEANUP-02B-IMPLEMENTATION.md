# MEDIA-CLEANUP-02B – STORE LOGO MEDIA SYNCHRONIZATION

> **Task:** `MEDIA-CLEANUP-02B`  
> **Trạng thái:** `AWAITING REVIEW`  
> **Phạm vi:** Đồng bộ `stores.logo_url` với `media_links (STORE, STORE_LOGO)` trong `StoreService.updateMyStore(...)` qua endpoint legacy `PUT /api/v1/seller/stores/me`, giữ nguyên API contract và không ảnh hưởng `STORE_COVER`.

---

## 1. Mục tiêu

Khi seller cập nhật hoặc xóa logo cửa hàng qua endpoint legacy `PUT /api/v1/seller/stores/me` (`StoreService.updateMyStore`), hệ thống phải:
- Khóa bản ghi `Store` bằng `StoreRepository.lockByIdForUpdate(...)`.
- Đồng bộ liên kết `MediaEntityType.STORE` / `MediaPurpose.STORE_LOGO` qua `MediaLinkService`.
- Không tạo outbox/xóa R2 đối với external URL hoặc khi logo không đổi.
- Không ảnh hưởng `MediaPurpose.STORE_COVER`.
- Giữ nguyên API contract (HTTP method, URL, DTO, authorization) và không làm hỏng `updateMyStoreMedia(...)`.

---

## 2. Source đã kiểm tra

- `backend/src/main/java/com/smartshop/modules/store/service/StoreService.java`
- `backend/src/main/java/com/smartshop/modules/store/repository/StoreRepository.java` (đã có sẵn `lockByIdForUpdate(Long id)`, tái sử dụng không tạo trùng)
- `backend/src/main/java/com/smartshop/modules/store/dto/UpdateStoreRequest.java`
- `frontend/src/features/store/api/storeApi.js` (vẫn khai báo cả `/seller/stores/me` và `/seller/stores/me/logo`)
- `backend/src/main/java/com/smartshop/modules/media/service/MediaReferenceSafetyService.java`
- `backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java`
- `backend/src/test/java/com/smartshop/modules/store/SellerStoreLogoIntegrationTest.java`

---

## 3. Những thay đổi đã thực hiện

1. **`StoreService.java`:**
   - Inject `MediaReferenceSafetyService`.
   - Trong `updateMyStore(Long sellerUserId, UpdateStoreRequest request)` (`@Transactional`):
     - Tìm `Store` theo `sellerUserId`, sau đó khóa bi quan bằng `storeRepository.lockByIdForUpdate(existingStore.getId())`.
     - So sánh `oldLogoUrl = trimToNull(store.getLogoUrl())` và `newLogoUrl = trimToNull(request.getLogoUrl())`.
     - Nếu `newLogoUrl` khác `oldLogoUrl`, gọi `synchronizeLegacyStoreLogo(sellerUserId, store, newLogoUrl)`.
2. **`SellerStoreLogoIntegrationTest.java`:**
   - Cấu hình `app.media.r2.public-base-url=https://cdn.smartshop.test` cho test context.
   - Bổ sung integration test `legacyUpdateMyStoreSynchronizesStoreLogoAcrossUnchangedReplaceClearExternalInvalidAndProtectedCases` kiểm tra đầy đủ các tình huống logo không đổi, logo không hợp lệ (sai chủ sở hữu, sai purpose, key không tồn tại), thay logo R2 bằng logo R2 khác, đổi sang external URL, xóa logo với `snapshot_protected = true`, và bảo toàn `STORE_COVER`.

---

## 4. Cách xử lý từng trường hợp logo

- **Trường hợp A – Logo không thay đổi (`Objects.equals(oldLogoUrl, newLogoUrl)`):** Không truy vấn hay mutate `media_links`, `media_files`, hoặc `media_delete_outbox`.
- **Trường hợp B – Thay logo R2 bằng logo R2 khác (`extractStorageKeyIfManagedPublicUrl(newLogoUrl) != null`):**
  - Tìm `MediaFile` theo `storageKey`; kiểm tra tồn tại (`404 MEDIA_NOT_FOUND`), quyền sở hữu (`403 ACCESS_DENIED`), `purpose == STORE_LOGO` (`400 MEDIA_PURPOSE_ENTITY_MISMATCH`), và chưa attach cho entity khác (`409 MEDIA_ALREADY_ATTACHED`) **trước** khi detach logo cũ.
  - Kiểm tra nếu `targetMedia` đã liên kết (`alreadyLinked`): không attach trùng, nhưng vẫn lọc và gọi `mediaLinkService.detachMedia(...)` để gỡ các `STORE_LOGO` links dư thừa khác (`id != targetMedia.getId()`), tuyệt đối không chạm `STORE_COVER`.
  - Nếu chưa liên kết với Store hiện tại: detach các `MediaLink` cũ có `purpose == STORE_LOGO` qua `mediaLinkService.detachMedia(...)` (không chạm `STORE_COVER`), sau đó attach `targetMedia` qua `mediaLinkService.attachMedia(...)`.
- **Trường hợp C – Xóa logo (`newLogoUrl == null`):** Detach `MediaLink (STORE, STORE_LOGO)` cũ qua `mediaLinkService.detachMedia(...)` và đặt `store.setLogoUrl(null)`.
- **Trường hợp D – Logo là external URL (`extractStorageKeyIfManagedPublicUrl(newLogoUrl) == null`):** Detach `MediaLink (STORE, STORE_LOGO)` cũ (nếu có), lưu external URL vào `stores.logo_url`, tuyệt đối không tạo `media_links` giả hay đưa external URL vào `media_delete_outbox`.
- **Trường hợp E – Logo mới không hợp lệ:** Từ chối trước khi detach logo cũ; toàn bộ `@Transactional` rollback giữ nguyên `stores.logo_url` và `media_links` cũ.

---

## 5. Locking và Transaction

Thứ tự khóa thực tế trong `StoreService.updateMyStore` (`@Transactional`) → `synchronizeLegacyStoreLogo`:
1. Khóa bản ghi `Store`: `storeRepository.lockByIdForUpdate(storeId)` (`SELECT * FROM stores WHERE id = :id FOR UPDATE`).
2. Kiểm tra `targetMedia` (nếu là managed R2 URL): đọc `MediaFile`, xác thực quyền sở hữu, `purpose == STORE_LOGO`, và `existsByMediaId`.
3. Gọi `mediaLinkService.detachMedia(...)` (bên trong khóa lại `stores` cùng transaction, sau đó khóa các `media_files` **cũ** theo `id ASC FOR UPDATE`).
4. Gọi `mediaLinkService.attachMedia(...)` (bên trong khóa lại `stores` cùng transaction, sau đó khóa `media_files` **mới** theo `id ASC FOR UPDATE`).

**Đánh giá khả năng deadlock:**
- Bước 3 (`detachMedia`) và Bước 4 (`attachMedia`) khóa `media_files` cũ và `media_files` mới thành **hai bước tách biệt** (không gộp chung một lần `ORDER BY id ASC` cho cả cũ và mới).
- Tuy nhiên, **không xảy ra deadlock** giữa `updateMyStore`, `updateMyStoreMedia`, và các thao tác `MediaLinkService` trên `STORE` vì:
  1. Mọi luồng cập nhật media của Store đều phải lấy khóa bi quan `stores` (`lockByIdForUpdate(storeId)`) **đầu tiên** trước khi khóa bất kỳ `media_files` nào, nên các request đồng thời trên cùng một Store được tuần tự hóa hoàn toàn tại `stores`.
  2. Các Store khác nhau sở hữu các `MediaFile` tách biệt (ràng buộc `owner` + `MEDIA_ALREADY_ATTACHED`), nên không có hai Store cùng khóa chéo cặp `media_files`.

---

## 6. Kết quả kiểm thử

Lệnh đã chạy:
`.\mvnw.cmd test "-Dtest=SellerStoreLogoIntegrationTest,StoreAndSellerIntegrationTest,PublicStorefrontIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupSafetyGateIntegrationTest"`

- Kết quả: **51 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)**.
- `git diff --check`: xác nhận sau khi hoàn tất tài liệu.

---

## 7. Giới hạn và vấn đề còn tồn tại

- `AdminUserService.softDeleteUser` (`MEDIA-CLEANUP-02C`) chưa nằm trong phạm vi task này.
- Nếu `app.media.r2.public-base-url` chưa được cấu hình (chuỗi rỗng), `extractStorageKeyIfManagedPublicUrl` trả về `null` (fail-safe: coi URL là external URL, không tạo liên kết giả và vẫn detach link R2 cũ nếu có).

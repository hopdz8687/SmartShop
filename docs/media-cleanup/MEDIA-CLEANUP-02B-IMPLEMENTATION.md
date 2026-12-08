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
  - Detach các `MediaLink` cũ có `purpose == STORE_LOGO` qua `mediaLinkService.detachMedia(...)` (không chạm `STORE_COVER`).
  - Attach `targetMedia` qua `mediaLinkService.attachMedia(...)`.
- **Trường hợp C – Xóa logo (`newLogoUrl == null`):** Detach `MediaLink (STORE, STORE_LOGO)` cũ qua `mediaLinkService.detachMedia(...)` và đặt `store.setLogoUrl(null)`.
- **Trường hợp D – Logo là external URL (`extractStorageKeyIfManagedPublicUrl(newLogoUrl) == null`):** Detach `MediaLink (STORE, STORE_LOGO)` cũ (nếu có), lưu external URL vào `stores.logo_url`, tuyệt đối không tạo `media_links` giả hay đưa external URL vào `media_delete_outbox`.
- **Trường hợp E – Logo mới không hợp lệ:** Từ chối trước khi detach logo cũ; toàn bộ `@Transactional` rollback giữ nguyên `stores.logo_url` và `media_links` cũ.

---

## 5. Locking và Transaction

Thứ tự khóa trong cả `StoreService.updateMyStore` và `StoreService.updateMyStoreMedia`:
1. `stores`: `storeRepository.lockByIdForUpdate(storeId)` (`SELECT * FROM stores WHERE id = :id FOR UPDATE`).
2. `media_files`: khóa theo `id ASC FOR UPDATE` bên trong `MediaLinkService.detachMedia` / `attachMedia`.

Hai endpoint dùng chung hoàn toàn một thứ tự khóa (`stores` → `media_files`), ngăn chặn deadlock và race condition cập nhật chéo giữa `PUT /api/v1/seller/stores/me` và `PUT /api/v1/seller/stores/me/logo`.

---

## 6. Kết quả kiểm thử

Lệnh đã chạy:
`.\mvnw.cmd test "-Dtest=SellerStoreLogoIntegrationTest,StoreAndSellerIntegrationTest,PublicStorefrontIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupSafetyGateIntegrationTest"`

- Kết quả: **49 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)**.
- `git diff --check`: xác nhận sau khi hoàn tất tài liệu.

---

## 7. Giới hạn và vấn đề còn tồn tại

- `AdminUserService.softDeleteUser` (`MEDIA-CLEANUP-02C`) chưa nằm trong phạm vi task này.
- Nếu `app.media.r2.public-base-url` chưa được cấu hình (chuỗi rỗng), `extractStorageKeyIfManagedPublicUrl` trả về `null` (fail-safe: coi URL là external URL, không tạo liên kết giả và vẫn detach link R2 cũ nếu có).

# MEDIA-CLEANUP-02D – FINAL VERIFICATION

> **Task:** `MEDIA-CLEANUP-02D` (Audit-Only Final Verification)  
> **Trạng thái:** `PASSED WITH FOLLOW-UP` – `AWAITING PO REVIEW`  
> **Phạm vi:** Kiểm định tổng thể các thay đổi từ `MEDIA-CLEANUP-01`, `02A`, `02B`, `02C` trên branch `main`; không sửa code, SQL, frontend, cấu hình hay test.

---

## 1. Executive Summary

Sau khi đối chiếu trực tiếp source code hiện tại trên branch `main` và kết quả kiểm thử tích hợp của các giai đoạn `MEDIA-CLEANUP-01`, `02A`, `02B`, `02C`:
- **Không phát hiện lỗ hổng mức `CRITICAL` hoặc `HIGH`** có thể gây xóa nhầm object trên Cloudflare R2, mất snapshot đơn hàng, rò rỉ orphan tại 3 luồng đã xử lý (`SocialPostService.deletePost`, `StoreService.updateMyStore`, `AdminUserService.softDeleteUser`), hoặc deadlock AB-BA.
- **Các cơ chế bảo vệ cốt lõi hoạt động đồng bộ:** `snapshot_protected`, `Pre-Delete Verification Gate` (fail-closed), `deleteGraceMinutes = 60`, `reconcileDryRun = true` mặc định, và kiểm tra chéo 6 bảng/cột legacy đều được xác minh trong code.
- **Kết luận:** `PASSED WITH FOLLOW-UP` — có **2 finding mức `LOW`** và **2 ghi chú `INFO`** (thiếu multi-threaded concurrency test riêng cho `StoreService`, phụ thuộc `public-base-url` cho legacy `ProductImage` lúc checkout, và chưa chạy toàn bộ `./mvnw.cmd test` toàn repo), không chặn việc chuyển sang `MEDIA-CLEANUP-03`.

---

## 2. Scope & Methodology

- **Phương pháp:** Đối chiếu trực tiếp source code trên branch `main` (`CheckoutService`, `MediaLinkService`, `MediaDeleteOutboxService`, `MediaReferenceSafetyService`, `MediaBucketReconciliationService`, `MediaCleanupProperties`, `SocialPostService`, `SocialCommentRepository`, `StoreService`, `StoreRepository`, `AdminUserService`, `UserService`), đối chiếu các file integration tests và bộ tài liệu `docs/media-cleanup/*` + `docs/10-Progress-Log3.md`.
- **Phân biệt bằng chứng:** Tài liệu tách bạch rõ hạng mục đã xác minh từ source code, hạng mục đã được integration test bao phủ, và khoảng trống chưa có test.

---

## 3. MEDIA-CLEANUP-01 Verification

- **Checkout snapshot protection (`CheckoutService.java`):**
  - *Đã xác minh từ source:* `prepareCheckout` lưu `productImageMediaId` khi lấy ảnh từ `MediaLink`; `checkout(...)` gọi `protectOrderItemSnapshotMedia(prepared.allLines())` trong cùng `@Transactional`, khóa `MediaFile` theo `id ASC FOR UPDATE` (`findAllByIdInForUpdateOrderByIdAsc`) và chỉ đặt `snapshotProtected = true` cho media thực sự nằm trong `OrderItem.productImage` (bỏ qua URL ngoài).
- **Pre-Delete Verification Gate (`MediaDeleteOutboxService.java` + `MediaReferenceSafetyService.java`):**
  - *Đã xác minh từ source:* `claimTaskFailClosed` khóa `MediaFile` bằng `findAllByIdInForUpdateOrderByIdAsc` rồi gọi `verifyBeforePhysicalDelete`, kiểm tra đủ: `media_links`, `snapshot_protected`, `order_items.product_image`, `product_images.image_url`, `users.avatar_url`, `stores.logo_url`, `stores.cover_url`, `return_requests.evidence_urls`. Lỗi DB ném `RuntimeException` → rollback transaction, trả `null` (fail-closed), không gọi `deleteObject`.
- **Grace Period (`MediaCleanupProperties.java`, `MediaLinkService.java`):**
  - *Đã xác minh từ source:* `deleteGraceMinutes = 60` mặc định; `enqueueDeleteOrRetainDetachedMedia` đặt `next_retry_at = now + deleteGraceMinutes`. `attachMedia` cho phép khôi phục `PENDING_DELETE` chỉ khi outbox còn `PENDING` và `next_retry_at > now`, đồng thời gọi `deletePendingByMediaId` trong cùng transaction.
- **Reconciliation (`MediaBucketReconciliationService.java`):**
  - *Đã xác minh từ source:* `reconcileDryRun = true` mặc định (chỉ log `[DRY-RUN]`, trả `0`, không gọi `deleteObject`). Khi chạy thật, bảo vệ `ATTACHED`, `RETAINED`, `PENDING_ATTACH`, `UPLOADING` còn hạn (`expiresAt > now`), `snapshot_protected = true`, và mọi key còn tham chiếu trong 6 cột legacy. Lỗi DB hoặc thiếu `MediaReferenceSafetyService` sẽ abort fail-closed.

---

## 4. MEDIA-CLEANUP-02A Verification (Social Comment)

- *Đã xác minh từ source:* `SocialPostService.deletePost` khóa `SocialPost` (`lockByIdForUpdate`), khóa toàn bộ comment/reply qua `SocialCommentRepository.lockIdsByPostIdOrderByIdAsc(postId)` (`SELECT id FROM social_comments WHERE post_id = :postId ORDER BY id ASC FOR UPDATE`), gọi `mediaLinkService.detachAllMediaForCascadeCleanup` cho `SOCIAL_POST` và `SOCIAL_COMMENT` trước khi đặt `post.status = DELETED`.
- *Bảo toàn dữ liệu:* Không xóa `SocialComment`, reply, `SocialReport`, hay `SocialModerationLog`.
- *Thứ tự khóa:* `social_posts` → `social_comments (id ASC)` → `media_files (id ASC)`, đồng nhất với `SocialCommentService.deleteComment`.

---

## 5. MEDIA-CLEANUP-02B Verification (Store Logo)

- *Đã xác minh từ source:* `StoreService.updateMyStore` khóa `Store` bằng `storeRepository.lockByIdForUpdate(existingStore.getId())` và gọi `synchronizeLegacyStoreLogo(...)`:
  - Giữ nguyên URL → no-op.
  - Đổi sang managed R2 URL khác → validate tồn tại, owner, `STORE_LOGO`, `existsByMediaId` trước khi detach link cũ và attach link mới.
  - Đã `alreadyLinked` → không attach trùng, nhưng vẫn detach các `STORE_LOGO` links dư thừa khác (`id != targetMedia.getId()`).
  - Xóa logo hoặc đổi sang external URL → detach `STORE_LOGO` cũ, không tạo link giả hay outbox cho URL ngoài.
  - Không chạm `STORE_COVER`; giữ nguyên API contract.

---

## 6. MEDIA-CLEANUP-02C Verification (User Avatar)

- *Đã xác minh từ source:* `AdminUserService.softDeleteUser` giữ nguyên `@PreAuthorize("hasRole('ADMIN')")`, cấm tự xóa, khóa `User` (`lockByIdForUpdate`), kiểm tra `deletedAt == null`, kiểm tra `ensureNotLastActiveAdmin` (`lockActiveAdminIds`), sau đó gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(user.getId()))`, đặt `user.setAvatarUrl(null)`, giữ nguyên email anonymization, `status = INACTIVE`, `deletedAt`, `tokenVersion++`.
- *Thứ tự khóa:* `users` → `active admins` → `media_files (id ASC)`, đồng nhất với `UserService.updateAvatar` (`users` → `media_files`).

---

## 7. Cross-module Integration Review

1. **Multi-reference / Shared Media:** `MediaLinkService.enqueueDeleteOrRetainDetachedMedia` kiểm tra `mediaLinkRepository.existsByMediaId(mediaId)` trước khi chuyển `PENDING_DELETE`; nếu còn bất kỳ `MediaLink` nào khác, giữ `ATTACHED`.
2. **Re-attach khi đã có outbox:** `MediaLinkService.attachMedia` chỉ cho phép khôi phục khi outbox ở trạng thái `PENDING` và còn hạn grace (`next_retry_at > now`), và xóa outbox `PENDING` trong cùng transaction (`FOR UPDATE` trên `MediaFile`). Nếu worker đã claim (`PROCESSING`), `attachMedia` từ chối (`MEDIA_INVALID_STATUS`).
3. **Snapshot-protected:** Được bảo vệ ở 3 tầng: `MediaLinkService` (chuyển `RETAINED`), `MediaDeleteOutboxService` (`verifyBeforePhysicalDelete` chuyển `RETAINED` + đóng outbox), và `MediaBucketReconciliationService` (`PROTECTED_STATUSES` + `findSnapshotProtectedStorageKeys`).
4. **Legacy URL references:** Cả `MediaDeleteOutboxService` và `MediaBucketReconciliationService` đều kiểm tra đủ 6 cột: `order_items.product_image`, `product_images.image_url`, `stores.logo_url`, `stores.cover_url`, `users.avatar_url`, `return_requests.evidence_urls`.
5. **Transaction rollback:** Tất cả 4 luồng (`CheckoutService`, `SocialPostService.deletePost`, `StoreService.updateMyStore`, `AdminUserService.softDeleteUser`) đều bọc `@Transactional` trên toàn bộ nghiệp vụ + Media Lifecycle DB mutations.

---

## 8. Test Coverage Matrix

*Ghi chú: Các kết quả pass dưới đây được ghi nhận từ các lượt chạy test thực tế ở các task `01`, `02A`, `02B`, `02C` (không chạy lại thêm trong task audit `02D`).*

| Hạng mục | Có test | Nội dung được test | Khoảng trống |
|---|---|---|---|
| Checkout snapshot protection | Có | `MediaCleanupSafetyGateIntegrationTest` (35/35 cùng nhóm): mark `snapshot_protected` đúng ảnh snapshot, bỏ qua ảnh phụ và URL ngoài, retain khi seller detach | Chưa test multi-thread concurrent checkout trên cùng 1 product |
| MediaLink attach/detach & Grace Period | Có | `MediaLinkServiceIntegrationTest`, `MediaCleanupSafetyGateIntegrationTest`: grace period 60m, re-attach hủy outbox, hết hạn mới xóa | Đã bao phủ đầy đủ |
| Pre-Delete Safety Gate | Có | `MediaCleanupSafetyGateIntegrationTest`, `MediaCleanupAndOutboxIntegrationTest`: chặn xóa khi còn `media_links`, legacy URL, `order_items.product_image`, fail-closed khi lỗi DB, fencing `claim_token` | Đã bao phủ đầy đủ |
| Reconciliation | Có | `MediaBucketReconciliationTest`, `MediaBucketReconciliationIntegrationTest`, `MediaCleanupSafetyGateIntegrationTest`: `dry-run`, legacy URL ngoài `media_files`, `UPLOADING` còn hạn, abort khi lỗi R2/DB | Đã bao phủ đầy đủ |
| Social Post/Comment cleanup | Có | `SocialUpgradeFoundationIntegrationTest` (36/36 cùng nhóm Social): đa tác giả, nested reply depth 0..2, không media, `snapshot_protected`, shared media, rollback | Chưa có multi-thread test `deletePost` vs `createComment` |
| Store Logo synchronization | Có | `SellerStoreLogoIntegrationTest` (51/51 cùng nhóm Store): thay R2, xóa logo, không đổi, external URL, stale links, invalid status rollback, bảo toàn `STORE_COVER` | Chưa có multi-thread concurrency test `updateMyStore` vs `updateMyStoreLogo` |
| User Avatar cleanup | Có | `AdminUserIntegrationTest` (26/26 cùng nhóm User/Media): R2 avatar + grace period, `snapshot_protected`, external/Google avatar, không avatar, bảo toàn `SOCIAL_POST`, rollback, regression | Chưa chạy toàn bộ `./mvnw.cmd test` toàn repo |

---

## 9. Findings & Risk Assessment

| ID | Mức độ | File & Vị trí | Tình huống & Ảnh hưởng | Bằng chứng | Hướng xử lý & Cần task riêng? |
|---|---|---|---|---|---|
| `F-01` | `LOW` | `SellerStoreLogoIntegrationTest.java`, `SocialUpgradeFoundationIntegrationTest.java` | Chưa có multi-threaded `ExecutorService` integration test cho `updateMyStore` vs `updateMyStoreLogo` và `deletePost` vs `createComment`; mới xác minh qua kiểm tra source locking order. | Kiểm tra source `StoreService.java`, `SocialPostService.java` và danh sách test. | Có thể bổ sung concurrency test ở `MEDIA-CLEANUP-05`; không chặn `03`. |
| `F-02` | `LOW` | `CheckoutService.java` (`protectOrderItemSnapshotMedia`) | Nếu `app.media.r2.public-base-url` bị để trống, URL lấy từ legacy `product_images.image_url` không map được sang `MediaFile` lúc checkout; tuy nhiên vẫn được `Pre-Delete Verification Gate` chặn xóa qua `order_items.product_image`. | `CheckoutService.java`, `MediaReferenceSafetyService.java`. | Đảm bảo cấu hình `R2_PUBLIC_BASE_URL` khi bật R2; không cần task sửa code gấp. |
| `F-03` | `INFO` | Toàn bộ backend (`backend/`) | Chưa chạy lại toàn bộ `./mvnw.cmd test` (không lọc `-Dtest`) cho các module không liên quan trực tiếp (ví dụ VNPay, AI, Voucher). | Log chạy test của `01`, `02A`, `02B`, `02C`. | Khuyến nghị chạy full regression suite trước release (`MEDIA-CLEANUP-05`). |
| `F-04` | `INFO` | `ProductService.deleteProduct`, `ChatService.deleteMessageForMe` | Vẫn giữ nguyên theo thiết kế hiện tại (soft-delete sản phẩm và ẩn tin nhắn 1 phía chưa giải phóng media cho tới khi xóa hội thoại 2 phía). | Tài liệu `MEDIA-CLEANUP-ARCHITECTURE.md`. | Giữ nguyên hoặc tách backlog riêng nếu PO yêu cầu. |

---

## 10. Recommended Follow-up Tasks

1. **Tiến hành theo lộ trình:** Tiếp tục `MEDIA-CLEANUP-03` (Backend Admin Media Storage API) và `MEDIA-CLEANUP-04` (Frontend Admin Media Storage UI).
2. **Kiểm thử trước production (`MEDIA-CLEANUP-05`):** Chạy full backend test suite (`./mvnw.cmd test`), bổ sung multi-threaded test cho Store/Social nếu cần, và chạy `reconcile-dry-run` đối soát trên môi trường thật trước khi tắt cờ `dry-run`.

---

## 11. Final Verdict

- **Verdict:** `PASSED WITH FOLLOW-UP`
- **Status:** `AWAITING PO REVIEW`

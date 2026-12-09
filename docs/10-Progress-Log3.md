# SmartShop Progress Log 3

## 2026-12-08 – TASK MEDIA-CLEANUP-01 – SNAPSHOT PROTECTION & PRE-DELETE SAFETY GATE

- **Trạng thái:** `MEDIA-CLEANUP-01 – Awaiting Review`
- **Tóm tắt công việc đã làm:**
  - Bổ sung bảo vệ snapshot đơn hàng trong `CheckoutService.checkout(...)`: chỉ khóa và đặt `snapshot_protected = true` cho `MediaFile` thực sự được sao chép vào `order_items.product_image` (bỏ qua URL bên ngoài).
  - Triển khai `MediaReferenceSafetyService` và tích hợp Pre-Delete Verification Gate vào `MediaDeleteOutboxService.claimTaskFailClosed(...)` (khóa `MediaFile` `FOR UPDATE`, kiểm tra lại `media_links`, `snapshot_protected`, `order_items.product_image`, `product_images.image_url`, `users.avatar_url`, `stores.logo_url`, `stores.cover_url`, `return_requests.evidence_urls`, fail-closed khi lỗi DB).
  - Bổ sung `deleteGraceMinutes` (mặc định `60` phút) trong `MediaCleanupProperties` + `MediaLinkService`, hỗ trợ khôi phục an toàn media `PENDING_DELETE` còn trong grace period khi `attachMedia(...)`.
  - Gia cố `MediaBucketReconciliationService`: bảo vệ `UPLOADING` còn hạn, `snapshot_protected = true`, đối chiếu bảng URL legacy, và bật `reconcileDryRun = true` mặc định.
  - Bổ sung `MediaCleanupSafetyGateIntegrationTest` và cập nhật `MediaBucketReconciliationTest`, `MediaBucketReconciliationIntegrationTest`.
- **Tài liệu:** [MEDIA-CLEANUP-01-IMPLEMENTATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-01-IMPLEMENTATION.md)
- **Kiểm thử:**
  - Nhóm test media + checkout chính: `35/35` pass (`BUILD SUCCESS`).
  - Nhóm test media bổ sung + seller product media: `45/45` pass (`BUILD SUCCESS`).

## 2026-12-08 – TASK MEDIA-CLEANUP-02 – AUDIT ORPHAN MEDIA GAPS

- **Trạng thái:** `Audit Completed – Awaiting Review`
- **Tóm tắt công việc đã làm:**
  - Kiểm toán `SocialPostService.deletePost`, `SocialCommentRepository`, `SocialCommentService.deleteComment`, `SocialModerationService`: xác nhận `deletePost` đang bỏ sót `SOCIAL_COMMENT`, đề xuất khóa `social_comments` theo `post_id` (`ORDER BY id ASC FOR UPDATE`) và gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_COMMENT, commentIds)` trước khi đánh dấu `DELETED`.
  - Kiểm toán `StoreService.updateMyStore` và `updateMyStoreMedia`: xác nhận `updateMyStore` thiếu `lockByIdForUpdate` và không detach `media_links (STORE_LOGO)` khi sửa/xóa `logoUrl`, đề xuất đồng bộ an toàn giữ nguyên API contract.
  - Kiểm toán `AdminUserService.softDeleteUser` và `UserService.updateAvatar`: xác nhận chưa có API khôi phục hay retention/hard-delete job cho User; đề xuất 3 phương án cho `USER_AVATAR` để PO phê duyệt.
- **Tài liệu:** [MEDIA-CLEANUP-02-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-02-AUDIT.md)
- **Phạm vi:** Audit-only, không sửa source code, migration, dependency và không commit/push.

## 2026-12-08 – TASK MEDIA-CLEANUP-02A – SOCIAL COMMENT MEDIA CASCADE CLEANUP

- **Trạng thái:** `AWAITING REVIEW`
- **Tóm tắt công việc đã làm:**
  - Bổ sung `SocialCommentRepository.lockIdsByPostIdOrderByIdAsc(postId)` để khóa toàn bộ comment và reply lồng nhau thuộc bài viết theo thứ tự `id ASC`.
  - Cập nhật `SocialPostService.deletePost`: thực hiện khóa `SocialPost` → `SocialComment` (`id ASC`) → gọi `mediaLinkService.detachAllMediaForCascadeCleanup` cho `SOCIAL_POST` và `SOCIAL_COMMENT` trước khi chuyển trạng thái `DELETED`.
  - Giữ nguyên bản ghi `SocialComment`, reply, report và moderation log.
  - Bổ sung integration tests trong `SocialUpgradeFoundationIntegrationTest` (đa tác giả, nested reply, comment không media, `snapshot_protected`, shared media, rollback).
- **Tài liệu:** [MEDIA-CLEANUP-02A-IMPLEMENTATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-02A-IMPLEMENTATION.md)
- **Kiểm thử:** `SocialUpgradeFoundationIntegrationTest, SocialPostIntegrationTest, SocialPostMediaIntegrationTest, SocialCommentIntegrationTest, SocialModerationIntegrationTest` — **36/36 pass (`BUILD SUCCESS`)**.

## 2026-12-08 – TASK MEDIA-CLEANUP-02B – STORE LOGO MEDIA SYNCHRONIZATION

- **Trạng thái:** `AWAITING REVIEW`
- **Tóm tắt công việc đã làm:**
  - Cập nhật `StoreService.updateMyStore` để khóa `Store` bằng `StoreRepository.lockByIdForUpdate(...)` và đồng bộ `stores.logo_url` với `media_links (STORE, STORE_LOGO)` qua `MediaLinkService` + `MediaReferenceSafetyService`.
  - Hỗ trợ đầy đủ các trường hợp: giữ nguyên logo, thay logo R2 mới, xóa logo, chuyển sang external URL (không tạo link giả / không đưa vào outbox), từ chối & rollback khi media mới không hợp lệ, và bảo toàn `STORE_COVER`.
  - Bổ sung integration tests trong `SellerStoreLogoIntegrationTest`.
- **Tài liệu:** [MEDIA-CLEANUP-02B-IMPLEMENTATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-02B-IMPLEMENTATION.md)
- **Kiểm thử:** `SellerStoreLogoIntegrationTest, StoreAndSellerIntegrationTest, PublicStorefrontIntegrationTest, MediaLinkServiceIntegrationTest, MediaCleanupSafetyGateIntegrationTest` — **49/49 pass (`BUILD SUCCESS`)**.

## 2026-12-08 – FOLLOW-UP REVIEW – MEDIA-CLEANUP-02B

- **Trạng thái:** `AWAITING REVIEW`
- **Tóm tắt công việc đã làm:**
  - Cập nhật `StoreService.synchronizeLegacyStoreLogo` tại nhánh `alreadyLinked`: không attach trùng `targetMedia`, nhưng vẫn tìm và detach các `STORE_LOGO` links dư thừa khác (`id != targetMedia.getId()`) qua `MediaLinkService.detachMedia(...)`, bảo toàn `STORE_COVER`.
  - Bổ sung 2 integration tests trong `SellerStoreLogoIntegrationTest`: tái hiện 2 `STORE_LOGO` links và detach link cũ dư thừa; kiểm tra từ chối trạng thái `UPLOADING` không hợp lệ và rollback giữ nguyên logo cũ.
  - Cập nhật mục Locking & Transaction trong [MEDIA-CLEANUP-02B-IMPLEMENTATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-02B-IMPLEMENTATION.md) phản ánh đúng 2 bước khóa tách biệt (`detachMedia` rồi `attachMedia`) và đánh giá an toàn deadlock qua khóa `stores` đầu tiên.
- **Kiểm thử:** `SellerStoreLogoIntegrationTest, StoreAndSellerIntegrationTest, PublicStorefrontIntegrationTest, MediaLinkServiceIntegrationTest, MediaCleanupSafetyGateIntegrationTest` — **51/51 pass (`BUILD SUCCESS`)**.

## 2026-12-08 – TASK MEDIA-CLEANUP-02C – USER AVATAR CLEANUP AUDIT

- **Trạng thái:** `AUDIT COMPLETE – AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Kiểm toán `AdminUserController`, `AdminUserService.softDeleteUser`, `UserService.updateAvatar`, `GoogleAuthService`, và `MediaLinkService` cho luồng `USER_AVATAR`.
  - Xác nhận phương án triển khai theo quyết định PO: trong `AdminUserService.softDeleteUser` (đã lock `User` bằng `lockByIdForUpdate`), gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(user.getId()))` và đặt `user.setAvatarUrl(null)`, giữ nguyên email anonymization, `tokenVersion`, `deleted_at` và các media entity khác.
  - Lập kế hoạch kiểm thử 7 kịch bản tích hợp cho `AdminUserIntegrationTest`.
- **Tài liệu:** [MEDIA-CLEANUP-02C-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-02C-AUDIT.md)
- **Phạm vi:** Audit-only, không sửa source code, migration, dependency và không commit/push.

## 2026-12-08 – TASK MEDIA-CLEANUP-02C – USER AVATAR CLEANUP IMPLEMENTATION

- **Trạng thái:** `AWAITING REVIEW`
- **Tóm tắt công việc đã làm:**
  - Cập nhật `AdminUserService.softDeleteUser(...)`: gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(user.getId()))` và `user.setAvatarUrl(null)` trong cùng `@Transactional` sau khi khóa `User` và kiểm tra `ensureNotLastActiveAdmin(...)`.
  - Bổ sung integration tests trong `AdminUserIntegrationTest` cho R2 avatar (grace period 60 phút), `snapshot_protected` (`RETAINED`), external/Google avatar URL, user không avatar, bảo toàn `SOCIAL_POST` media, rollback khi cascade detach lỗi, và regression.
- **Tài liệu:** [MEDIA-CLEANUP-02C-IMPLEMENTATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-02C-IMPLEMENTATION.md)
- **Kiểm thử:** `AdminUserIntegrationTest, MediaLinkServiceIntegrationTest, MediaCleanupSafetyGateIntegrationTest` — **26/26 pass (`BUILD SUCCESS`)** (`AdminUserIntegrationTest`: 9/9).

## 2026-12-08 – TASK MEDIA-CLEANUP-02D – FINAL VERIFICATION

- **Trạng thái:** `PASSED WITH FOLLOW-UP` – `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Kiểm định tổng thể toàn bộ source code và test coverage của `MEDIA-CLEANUP-01`, `02A`, `02B`, `02C` trên branch `main`.
  - Xác nhận không có finding mức `CRITICAL` hay `HIGH`; các cơ chế `snapshot_protected`, `Pre-Delete Verification Gate` (fail-closed), `deleteGraceMinutes = 60`, `reconcileDryRun = true`, cascade detach `SOCIAL_COMMENT`, đồng bộ `STORE_LOGO`, và dọn `USER_AVATAR` tích hợp nhất quán, không phát hiện chu trình deadlock.
  - Ghi nhận 2 finding `LOW` (thiếu multi-thread test riêng cho Store/Social; phụ thuộc `public-base-url` với legacy `ProductImage`) và 2 ghi chú `INFO` (chưa chạy full `./mvnw.cmd test` toàn repo).
- **Tài liệu:** [MEDIA-CLEANUP-02D-FINAL-VERIFICATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-02D-FINAL-VERIFICATION.md)
- **Phạm vi:** Audit-only, không sửa code, SQL, frontend, cấu hình hay test; không commit/push.

## 2026-12-08 – TASK MEDIA-CLEANUP-03A – ADMIN MEDIA STORAGE API AUDIT & DESIGN

- **Trạng thái:** `READY WITH PO DECISIONS` – `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Kiểm toán cấu trúc `MediaFile`, `MediaLink`, `MediaDeleteOutbox`, các enum, indexes tại `V6__add_media_management.sql`, và chuẩn Admin API (`SecurityConfig`, `AdminUserController`, `AdminPaymentController`, `AdminSocialModerationController`, `ApiResponse`).
  - Thiết kế API contract cho `/api/v1/admin/media` (`stats`, `media`, `detail`, `outbox`, `retry`, và đánh giá `cleanup/run`), DTOs, `AdminMediaService`, bảo mật ẩn dữ liệu nhạy cảm (`uploadToken`, `claimToken`, signed URL của `PRIVATE`), và Test Matrix.
  - Liệt kê 3 quyết định cần PO phê duyệt (`cleanup/run` ở v1, SLF4J audit vs DB table, và `reconcile/dry-run`).
- **Tài liệu:** [MEDIA-CLEANUP-03A-ADMIN-API-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-03A-ADMIN-API-AUDIT.md)
- **Phạm vi:** Audit & Design only; không sửa Java, SQL, frontend, cấu hình hay test; không commit/push.

## 2026-12-08 – FOLLOW-UP REVIEW – MEDIA-CLEANUP-03A

- **Trạng thái:** `READY FOR IMPLEMENTATION` – `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Chốt phạm vi `MEDIA-CLEANUP-03` v1 còn đúng **5 endpoints** (`stats`, `media`, `media/{mediaId}`, `outbox`, `outbox/{outboxId}/retry`); loại `cleanup/run` và `reconcile/dry-run` sang giai đoạn sau.
  - Thiết kế lại luồng `retryOutbox` an toàn: khóa `media_delete_outbox` (`FOR UPDATE`) → kiểm tra `status == FAILED` trong transaction → khóa `media_files` (`ORDER BY id ASC FOR UPDATE`) → chạy `MediaReferenceSafetyService.verifyBeforePhysicalDelete`, xử lý rõ `409 OUTBOX_INVALID_STATUS`, `409 MEDIA_STILL_REFERENCED` (không mutate `lastError` trước khi rollback), `DONE` cho `REATTACHED_ACTIVE`/`RETAIN_SNAPSHOT`, và fail-closed khi DB lỗi.
  - Cập nhật toàn bộ PO decisions đã chốt (reset `retryCount = 0` khi thành công, structured SLF4J audit log, chưa tạo bảng audit log DB) và bổ sung Test Matrix cho concurrent retry và rollback.
- **Tài liệu:** [MEDIA-CLEANUP-03A-ADMIN-API-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-03A-ADMIN-API-AUDIT.md)
- **Phạm vi:** Documentation-only; không sửa Java, SQL, frontend, cấu hình hay test; không commit/push.

## 2026-12-08 – FOLLOW-UP 2 – MEDIA-CLEANUP-03A – LOCK ORDER & AUDIT COMMIT REVIEW

- **Trạng thái:** `READY FOR IMPLEMENTATION` – `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Đối chiếu lock order thực tế giữa `MediaLinkService.attachMedia`/`detachMedia` (`media_files -> media_delete_outbox` qua `uk_media_outbox_media`) và `MediaDeleteOutboxService.claimTaskFailClosed` (`media_delete_outbox -> media_files`).
  - Chuẩn hóa thiết kế `AdminMediaService.retryOutbox` sang thứ tự khóa `media_files -> media_delete_outbox` (non-locking read `mediaId` → `findAllByIdInForUpdateOrderByIdAsc` → `lockByIdForUpdate` + re-check `status == FAILED`), và bổ sung concurrency test vào Test Matrix.
  - Cập nhật thiết kế Audit Log: chỉ phát `outcome=REQUEUED`/`CANCELLED_*` qua `TransactionSynchronization.afterCommit()`, tách biệt với log `REJECTED` và `ERROR_ROLLED_BACK`.
- **Tài liệu:** [MEDIA-CLEANUP-03A-ADMIN-API-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup/MEDIA-CLEANUP-03A-ADMIN-API-AUDIT.md)
- **Phạm vi:** Documentation-only; không sửa Java, SQL, frontend, cấu hình hay test; không commit/push.

## 2026-12-08 – TASK MEDIA-CLEANUP-03.1 – ADMIN MEDIA REPOSITORIES & DTOs

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Bổ sung aggregate/filter/detail/lock/conditional-requeue queries trên `MediaFileRepository`, `MediaDeleteOutboxRepository`, `MediaLinkRepository` (tránh N+1 bằng `@EntityGraph` + `JOIN FETCH`, không tạo migration mới).
  - Tạo 5 nhóm DTO records trong `com.smartshop.modules.media.dto` (`AdminMediaStatsResponse`, `AdminMediaItemResponse`, `AdminMediaDetailResponse`, `AdminMediaOutboxItemResponse`, `AdminMediaOutboxRetryResponse`), ẩn hoàn toàn `uploadToken`, `claimToken`, credentials R2 và signed URL.
  - Bổ sung `AdminMediaRepositoryIntegrationTest` kiểm chứng SQL thực tế trên MariaDB.
- **Tài liệu:** [MEDIA-CLEANUP-03.1-IMPLEMENTATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup-03-1/MEDIA-CLEANUP-03.1-IMPLEMENTATION.md)
- **Kiểm thử:** `AdminMediaRepositoryIntegrationTest, MediaPersistenceIntegrationTest, MediaCleanupAndOutboxIntegrationTest` — **10/10 pass (`BUILD SUCCESS`)**.

## 2026-12-08 – TASK MEDIA-CLEANUP-03.2 – ADMIN MEDIA SERVICE

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Tạo `AdminMediaService` (`getStats`, `listMedia`, `getMediaDetail`, `listOutbox`, `retryOutbox`) tuân thủ đúng thiết kế `03A` và tái sử dụng Repositories + DTOs từ `03.1` + `MediaReferenceSafetyService`.
  - Áp dụng thứ tự khóa `media_files -> media_delete_outbox` trong `retryOutbox`, xử lý đủ 4 outcome của `Pre-Delete Verification Gate`, reset `retryCount = 0` khi `REQUEUED`, fail-closed khi lỗi DB, và phát structured SLF4J audit log thành công chỉ sau `afterCommit()`.
  - Bổ sung `AdminMediaServiceIntegrationTest` bao phủ các kịch bản đọc, retry, bảo toàn lease `PROCESSING`, rollback và audit log after-commit.
- **Tài liệu:** [MEDIA-CLEANUP-03.2-IMPLEMENTATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup-03-2/MEDIA-CLEANUP-03.2-IMPLEMENTATION.md)
- **Kiểm thử:** `AdminMediaServiceIntegrationTest, AdminMediaRepositoryIntegrationTest, MediaCleanupSafetyGateIntegrationTest` — **13/13 pass (`BUILD SUCCESS`)**.

## 2026-12-08 – TASK MEDIA-CLEANUP-03.3 – ADMIN MEDIA CONTROLLER

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Tạo `AdminMediaController` (`/api/v1/admin/media`, `@PreAuthorize("hasRole('ADMIN')")`) với đúng 5 endpoints (`stats`, `media`, `media/{mediaId}`, `outbox`, `outbox/{outboxId}/retry`), validation `page >= 0`, `1 <= size <= 100`, positive ID, keyword length, và sort whitelist (`INVALID_SORT_FIELD`).
  - Tạo `AdminMediaControllerIntegrationTest` kiểm chứng 401/403/200, filter/pagination/sort/enum validation, ẩn `uploadToken`/`claimToken`/`signedUrl`, `404`/`409`, bảo toàn lease `PROCESSING`, và lấy `adminUserId` từ JWT principal.
- **Tài liệu:** [MEDIA-CLEANUP-03.3-IMPLEMENTATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup-03-3/MEDIA-CLEANUP-03.3-IMPLEMENTATION.md)
- **Kiểm thử:** `AdminMediaControllerIntegrationTest, AdminMediaServiceIntegrationTest` — **7/7 pass (`BUILD SUCCESS`)**.

## 2026-12-08 – TASK MEDIA-CLEANUP-03.4 – ADMIN MEDIA INTEGRATION & CONCURRENCY VERIFICATION

- **Trạng thái:** `READY FOR REVIEW` – `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Bổ sung `AdminMediaConcurrencyAndPerformanceIntegrationTest` chạy trên `10.4.32-MariaDB` (`InnoDB`, `REPEATABLE-READ`): xác minh concurrent Admin retry (1 thành công / 1 `409`), `retryOutbox` vs `attachMedia` (zero deadlock), `retryOutbox` vs worker `processOutboxBatch`, và Hibernate Statistics N+1 (`listMedia=2`, `listOutbox=2`, `detail=3`, `stats=5`).
  - Chạy hồi quy toàn bộ nhóm Admin Media (`15/15` pass) và Media Lifecycle (`23/23` pass).
- **Tài liệu:** [MEDIA-CLEANUP-03.4-VERIFICATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup-03-4/MEDIA-CLEANUP-03.4-VERIFICATION.md)
- **Kiểm thử:** `15/15` (Admin Media) + `23/23` (Media Lifecycle) — **`BUILD SUCCESS`**.

## 2026-12-08 – FOLLOW-UP – MEDIA-CLEANUP-03.4 – WORKER CONCURRENCY ASSERTIONS

- **Trạng thái:** `READY FOR REVIEW` – `AWAITING PO REVIEW`
- **Tóm tắt:** Bổ sung assertion chi tiết trong `AdminMediaConcurrencyAndPerformanceIntegrationTest` kiểm tra cả `duePending` (`DONE` + `DELETED` + 1 lần `deleteObject`) và `failedOutbox`/`failedMedia` (`PENDING`, `retryCount=0`, `claimToken/lockedUntil/lockedBy/lastError = null`, `PENDING_DELETE`, `never().deleteObject`), đồng thời làm rõ giới hạn concurrency theo state machine của `claimForProcessing` trong [MEDIA-CLEANUP-03.4-VERIFICATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup-03-4/MEDIA-CLEANUP-03.4-VERIFICATION.md). Không sửa production code.
- **Kiểm thử:** `AdminMediaConcurrencyAndPerformanceIntegrationTest, AdminMediaControllerIntegrationTest, AdminMediaServiceIntegrationTest, AdminMediaRepositoryIntegrationTest` — **15/15 pass (`BUILD SUCCESS`)**.

## 2026-12-08 – TASK MEDIA-CLEANUP-04A – ADMIN MEDIA STORAGE FRONTEND AUDIT & UI DESIGN

- **Trạng thái:** `READY FOR IMPLEMENTATION` – `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Kiểm toán stack frontend (`React 19`, `Vite 8`, `Tailwind 4`, `TanStack Query v5`, `React Router v7`, `Axios apiClient`, `Lucide React`), routing (`AppRouter.jsx`, `ProtectedRoute.jsx`), navigation (`navigationConfig.js`), và các component Admin hiện có (`AdminUsersPage.jsx`, `AdminUserModalFrame.jsx`, `components/ui/*`).
  - Đối chiếu chi tiết 5 endpoints của `AdminMediaController` và 5 DTOs để thiết kế giao diện `/admin/media-storage` (Overview stats, Media list + detail dialog, Delete Outbox + Retry `FAILED` có confirm & xử lý `409`), cấu trúc source files dưới `features/admin/`, và kế hoạch triển khai `04.1`–`04.4`.
- **Tài liệu:** [MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04a/MEDIA-CLEANUP-04A-FRONTEND-AUDIT.md)
- **Phạm vi:** Audit & Design only; không sửa source frontend/backend, không thêm dependency, không commit/push.

## 2026-12-08 – TASK MEDIA-CLEANUP-04.1 – ADMIN MEDIA DATA LAYER

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Tạo [adminMediaApi.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/api/adminMediaApi.js) kết nối 5 endpoints `/admin/media/*` qua `apiClient` hiện có, lọc bỏ optional params rỗng và kiểm tra positive integer ID.
  - Tạo [useAdminMedia.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/hooks/useAdminMedia.js) với `adminMediaKeys`, 4 query hooks (`keepPreviousData`, guard `mediaId`) và `useRetryAdminMediaOutboxMutation` (`retry: false`, invalidate `adminMediaKeys.all` khi `onSuccess`, không nuốt lỗi).
  - Tạo [adminMediaFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/utils/adminMediaFormatters.js) gồm `formatMediaBytes`, `formatMediaDateTime`, `TRACKED_BYTES_DISCLAIMER`, và metadata/badge class tĩnh Tailwind v4 cho toàn bộ enum (`MediaStatus`, `MediaType`, `MediaVisibility`, `MediaPurpose`, `MediaDeleteOutboxStatus`).
- **Tài liệu:** [MEDIA-CLEANUP-04.1-DATA-LAYER.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-1/MEDIA-CLEANUP-04.1-DATA-LAYER.md)
- **Kiểm thử:** `npm.cmd run lint` (`oxlint`: 0 errors, 0 warnings trên các file mới; 5 warnings pre-existing) & `npm.cmd run build` (`vite build`: `✓ built in 3.09s`, exit 0).

## 2026-12-08 – FOLLOW-UP – MEDIA-CLEANUP-04.1 – QUERY GUARD & MUTATION RETRY OPTIONS

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Sửa [useAdminMedia.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/hooks/useAdminMedia.js):
    - `useAdminMediaDetailQuery`: đặt `...options` trước `queryKey`, `queryFn`, `enabled` và tính `enabled: isValidPositiveId(mediaId) && Boolean(enabled) && options?.enabled !== false` (kèm chặn `boolean` trong `isValidPositiveId`), bảo đảm ID guard không bị `options.enabled = true` ghi đè.
    - `useRetryAdminMediaOutboxMutation`: đặt `...restOptions` trước `mutationFn`, `retry: false`, `onSuccess` để `retry` luôn là `false`, không cho ghi đè `mutationFn`, vẫn invalidate `adminMediaKeys.all` trước `onSuccess` của caller và không nuốt lỗi.
  - Cập nhật [MEDIA-CLEANUP-04.1-DATA-LAYER.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-1/MEDIA-CLEANUP-04.1-DATA-LAYER.md).
- **Kiểm thử:** Dự án frontend chưa có hook test runner/convention (không thêm dependency). Đã chạy `npm.cmd run lint` (`oxlint`: 0 errors, 5 pre-existing warnings), `npm.cmd run build` (`vite build`: `✓ built in 2.29s`, exit 0), và `git diff --check` (exit 0).

## 2026-12-08 – FOLLOW-UP 2 – MEDIA-CLEANUP-04.1 – TANSTACK QUERY V5 CALLBACK SIGNATURE

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Cập nhật wrapper `onSuccess` trong `useRetryAdminMediaOutboxMutation` ([useAdminMedia.js](file:///c:/Projects/SmartShop/frontend/src/features/admin/hooks/useAdminMedia.js)) nhận và chuyển tiếp đủ 4 tham số TanStack Query v5 `(data, variables, onMutateResult, context)` sau khi `await queryClient.invalidateQueries({ queryKey: adminMediaKeys.all })`, giữ nguyên `retry: false` và không cho ghi đè `mutationFn`/`onSuccess`.
  - Cập nhật mục 10 trong [MEDIA-CLEANUP-04.1-DATA-LAYER.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-1/MEDIA-CLEANUP-04.1-DATA-LAYER.md).
- **Kiểm thử:** `npm.cmd run lint` (`oxlint`: 0 errors, 5 pre-existing warnings), `npm.cmd run build` (`vite build`: `✓ built in 2.00s`, exit 0), `git diff --check` (exit 0).

## 2026-12-08 – TASK MEDIA-CLEANUP-04.2 – ADMIN MEDIA DASHBOARD, LIST & DETAIL

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Tạo [AdminMediaBadges.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaBadges.jsx) tái sử dụng static badge metadata từ `adminMediaFormatters.js`.
  - Tạo [AdminMediaStatsDashboard.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaStatsDashboard.jsx) hiển thị `TRACKED_BYTES_DISCLAIMER`, 4 KPI chính và các breakdown (Status + Bytes, MediaType, OutboxStatus, Purpose) kèm skeleton/error/retry.
  - Tạo [AdminMediaListSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaListSection.jsx) với đầy đủ 7 bộ lọc, debounce 300ms cho `keyword`/`ownerUserId`, reset page về `0`, responsive table/card và phân trang Spring `Page` (`size=20`).
  - Tạo [AdminMediaDetailDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaDetailDialog.jsx) trên `AdminUserModalFrame`, hiển thị đầy đủ metadata, owner, links, outbox, tách thông tin nội bộ (`storageKey`, `lockedBy`, `lastError`), không preview `PRIVATE` và không lộ token/signedUrl.
  - Tạo [AdminMediaStoragePage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/pages/AdminMediaStoragePage.jsx) compose Dashboard + List + Detail Dialog (chưa gắn route/navigation/Outbox tab theo đúng phạm vi `04.2`).
- **Tài liệu:** [MEDIA-CLEANUP-04.2-ADMIN-MEDIA-DASHBOARD-LIST-DETAIL.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-2/MEDIA-CLEANUP-04.2-ADMIN-MEDIA-DASHBOARD-LIST-DETAIL.md)
- **Kiểm thử:** `npm.cmd run lint` (`oxlint`: 0 errors, 5 pre-existing warnings, exit 0), `npm.cmd run build` (`vite build`: `✓ built in 2.03s`, exit 0), `git diff --check` (exit 0). Chưa chạy kiểm thử trình duyệt do route chưa được đăng ký trong `04.2`.

## 2026-12-08 – FOLLOW-UP – MEDIA-CLEANUP-04.2 – OWNER USER ID FILTER VALIDATION

- **Trạng thái:** `AWAITING PO RE-REVIEW`
- **Tóm tắt công việc đã làm:**
  - Sửa [AdminMediaListSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaListSection.jsx):
    - Kiểm tra `liveOwnerIdCheck` + `debouncedOwnerIdCheck`, truyền `{ enabled: isOwnerIdValid }` vào `useAdminMediaListQuery` để không gửi request bỏ qua `ownerUserId` khi người dùng nhập giá trị không phải số nguyên dương.
    - Hiển thị validation state (`Alert variant="destructive"` + nút *Xóa Owner ID* + `aria-invalid` trên input) thay cho danh sách khi Owner ID không hợp lệ.
    - Trong thời gian debounce 300ms khi nhập giá trị hợp lệ mới (`isOwnerIdPendingDebounce`), hiển thị skeleton kèm thông báo *"Đang áp dụng bộ lọc Owner User ID..."* để tránh hiển thị nhầm kết quả của Owner ID cũ; khi áp dụng giá trị mới sẽ reset `page = 0`.
  - Cập nhật mục 11 trong [MEDIA-CLEANUP-04.2-ADMIN-MEDIA-DASHBOARD-LIST-DETAIL.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-2/MEDIA-CLEANUP-04.2-ADMIN-MEDIA-DASHBOARD-LIST-DETAIL.md).
- **Kiểm thử:** `npm.cmd run lint` (`oxlint`: 0 errors, 5 pre-existing warnings, exit 0), `npm.cmd run build` (`vite build`: `✓ built in 2.02s`, exit 0), `git diff --check` (exit 0). Chưa chạy kiểm thử trình duyệt do route chưa được đăng ký trong `04.2`.

## 2026-12-08 – TASK MEDIA-CLEANUP-04.3 – ADMIN MEDIA DELETE OUTBOX & RETRY

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Tạo [AdminMediaOutboxSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/components/media/AdminMediaOutboxSection.jsx) sử dụng `useAdminMediaOutboxQuery` và `useRetryAdminMediaOutboxMutation`:
    - Lọc theo `status`, `mediaId`, `outboxId` (debounce 300ms, validation số nguyên dương, chặn request khi ID không hợp lệ).
    - Hiển thị responsive (desktop table + mobile cards), phân trang Spring `Page`, `ExpandableErrorText` cho `lastError` dài, skeleton/error/empty states.
    - Nút Retry chỉ bật cho trạng thái `FAILED`, xác nhận qua `AdminUserModalFrame`, khóa gửi trùng lặp khi `isPending`, hiển thị `resolutionNote` hoặc lỗi server (`409`), không lộ `claimToken`/`signedUrl`.
  - Cập nhật [AdminMediaStoragePage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/admin/pages/AdminMediaStoragePage.jsx) bổ sung Tabs chuyển đổi giữa `Tổng quan & Danh sách Media` và `Hàng đợi xóa (Delete Outbox)`, giữ nguyên Dashboard/List/Detail của `04.2`.
- **Tài liệu:** [MEDIA-CLEANUP-04.3-ADMIN-MEDIA-OUTBOX-RETRY.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-3/MEDIA-CLEANUP-04.3-ADMIN-MEDIA-OUTBOX-RETRY.md)
- **Kiểm thử:** `npm.cmd run lint` (`oxlint`: 0 errors, 5 pre-existing warnings, exit 0), `npm.cmd run build` (`vite build`: `✓ built in 2.02s`, exit 0), `git diff --check` (exit 0). Chưa chạy kiểm thử trình duyệt do route chưa đăng ký trong `04.3`.

## 2026-12-08 – TASK MEDIA-CLEANUP-04.4 – ADMIN MEDIA ROUTE & NAVIGATION INTEGRATION

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Cập nhật [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx): import `AdminMediaStoragePage` và đăng ký route `/admin/media-storage` trong nhóm `<ProtectedRoute allowedRoles={['ADMIN']} />` (không tạo alias `/admin/media`).
  - Cập nhật [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js): thêm mục `Quản lý Media` (`/admin/media-storage`, icon `HardDrive`) vào nhóm `admin` trong `if (isAdmin)` của `buildNavigationGroups()`.
  - Kiểm tra `AdminMediaStoragePage.jsx` đã có sẵn `AppShell`, giữ nguyên 2 tabs Media/Outbox và `AdminMediaDetailDialog`.
- **Tài liệu:** [MEDIA-CLEANUP-04.4-ROUTE-NAVIGATION.md](file:///c:/Projects/SmartShop/docs/media-cleanup-04-4/MEDIA-CLEANUP-04.4-ROUTE-NAVIGATION.md)
- **Kiểm thử:** `npm.cmd run lint` (`oxlint`: 0 errors, 5 pre-existing warnings, exit 0), `npm.cmd run build` (`vite build`: `✓ 3412 modules transformed.`, `✓ built in 2.12s`, exit 0), `git diff --check` (exit 0). Chưa chạy kiểm thử trình duyệt/E2E runtime.


## 2026-12-08 – TASK ADMIN-CONTENT-01 – AUDIT & MASTER DESIGN ADMIN CONTENT MANAGEMENT

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Audit toàn diện mã nguồn trên branch `main` và tài liệu liên quan cho 4 phân hệ: Social Feed (`AdminSocialModerationController`, `SocialModerationService`, `SocialPostService`, `SocialCommentService`, `AdminSocialModerationPage.jsx`), Product & Review (`AdminProductController`, `ProductService`, `AdminReviewModerationController`, `AdminReviewModerationPage.jsx`), Short Video (`VideoController`, `VideoService`, `VideoInteractionService`), và Media Storage (`MediaReferenceSafetyService`, `MediaLinkService`, `MediaDeleteOutboxService`, `AdminMediaService`).
  - Lập tài liệu thiết kế tổng thể [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md) gồm đầy đủ 19 mục: hiện trạng, bảng phân biệt đã có/chưa có, thiết kế Admin Social/Product/Video, quy trình xóa nghiệp vụ & an toàn R2, thiết kế điều chỉnh thứ tự ưu tiên, API/DTO/Entity/UI, bảo mật, concurrency/rollback, test matrix, rủi ro, 6 quyết định cần PO phê duyệt và roadmap triển khai.
- **Phạm vi:** Audit & Design only; không sửa source code, không tạo migration, không thêm dependency, không commit/push Git.


## 2026-12-08 – TASK ADMIN-SOCIAL-01A – ADMIN SOCIAL BACKEND READ APIs

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Tạo [AdminSocialQueryService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/AdminSocialQueryService.java) và các DTO `AdminSocialPostSummaryResponse`, `AdminSocialPostDetailResponse`, `AdminSocialCommentNodeResponse`.
  - Bổ sung 3 endpoint đọc trong [AdminSocialModerationController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/AdminSocialModerationController.java): `GET /api/v1/admin/social/posts`, `GET /api/v1/admin/social/posts/{postId}`, `GET /api/v1/admin/social/posts/{postId}/comments`.
  - Cập nhật `SocialModerationLogResponse` và `SocialModerationService.getModerationLogs` bổ sung `actorName` và `targetAuthorName` bằng batch-loading `User`.
  - Tạo [AdminSocialQueryIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/AdminSocialQueryIntegrationTest.java) (6 test cases).
- **Tài liệu:** [ADMIN-SOCIAL-01A-BACKEND-READ-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-01A-BACKEND-READ-APIS.md)


## 2026-12-08 – FOLLOW-UP – ADMIN-SOCIAL-01A – VERIFY HAS-MEDIA CONSISTENCY

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Đối chiếu `MediaLinkService`, `MediaLinkRepository`, `AdminSocialQueryService` và `SocialPostRepository`: xác định điều kiện Media hợp lệ của `SOCIAL_POST` là `visibility = PUBLIC`, `purpose = SOCIAL_POST`, `status = ATTACHED`.
  - Đồng bộ subquery `hasMedia` trong [SocialPostRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialPostRepository.java) khớp với `mediaCount` và danh sách Media chi tiết.
  - Bổ sung test `hasMediaFilterIsConsistentWithMediaCountAndDetailWhenMediaIsNotValid` trong [AdminSocialQueryIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/AdminSocialQueryIntegrationTest.java) cho 3 trường hợp không hợp lệ (`PENDING_DELETE`, `PRIVATE`, `PRODUCT_IMAGE`).
  - Cập nhật [ADMIN-SOCIAL-01A-BACKEND-READ-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-01A-BACKEND-READ-APIS.md).


## 2026-12-08 – TASK ADMIN-SOCIAL-02 – ADMIN SOCIAL FRONTEND (READ-ONLY POSTS MANAGEMENT)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Mở rộng [adminSocialApi.js](file:///c:/Projects/SmartShop/frontend/src/features/social/api/adminSocialApi.js) và [useAdminSocialModeration.js](file:///c:/Projects/SmartShop/frontend/src/features/social/hooks/useAdminSocialModeration.js) với `getPosts`, `getPostDetail`, `getPostComments` và query keys tách biệt (`adminSocialKeys.posts`, `postDetail`, `postComments`).
  - Tạo 5 component mới: `AdminSocialPostsSection.jsx`, `AdminSocialPostFilters.jsx`, `AdminSocialPostCard.jsx`, `AdminSocialPostDetailDialog.jsx`, `AdminSocialCommentsTree.jsx`.
  - Mở rộng [AdminSocialModerationPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/pages/AdminSocialModerationPage.jsx) thành 3 tab (`Bài viết` mặc định, `Báo cáo`, `Nhật ký kiểm duyệt`), giữ nguyên toàn bộ chức năng Reports và Logs.
- **Tài liệu:** [ADMIN-SOCIAL-02-FRONTEND.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-02-FRONTEND.md)
- **Kiểm thử:** `npm.cmd --prefix frontend run lint` (`oxlint`: 0 errors, 5 pre-existing warnings), `npm.cmd --prefix frontend run build` (`vite build`: `✓ built in 2.59s`), `git diff --check` (exit 0). Chưa chạy kiểm thử trình duyệt/E2E runtime.


## 2026-12-08 – FOLLOW-UP – ADMIN-SOCIAL-02 – VERIFY API RESPONSE UNWRAPPING & MASTER PLAN CLEANUP

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Đối chiếu trực tiếp [apiClient.js](file:///c:/Projects/SmartShop/frontend/src/services/apiClient.js), [adminSocialApi.js](file:///c:/Projects/SmartShop/frontend/src/features/social/api/adminSocialApi.js), [useAdminSocialModeration.js](file:///c:/Projects/SmartShop/frontend/src/features/social/hooks/useAdminSocialModeration.js) và [useSocialFeed.js](file:///c:/Projects/SmartShop/frontend/src/features/social/hooks/useSocialFeed.js): xác nhận `apiClient` trả `AxiosResponse`, `adminSocialApi.*` unwrap `AxiosResponse.data` (`ApiResponse`), và các hook `useAdminSocial*Query` unwrap `ApiResponse.data` (`Page`/`DTO`) đúng 1 lần theo convention dự án. Không sửa code hooks/API để tránh làm hỏng dữ liệu trả về.
  - Xóa dòng checklist `ADMIN-SOCIAL-02` bị trùng trong [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md).
  - Cập nhật ghi chú xác minh vào [ADMIN-SOCIAL-02-FRONTEND.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-02-FRONTEND.md).


## 2026-12-08 – FOLLOW-UP – ADMIN-CONTENT-01 – ALIGN SOCIAL ROADMAP & ACCEPTANCE CRITERIA

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Đồng bộ Mục 17 (Roadmap & sơ đồ dependency) và Mục 18 (Tiêu chí nghiệm thu) trong [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md) theo 4 task thực tế: `ADMIN-SOCIAL-01A` (Read APIs - đã hoàn thành), `ADMIN-SOCIAL-01B` (Write APIs Delete & Pin/Priority - chưa triển khai), `ADMIN-SOCIAL-02` (Frontend Read-only Posts Management - đã triển khai, chờ PO review), `ADMIN-SOCIAL-03` (Integration & Browser/E2E Verification - chưa triển khai).
  - Giữ nguyên các quyết định PO đã chốt và các quyết định còn mở tại Mục 16; không sửa source code, API, DB hoặc migration.


## 2026-12-08 – TASK ADMIN-SOCIAL-01B – BACKEND WRITE APIs (ADMIN DELETE + PIN/PRIORITY)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Tạo Flyway migration [V24__add_social_post_pin_priority.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V24__add_social_post_pin_priority.sql) bổ sung `is_pinned`, `priority_level`, `priority_until`, `priority_updated_at`, `priority_updated_by` và index `idx_social_posts_feed_priority`.
  - Mở rộng `SocialModerationAction` (`ADMIN_DELETE_POST`, `ADMIN_DELETE_COMMENT`, `PIN_POST`, `UNPIN_POST`, `UPDATE_PRIORITY`, `RESET_PRIORITY`), `SocialPost`, `AdminSocialPostSummaryResponse`, `AdminSocialPostDetailResponse`, cùng các DTO mới (`AdminDeleteSocialRequest`, `UpdateSocialPostPinRequest`, `UpdateSocialPostPriorityRequest`, `AdminSocialPostPriorityResponse`).
  - Triển khai 5 endpoint write mới trong [AdminSocialModerationController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/AdminSocialModerationController.java) và [SocialModerationService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialModerationService.java) (tích hợp `MediaLinkService.detachAllMediaForCascadeCleanup`, bảo tồn reports/logs, khóa đồng thời).
  - Tích hợp Pin/Priority vào `RANKED` & `LATEST` trong [SocialPostRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialPostRepository.java) và [SocialPostService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java) (không áp dụng cho Profile feed).
  - Tạo [AdminSocialWriteIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/AdminSocialWriteIntegrationTest.java) và chạy toàn bộ `*Social*IntegrationTest`: **69/69 pass**.
- **Tài liệu:** [ADMIN-SOCIAL-01B-BACKEND-WRITE-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-01B-BACKEND-WRITE-APIS.md)


## 2026-12-09 – FOLLOW-UP – ADMIN-SOCIAL-01B – STRENGTHEN FEED PAGINATION INTEGRATION TESTS

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Bổ sung 2 integration test phân trang đa trang (`page=0&size=2` và `page=1&size=2`) vào [AdminSocialWriteIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/AdminSocialWriteIntegrationTest.java):
    - `latestFeedPaginationWithPinPriorityHasNoDuplicatesOrMissingPosts`: kiểm chứng `LATEST` qua nhiều trang, `totalElements`/`totalPages`, hết hạn `priorityUntil`, không trùng/sót ID, loại trừ `HIDDEN`/`DELETED`.
    - `rankedFeedPaginationWithPinPriorityRespectsRankingTieBreakerAndCutoff`: kiểm chứng `RANKED` qua nhiều trang, tie-breaker điểm ranking khi cùng mức pin/priority, cutoff 30 ngày + pin còn hiệu lực, loại trừ `HIDDEN`/`DELETED`.
  - Không thay đổi nghiệp vụ, thuật toán Feed, API, migration hay Frontend.
  - Cập nhật [ADMIN-SOCIAL-01B-BACKEND-WRITE-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-01B-BACKEND-WRITE-APIS.md).


## 2026-12-09 – FOLLOW-UP 2 – ADMIN-SOCIAL-01B – FULL PAGINATION & SOCIAL TEST ISOLATION

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Hoàn thiện duyệt toàn bộ các trang (`0 .. expectedTotalPages - 1`) cho cả `LATEST` và `RANKED` trong [AdminSocialWriteIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/AdminSocialWriteIntegrationTest.java), xác nhận `allIds.size() == expectedTotal`, không trùng ID, mỗi bài hợp lệ xuất hiện đúng 1 lần.
  - Xác định nguyên nhân lỗi trước đó tại `SocialPostIntegrationTest.feedOrderingVisibilityAndMyPostsAccessControl`: `SocialUpgradeFoundationIntegrationTest` (không có `@Transactional`/`@AfterEach`) để lại các bài `PUBLISHED` mới hơn `now - 10m` đẩy `pOld` khỏi trang `size=10`. Cô lập fixture timestamp trong [SocialPostIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialPostIntegrationTest.java) (`now.plusMinutes(1)` / `now.plusMinutes(2)`), giữ nguyên assertion nghiệp vụ.
  - Chạy `*Social*IntegrationTest`: **71/71 pass** (`BUILD SUCCESS`); cập nhật [ADMIN-SOCIAL-01B-BACKEND-WRITE-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-01B-BACKEND-WRITE-APIS.md).


## 2026-12-09 – TASK ADMIN-SOCIAL-02B – FRONTEND WRITE CONTROLS (ADMIN DELETE + PIN/PRIORITY)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Mở rộng [adminSocialApi.js](file:///c:/Projects/SmartShop/frontend/src/features/social/api/adminSocialApi.js) và [useAdminSocialModeration.js](file:///c:/Projects/SmartShop/frontend/src/features/social/hooks/useAdminSocialModeration.js) với 5 write APIs/mutations (`deletePost`, `deleteComment`, `updatePostPin`, `updatePostPriority`, `resetPostPriority`).
  - Tạo [AdminSocialPinPriorityDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPinPriorityDialog.jsx) và [AdminSocialDeleteDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialDeleteDialog.jsx).
  - Tích hợp hiển thị Pin/Priority và nút thao tác vào `AdminSocialPostCard.jsx`, `AdminSocialPostDetailDialog.jsx`, `AdminSocialCommentsTree.jsx`, `AdminSocialPostsSection.jsx`, `AdminSocialModerationLogsSection.jsx` và `socialFormatters.js`.
- **Tài liệu:** [ADMIN-SOCIAL-02B-FRONTEND-WRITE-CONTROLS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-02B-FRONTEND-WRITE-CONTROLS.md)
- **Kiểm thử:** `npm.cmd --prefix frontend run lint` (`oxlint`: 0 errors, 5 pre-existing warnings), `npm.cmd --prefix frontend run build` (`vite build`: `✓ built in 2.05s`), `git diff --check` (exit 0). Chưa chạy kiểm thử trình duyệt/E2E runtime.


## 2026-12-09 – FOLLOW-UP – ADMIN-SOCIAL-02B – ALIGN HIDDEN POST PIN/PRIORITY UI WITH BACKEND RULES

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Cập nhật [AdminSocialPinPriorityDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPinPriorityDialog.jsx) cho trạng thái `post.status === 'HIDDEN'`:
    - Hiển thị cảnh báo rõ ràng giải thích phải khôi phục bài viết (`RESTORE` ở tab Báo cáo) trước khi có thể ghim hoặc nâng ưu tiên lại.
    - Disable toàn bộ input chỉnh Pin/Priority/Thời hạn và ẩn nút `Lưu thay đổi` (kèm guard trong `handleSubmit`).
    - Chỉ hiển thị nút `Reset Priority` khi bài viết `HIDDEN` có cấu hình Pin/Priority cũ (`hasExistingPriority`).
  - Cập nhật [ADMIN-SOCIAL-02B-FRONTEND-WRITE-CONTROLS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-02B-FRONTEND-WRITE-CONTROLS.md).


## 2026-12-09 – TASK ADMIN-VIDEO-01 – AUDIT & DESIGN ADMIN VIDEO MANAGEMENT

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Audit trực tiếp source code Video (`VideoController`, `VideoService`, `VideoInteractionService`, `VideoRepository`, `VideoCommentRepository`, `Video`, `VideoComment`, `V9`, `V15`, `videoApi.js`, `useVideos.js`) và Media Storage (`MediaLinkService`, `MediaDeleteOutboxService`, `MediaReferenceSafetyService`).
  - Tạo tài liệu thiết kế [ADMIN-VIDEO-01-AUDIT-DESIGN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-01-AUDIT-DESIGN.md) gồm 20 mục: Hard Delete Video/Comment, Pin/Priority + nâng cấp Keyset Cursor v2 (`v2|pinned|priority|createdAt|id`), bảng `video_moderation_logs`, Media Cleanup/R2 Safety, API `/api/v1/admin/videos/**`, UI `/admin/videos`, migration `V25` dự kiến, Test Matrix và Roadmap `ADMIN-VIDEO-02A`/`02B`/`03`.
  - Cập nhật [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md) phản ánh các quyết định PO đã chốt cho Video và roadmap mới.
- **Phạm vi:** Audit & Design only; không sửa Java, React, SQL, migration hay chạy lệnh lên DB; không commit/push Git.


## 2026-12-09 – TASK ADMIN-VIDEO-02A – BACKEND READ/WRITE APIs, V25 MIGRATION & CURSOR V2

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Tạo Flyway migration [V25__add_video_admin_pin_priority_and_logs.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V25__add_video_admin_pin_priority_and_logs.sql) bổ sung `is_pinned`, `priority_level`, `priority_until`, `priority_updated_at`, `priority_updated_by`, `idx_videos_feed_priority`, `chk_videos_priority_level` và bảng `video_moderation_logs`.
  - Tạo `VideoModerationTargetType`, `VideoModerationAction`, `VideoModerationLog`, `VideoModerationLogRepository`, các DTO Admin Video, [AdminVideoService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/service/AdminVideoService.java) và [AdminVideoController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/controller/AdminVideoController.java) (`/api/v1/admin/videos/**`, `@PreAuthorize("hasRole('ADMIN')")`).
  - Triển khai Hard Delete Video & Comment (cascade replies, lock order `Video -> VideoComment`, detach Media qua `MediaLinkService.detachAllMediaForCascadeCleanup` + `MediaDeleteOutbox`, giữ `video_moderation_logs`).
  - Tích hợp Pin/Priority vào Public Video Feed ([VideoRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/repository/VideoRepository.java), [VideoService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/service/VideoService.java)) với Keyset Cursor V2 (`v2|<effectivePinned>|<effectivePriority>|<createdAt>|<id>`) và tương thích ngược Cursor V1; giữ nguyên thứ tự My Videos / User Profile Videos.
  - Tạo [AdminVideoIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/video/AdminVideoIntegrationTest.java) (5 test cases) và tài liệu [ADMIN-VIDEO-02A-BACKEND-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-02A-BACKEND-APIS.md); cập nhật [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md).
- **Kiểm thử:** `*Video*IntegrationTest` (`Tests run: 19, Failures: 0, Errors: 0, Skipped: 0`), `mvnw.cmd package -DskipTests` (`BUILD SUCCESS`). Không sửa Frontend, không commit/push Git.


## 2026-12-09 – FOLLOW-UP – ADMIN-VIDEO-02A – FIX V1 CURSOR COMPATIBILITY & MUTABLE FEED PAGINATION

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Cập nhật [VideoService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/service/VideoService.java): `decodeCursor(cursor, now)` khi nhận Cursor V1 (`<createdAt>|<id>`) sẽ truy xuất `Video` theo `id` và tính `effectivePinned`, `effectivePriority` theo cùng `now` (`Asia/Ho_Chi_Minh`) với Public Feed; fallback về `(0, 0, createdAt, id)` nếu video đã bị xóa.
  - Bổ sung 2 integration tests trong [AdminVideoIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/video/AdminVideoIntegrationTest.java):
    - `v1CursorCompatibilityResolvesActualVideoPriorityExpiryAndDeletedFallback` (5 tình huống Cursor V1: pinned, unpinned priority > 0, normal, expired, deleted).
    - `mutableOrderingBetweenPagesShowsLiveKeysetBehaviorAndLimitations` (tạo video mới, xóa video biên/trang 2, Pin/Unpin, đổi `priorityLevel`, hết hạn `priorityUntil` giữa trang 1 và trang 2).
  - Cập nhật tài liệu [ADMIN-VIDEO-02A-BACKEND-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-02A-BACKEND-APIS.md) ghi rõ hành vi và giới hạn live keyset pagination khi thứ tự thay đổi giữa các trang.
- **Kiểm thử:** `*Video*IntegrationTest` (`Tests run: 21, Failures: 0, Errors: 0, Skipped: 0`), `mvnw.cmd package -DskipTests` (`BUILD SUCCESS`). Không sửa Frontend, không commit/push Git.


## 2026-12-09 – HOÀN TẤT TÀI LIỆU ADMIN-VIDEO-02A (PHẦN 1 CỦA ADMIN-VIDEO-02B)

- **Trạng thái `ADMIN-VIDEO-02A`:** `DONE`
- **Nội dung cập nhật:**
  - Làm rõ mục 5.4 trong [ADMIN-VIDEO-02A-BACKEND-APIS.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-02A-BACKEND-APIS.md) về hành vi khi tạo video mới giữa hai trang: video mới `(0, 0)` có thể xuất hiện phía sau cursor nếu cursor đang ở nhóm Pin/Priority, hoặc nằm phía trước cursor và không xuất hiện trong phiên cuộn hiện tại nếu cursor đã ở nhóm `(0, 0)` (không khẳng định tuyệt đối không có missing items).
  - Đồng bộ trạng thái `ADMIN-VIDEO-02A` -> `DONE` trong [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md).


## 2026-12-09 – TASK ADMIN-VIDEO-02B – FRONTEND ADMIN VIDEO MANAGEMENT (`/admin/videos`)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Tạo [adminVideoApi.js](file:///c:/Projects/SmartShop/frontend/src/features/video/api/adminVideoApi.js), [adminVideoFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/video/utils/adminVideoFormatters.js), [useAdminVideos.js](file:///c:/Projects/SmartShop/frontend/src/features/video/hooks/useAdminVideos.js).
  - Xây dựng [AdminVideosPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/pages/AdminVideosPage.jsx) cùng các component: `AdminVideoFilters`, `AdminVideoCard`, `AdminVideoDetailDialog`, `AdminVideoCommentsTree`, `AdminVideoPinPriorityDialog`, `AdminVideoDeleteDialog`, `AdminVideoModerationLogsSection`, `AdminVideoPagination`.
  - Tích hợp route `/admin/videos` (`ROLE_ADMIN`) trong [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx) và menu `Quản lý Video` trong [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js).
  - Tạo tài liệu [ADMIN-VIDEO-02B-FRONTEND.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-02B-FRONTEND.md) và cập nhật [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md).
- **Kiểm thử:** `npm.cmd --prefix frontend run lint` (`oxlint`: 0 errors, 5 pre-existing warnings), `npm.cmd --prefix frontend run build` (`vite build`: `✓ built in 3.82s`), `git diff --check` (exit 0). Chưa chạy kiểm thử trình duyệt/E2E runtime.


## 2026-12-09 – FOLLOW-UP – ADMIN-VIDEO-02B – FIX MEDIA DTO MAPPING & COMPLETE COMMENT REPLIES

- **Trạng thái:** `AWAITING PO REVIEW`
- **Tóm tắt công việc đã làm:**
  - Đối chiếu trực tiếp Backend DTO (`VideoMediaSummary`, `VideoCommentMediaSummary`, `VideoProductSummary`) và `VideoController.getReplies` (`GET /api/v1/videos/{videoId}/comments/{commentId}/replies`): xác nhận không cần sửa Backend.
  - Cập nhật [adminVideoFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/video/utils/adminVideoFormatters.js), [AdminVideoCard.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoCard.jsx), [AdminVideoDetailDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoDetailDialog.jsx) để map đúng `media.url`, `media.mediaId`, `media.mimeType`, `media.sizeBytes`, `product.primaryImageUrl`, bỏ các field không tồn tại (`mediaUrl`, `mediaFileId`, `durationMs`, `width`, `height`, `thumbnailUrl`, `storeName`) và phân biệt hiển thị theo `mediaType`/`mimeType`.
  - Mở rộng [adminVideoApi.js](file:///c:/Projects/SmartShop/frontend/src/features/video/api/adminVideoApi.js), [useAdminVideos.js](file:///c:/Projects/SmartShop/frontend/src/features/video/hooks/useAdminVideos.js) và [AdminVideoCommentsTree.jsx](file:///c:/Projects/SmartShop/frontend/src/features/video/components/AdminVideoCommentsTree.jsx): tải đầy đủ replies phân trang qua `useAdminVideoCommentRepliesInfiniteQuery`, hiển thị đúng `replyCount`, deduplicate theo `id`, giữ replies khi thu gọn/mở lại, phân biệt `Bình luận gốc` / `Phản hồi`, render media bình luận theo đúng `IMAGE`/`VIDEO`/`OTHER`, và invalidate `commentRepliesGroup` sau khi xóa comment/video.
  - Cập nhật [ADMIN-VIDEO-02B-FRONTEND.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-02B-FRONTEND.md).
- **Kiểm thử:** `npm.cmd --prefix frontend run lint` (`oxlint`: 0 errors, 5 pre-existing warnings), `npm.cmd --prefix frontend run build` (`vite build`: `✓ built in 2.07s`), `git diff --check` (exit 0). Chưa chạy kiểm thử trình duyệt/E2E runtime.


## 2026-12-10 – FOLLOW-UP – ADMIN-VIDEO-02B – FIX API RESPONSE ENVELOPE

- **Trạng thái:** `AWAITING PO REVIEW`
- **Nguyên nhân thực tế:** `apiClient` trả về raw Axios response (`res.data` là envelope `{ success, message, data }`). Toàn bộ các hàm trong `adminVideoApi.js` trước đây chỉ `return res.data`, khiến UI đọc `pageData.content` và `pageData.totalElements` ở cấp ngoài cùng bị `undefined` (hiển thị 0 video dù Backend trả về 9 video).
- **Công việc đã làm:**
  - Bổ sung helper `unwrapApiResponse(res)` trong [adminVideoApi.js](file:///c:/Projects/SmartShop/frontend/src/features/video/api/adminVideoApi.js) và áp dụng nhất quán cho cả 9 phương thức (`getVideos`, `getVideoDetail`, `getVideoComments`, `getCommentReplies`, `getModerationLogs`, `deleteVideo`, `deleteComment`, `updateVideoPriority`, `resetVideoPriority`) để unwrap đúng trường `data` của envelope `{ success, message, data }`.
  - Cập nhật `mapAdminVideoErrorMessage` trong [adminVideoFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/video/utils/adminVideoFormatters.js) đọc thêm `err.errorCode` từ `normalizeApiError`.
  - Cập nhật [ADMIN-VIDEO-02B-FRONTEND.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-02B-FRONTEND.md).
- **Kiểm thử:** `npm.cmd --prefix frontend run lint` (`oxlint`: 0 errors, 5 pre-existing warnings), `npm.cmd --prefix frontend run build` (`vite build`), `git diff --check` (exit 0). Không sửa Backend, không commit/push Git.

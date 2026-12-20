# ADMIN-PRODUCT-01 – Backend Audit & Design (Admin Product & Review Management)

- **Task ID:** `ADMIN-PRODUCT-01`
- **Loại task:** Audit & Design Only (không sửa Java, SQL, React, CSS, test; không tạo Flyway migration; không commit/push Git)
- **Trạng thái:** `AWAITING PO REVIEW`
- **Branch đối chiếu:** `main` (migration mới nhất hiện có: `V25__add_video_admin_pin_priority_and_logs.sql`)
- **Ngày lập:** 2026-12-20

> **Quy ước nhãn bằng chứng:**
> - `[Đã xác minh từ source]`: Đọc trực tiếp từ mã nguồn và Flyway migrations hiện tại trên `main`.
> - `[Đề xuất thiết kế]`: Phương án thiết kế kỹ thuật đề xuất, chưa triển khai.
> - `[Cần PO quyết định]`: Quyết định nghiệp vụ/schema/chính sách cần Project Owner phê duyệt trước khi triển khai code.

---

## 1. Tóm tắt & Quyết định PO đã chốt

### 1.1. Quyết định nghiệp vụ PO đã chốt (đầu vào bắt buộc)
1. **Admin xóa đánh giá:** Chuyển trạng thái sang `DELETED`, giữ nguyên dữ liệu để đối chiếu; không hiển thị công khai và không tính vào điểm rating.
2. **Admin xóa mềm sản phẩm:** Detach `MediaLink` (`MediaEntityType.PRODUCT`) của sản phẩm để Media không còn tham chiếu được đưa vào `MediaDeleteOutbox` xử lý.
3. **Không hỗ trợ khôi phục** sản phẩm đã xóa mềm (`deleted_at IS NOT NULL`).
4. **An toàn Media:** Media còn tham chiếu hợp lệ ở nơi khác tuyệt đối không được xóa vật lý.
5. **Bảo vệ lịch sử đơn hàng:** Tuyệt đối không hard delete `Product` / `ProductVariant`.

### 1.2. Mục tiêu thiết kế
Xây dựng thiết kế chi tiết cho phân hệ Backend **Admin Product & Review Management**, tái sử dụng kiến trúc **Modular Monolith + Layered Architecture** và hạ tầng `MediaLinkService`, `MediaDeleteOutboxService`, `MediaReferenceSafetyService` đã có, đồng bộ quy ước với `ADMIN-SOCIAL-01B` (`V24`) và `ADMIN-VIDEO-02A` (`V25`).

---

## 2. Hiện trạng source code đã xác minh

### 2.1. Catalog / Product (`com.smartshop.modules.catalog`)
- `[Đã xác minh từ source]` **Controller hiện tại (`AdminProductController`, `/api/v1/admin/products`):**
  - Chỉ có 2 endpoint:
    - `GET /api/v1/admin/products` (`status?`, `storeId?`, `categoryId?`, `Pageable` default size 20).
    - `PUT /api/v1/admin/products/{id}/status` (`UpdateProductStatusRequest`).
  - **Chưa có** `@PreAuthorize("hasRole('ADMIN')")` trên class `AdminProductController` (hiện chỉ dựa vào rule `/api/v1/admin/**` -> `hasRole("ADMIN")` trong `SecurityConfig.java`).
  - **Chưa có**: `keyword` search, `includeDeleted`, `sort` linh hoạt, `GET /api/v1/admin/products/{id}`, `DELETE /api/v1/admin/products/{id}`, Pin/Priority endpoints, hay audit log endpoints.
- `[Đã xác minh từ source]` **Entity & Schema (`Product`, `products`, `V1__init_schema.sql`):**
  - Cột hiện có: `id`, `store_id`, `category_id`, `name`, `slug`, `description`, `brand`, `status` (`ENUM('DRAFT','PENDING','ACTIVE','REJECTED','INACTIVE')`), `created_at`, `updated_at`, `deleted_at`.
  - Unique constraint: `uk_products_store_slug(store_id, slug)`.
  - Indexes: `idx_products_category_status`, `idx_products_store_status_created`, `idx_products_name`.
  - Chưa có cột Pin/Priority (`is_pinned`, `priority_level`, `priority_until`, `priority_updated_at`, `priority_updated_by`).
- `[Đã xác minh từ source]` **ProductService (`getAdminProducts`, `updateProductStatusByAdmin`, `deleteProduct`):**
  - `getAdminProducts`: gọi `ProductRepository.findAllForAdmin(status, storeId, categoryId, pageable)` — luôn lọc `p.deletedAt IS NULL`, sắp xếp cố định `p.createdAt DESC`, không hỗ trợ `keyword` hay `includeDeleted`.
  - `updateProductStatusByAdmin`: gọi `findWithDetailsByIdAndDeletedAtIsNull(productId)` (chưa lock `FOR UPDATE`), đổi `status` trực tiếp mà không ghi audit log hay kiểm tra lý do.
  - `deleteProduct` (chỉ cho Seller): đặt `deletedAt = now` và `status = INACTIVE`, **không detach `MediaLink`**.
- `[Đã xác minh từ source]` **Public Product Search (`ProductRepository`):**
  - 4 query riêng trả `Page<Long>`: `searchPublicProductIdsNewest`, `searchPublicProductIdsPriceAsc`, `searchPublicProductIdsPriceDesc`, `searchPublicProductIdsBestSelling`.
  - Điều kiện public: `p.deletedAt IS NULL`, `p.status = 'ACTIVE'`, `store.deletedAt IS NULL`, `store.status = 'ACTIVE'`, `store.user.deletedAt IS NULL`, `store.user.status = 'ACTIVE'`, `category.status = 'ACTIVE'`.
- `[Đã xác minh từ source]` **Ràng buộc Foreign Key (từ `V1`, `V9`, `V14`):**
  - Các bảng tham chiếu `products(id)` (đều **không** có `ON DELETE CASCADE`):
    - `product_attributes.product_id` (`V1`)
    - `product_variants.product_id` (`V1`)
    - `product_images.product_id` (`V1`)
    - `reviews.product_id` (`V1`)
    - `videos.product_id` (`V9`)
    - `social_post_products.product_id` (`V14`)
  - Các bảng tham chiếu `product_variants(id)` (đều **không** có `ON DELETE CASCADE`):
    - `product_images.variant_id` (`V1`)
    - `product_variant_attribute_values.variant_id` (`V1`)
    - `cart_items.variant_id` (`V1`)
    - `order_items.variant_id` (`V1`)
  - Ngoài ra `order_items` lưu snapshot `product_name`, `product_image`, `variant_description`, `sku`, `unit_price`, `quantity`, `subtotal`.

### 2.2. Review (`com.smartshop.modules.review`)
- `[Đã xác minh từ source]` **Controller hiện tại (`AdminReviewModerationController`, `/api/v1/admin/reviews`, `@PreAuthorize("hasRole('ADMIN')")`):**
  - `GET /api/v1/admin/reviews/reports` (`status?`, `page`, `size`).
  - `PUT /api/v1/admin/reviews/reports/{reportId}` (`RESOLVE_HIDE` | `DISMISS`).
  - `PUT /api/v1/admin/reviews/{reviewType}/{reviewId}/moderation` (`HIDE` | `UNHIDE`).
  - **Chưa có**: liệt kê toàn bộ `ProductReview`/`StoreReview`, xóa đánh giá bởi Admin (`DELETE`), xem `review_moderation_logs`.
- `[Đã xác minh từ source]` **Schema & Enum (`V1`, `V7`, `V8`):**
  - `reviews.status`: `ENUM('VISIBLE','HIDDEN') NOT NULL DEFAULT 'VISIBLE'` (`V1`).
  - `store_reviews.status`: `ENUM('VISIBLE','HIDDEN') NOT NULL DEFAULT 'VISIBLE'` (`V7`).
  - `ReviewStatus` (Java enum): chỉ có `VISIBLE`, `HIDDEN`.
  - `review_moderation_logs.action`: `ENUM('HIDE','UNHIDE','RESOLVE_REPORT_HIDE','DISMISS_REPORT') NOT NULL` (`V7`).
  - `review_moderation_logs.review_status_before` và `review_status_after`: đã được sửa thành `NULL`-able trong `V8`.
  - `ReviewModerationAction` (Java enum): `HIDE`, `UNHIDE`, `RESOLVE_REPORT_HIDE`, `DISMISS_REPORT`.
  - `review_moderation_logs.report_id`: FK tới `review_reports(id) ON DELETE SET NULL`.
  - `review_replies`: có `UNIQUE KEY uk_review_reply_target (review_type, review_id)`.
- `[Đã xác minh từ source]` **Repository & Service:**
  - `ProductReviewRepository.findPublicVisibleReviews`, `findVisibleRatingStatsByProductIdIn`, `findVisibleRatingCountsByProductId`, `findVisibleMediaStatsByProductId` đều lọc chặt `status = 'VISIBLE'` (hoặc `:visibleStatus = VISIBLE`).
  - `StoreReviewRepository.findPublicVisibleReviews`, `findVisibleRatingCountsByStoreId`, `findVisibleMediaStatsByStoreId` cũng đều lọc chặt `status = 'VISIBLE'`.
  - Vì vậy, khi chuyển sang `ReviewStatus.DELETED`, đánh giá sẽ tự động **không hiển thị công khai** và **không được tính vào rating/media stats** ở các query hiện có.
  - `ReviewModerationService.resolveReportAndHideReview` đã có pattern locking chuẩn tránh AB-BA deadlock: đọc scalar projection `findTargetById(reportId)` trước, sau đó lock parent `Review` (`FOR UPDATE`) rồi mới lock `ReviewReport` (`FOR UPDATE`).
  - `ReviewModerationLogRepository` hiện chỉ có `findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc` và `findByTargetAuthorUserIdOrderByCreatedAtDescIdDesc` — chưa có query lọc tổng hợp cho Admin.

### 2.3. Media Storage & Pre-Delete Verification Gate (`com.smartshop.modules.media`)
- `[Đã xác minh từ source]` **`MediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType, Collection<Long>)`:**
  - Nhận `entityType` (`PRODUCT`, `PRODUCT_REVIEW`, `STORE_REVIEW`, ...) và `entityIds`.
  - Lock `media_files` theo `id ASC`, xóa hàng loạt `media_links`, sau đó gọi `enqueueDeleteOrRetainDetachedMedia(lockedMedia)`:
    - Còn `media_links` khác -> giữ `ATTACHED`.
    - `snapshotProtected == true` -> chuyển `RETAINED`.
    - Ngược lại -> chuyển `PENDING_DELETE` + tạo `MediaDeleteOutbox` (`PENDING`, grace period).
  - **Không** kiểm tra ownership `actorUserId`, phù hợp cho luồng Admin (khác với `detachMedia(actorUserId, ...)` vốn chỉ cho chủ sở hữu).
- `[Đã xác minh từ source]` **`MediaReferenceSafetyService.verifyBeforePhysicalDelete(MediaFile)`:**
  1. Còn `media_links` -> `REATTACHED_ACTIVE` (khôi phục `ATTACHED`, outbox `DONE`).
  2. `snapshotProtected == true` -> `RETAIN_SNAPSHOT` (chuyển `RETAINED`, outbox `DONE`).
  3. `order_items.product_image` còn tham chiếu -> `RETAIN_SNAPSHOT` (bật `snapshotProtected = true`, chuyển `RETAINED`).
  4. `product_images.image_url` còn tham chiếu -> `ABORT_REFERENCED` (outbox `FAILED`, **từ chối xóa R2**).
  5. `users.avatar_url`, `stores.logo_url/cover_url`, `return_requests.evidence_urls` còn tham chiếu -> `ABORT_REFERENCED`.
  6. Sạch toàn bộ -> `SAFE_TO_DELETE` -> worker xóa vật lý trên Cloudflare R2.
- `[Đã xác minh từ source]` **Phát hiện quan trọng về `product_images` legacy:**
  - Nếu một `MediaFile` được lưu URL trong bảng legacy `product_images.image_url` (cũng như `media_links`), khi Admin xóa mềm sản phẩm và detach `MediaLink` (`PRODUCT`), Safety Gate sẽ thấy `product_images.image_url` vẫn tồn tại và trả `ABORT_REFERENCED` (giữ file lại an toàn, outbox vào trạng thái `FAILED`).

---

## 3. Các điểm khác biệt so với `ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md`

| Hạng mục | Master Plan ghi nhận | Thực tế trên `main` (`[Đã xác minh từ source]`) |
|---|---|---|
| Migration mới nhất | `V23__add_google_sub_to_users.sql` | **`V25__add_video_admin_pin_priority_and_logs.sql`** (đã triển khai `V24` cho Social Pin/Priority và `V25` cho Video Pin/Priority & logs). |
| Chính sách xóa Product Review | `[Cần PO duyệt]` (phương án A vs B) | **PO đã chốt:** chuyển `ReviewStatus.DELETED`, giữ nguyên dữ liệu đối chiếu, ẩn công khai, không tính rating. |
| Detach Media khi xóa mềm Product | "Cần cân nhắc giữ `MediaLink` hay detach" | **PO đã chốt:** detach `MediaLink` (`PRODUCT`) để Media không còn tham chiếu vào `MediaDeleteOutbox`. |
| Khôi phục Product đã xóa mềm | Chưa quy định rõ | **PO đã chốt:** không hỗ trợ khôi phục sản phẩm đã xóa mềm. |
| `ReviewStatus` & `review_moderation_logs.action` trong DB | Chưa lưu ý ràng buộc MySQL `ENUM` | Cả `reviews.status` (`V1`), `store_reviews.status` (`V7`) và `review_moderation_logs.action` (`V7`) đều là **MySQL `ENUM`**, bắt buộc `ALTER TABLE` qua Flyway migration mới (`V26`). |
| `AdminProductController` `@PreAuthorize` | Ghi nhận thiếu | Xác nhận vẫn thiếu `@PreAuthorize("hasRole('ADMIN')")` ở mức class. |
| `Social` & `Video` Admin | Master Plan đầu có mục chưa triển khai | Đã được triển khai ở các task `ADMIN-SOCIAL-*` và `ADMIN-VIDEO-*` (ngoài phạm vi task này). |

---

## 4. Thiết kế Admin Product Management

### 4.1. Controller & Bảo mật
- `[Đề xuất thiết kế]` Bổ sung `@PreAuthorize("hasRole('ADMIN')")` trên `AdminProductController` (`/api/v1/admin/products`), thống nhất với `AdminSocialModerationController`, `AdminReviewModerationController`, `AdminVideoController`.
- Actor Admin luôn lấy từ `@AuthenticationPrincipal CustomUserDetails`, tuyệt đối không tin `adminUserId` từ request.

### 4.2. Danh sách API đề xuất (`/api/v1/admin/products`)

| Method | Endpoint | Chức năng | Ghi chú |
|---|---|---|---|
| `GET` | `/api/v1/admin/products` | Danh sách sản phẩm toàn hệ thống | Mở rộng thêm `keyword` (tên sản phẩm, brand, SKU biến thể, tên Store), `includeDeleted` (default `false`), `pinnedOnly`, `sort` (`newest`, `oldest`, `updated`, `priority`), `page`, `size` (max 50). |
| `GET` | `/api/v1/admin/products/{id}` | Chi tiết sản phẩm cho Admin | Trả cả sản phẩm `DRAFT`/`PENDING`/`REJECTED`/`INACTIVE` và **cả đã xóa mềm** (`deletedAt != null`). Gồm Store, Seller, Category, Variants, legacy `ProductImage`, `MediaLink` an toàn (không lộ `uploadToken`/`claimToken`/`storageKey`), trạng thái Pin/Priority, thống kê review/đã bán. |
| `PUT` | `/api/v1/admin/products/{id}/status` | Đổi trạng thái sản phẩm | Cho phép `reason` tùy chọn (max 1000). **Chặn** nếu `deletedAt != null` (`409 PRODUCT_ALREADY_DELETED` — không hỗ trợ khôi phục). Ghi `product_moderation_logs`. |
| `DELETE` | `/api/v1/admin/products/{id}` | Admin xóa mềm sản phẩm | Body optional `{ reason }`. Lock `FOR UPDATE`, kiểm tra chưa xóa mềm, detach `MediaLink` (`PRODUCT`), đặt `deletedAt = now`, `status = INACTIVE`, reset Pin/Priority về mặc định, ghi `product_moderation_logs`. |
| `PUT` | `/api/v1/admin/products/{id}/priority` | Cập nhật Pin/Priority sản phẩm | Đồng bộ mô hình `ADMIN-SOCIAL-01B`/`ADMIN-VIDEO-02A` (`pinned`, `priorityLevel` 0..1000, `priorityUntil`, `clearPriorityUntil`, `reason`). Chặn nếu `deletedAt != null` hoặc `status != ACTIVE` (nếu PO chốt). |
| `POST` | `/api/v1/admin/products/{id}/priority/reset` | Reset Pin/Priority về mặc định | `pinned=false`, `priorityLevel=0`, `priorityUntil=null` + ghi audit log. |
| `GET` | `/api/v1/admin/products/moderation-logs` | Xem lịch sử thao tác quản trị sản phẩm | Lọc `productId`, `actorUserId`, `action`, `page`, `size` (max 50). Batch load tên Admin để tránh N+1. |

### 4.3. DTOs dự kiến
- `AdminProductSummaryResponse`: mở rộng từ `ProductSummaryResponse` (hoặc DTO riêng để không ảnh hưởng public API) thêm `sellerUserId`, `sellerName`, `deletedAt`, `variantCount`, `totalStock`, `pinned`, `priorityLevel`, `priorityUntil`, `priorityActive`.
- `AdminProductDetailResponse`: gồm toàn bộ thông tin `ProductDetailResponse` + `store`, `seller`, `deletedAt`, `priority*`, `priorityUpdatedAt`, `priorityUpdatedById`, `priorityUpdatedByName`, `orderItemCount` (chỉ đếm để Admin biết sản phẩm đã phát sinh đơn hàng).
- `UpdateProductStatusRequest`: thêm field optional `reason` (`@Size(max = 1000)`).
- `AdminProductActionRequest`: `{ reason }` (`@Size(max = 1000)`).
- `UpdateProductPriorityRequest`: `{ pinned, priorityLevel (0..1000), priorityUntil, clearPriorityUntil, reason }`.
- `AdminProductPriorityResponse`: `{ productId, status, deletedAt, pinned, priorityLevel, priorityUntil, priorityActive, priorityUpdatedAt, priorityUpdatedById, priorityUpdatedByName }`.
- `ProductModerationLogResponse`: `{ id, productId, productNameSnapshot, storeId, actorUserId, actorName, action, beforeState, afterState, reason, createdAt }`.

### 4.4. Quy trình Admin xóa mềm sản phẩm & xử lý Media
`[Đề xuất thiết kế]` Thực thi trong một `@Transactional`:
1. Xác thực Admin hiện tại (`requireAdmin`).
2. Lock `Product` bằng `productRepository.lockByIdForUpdate(productId)`. Nếu không tồn tại -> `404 PRODUCT_NOT_FOUND`.
3. Kiểm tra idempotency/concurrency: nếu `product.getDeletedAt() != null` -> trả `409 PRODUCT_ALREADY_DELETED` (không detach lặp, không ghi log rác).
4. Lưu snapshot metadata `beforeState` (status, pinned, priorityLevel, priorityUntil, name).
5. Cập nhật `product`:
   - `status = ProductStatus.INACTIVE`
   - `deletedAt = LocalDateTime.now(APP_ZONE)`
   - Reset Pin/Priority: `pinned = false`, `priorityLevel = 0`, `priorityUntil = null`, `priorityUpdatedAt = now`, `priorityUpdatedBy = adminUser`.
   - `productRepository.saveAndFlush(product)`.
6. Gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.PRODUCT, List.of(productId))`:
   - Xóa `media_links` của `PRODUCT`.
   - `MediaFile` còn link ở nơi khác -> giữ `ATTACHED`.
   - `MediaFile` có `snapshotProtected == true` -> chuyển `RETAINED`.
   - `MediaFile` còn lại -> `PENDING_DELETE` + tạo `MediaDeleteOutbox` (`PENDING`, grace period).
   - Worker bất đồng bộ sẽ chạy `MediaReferenceSafetyService.verifyBeforePhysicalDelete`:
     - Nếu `order_items.product_image` tham chiếu -> `RETAIN_SNAPSHOT` (tuyệt đối không xóa R2).
     - Nếu `product_images.image_url` còn tham chiếu -> `ABORT_REFERENCED` (outbox `FAILED`, giữ file an toàn).
7. Ghi `product_moderation_logs` (`action = ADMIN_DELETE_PRODUCT`, `beforeState`, `afterState`, `reason`).
8. **Không** hard delete `products` hay `product_variants`. **Không** gọi xóa R2 trực tiếp.

> `[Cần PO quyết định]` **Hai điểm liên quan xóa mềm Product:**
> 1. Có đồng thời đặt `ProductVariant.status = INACTIVE` hay giữ nguyên status của variant (chỉ chặn mua qua `product.deletedAt IS NOT NULL`)?
> 2. Với ảnh nằm trong bảng legacy `product_images` (nếu còn), giữ nguyên bảng `product_images` (Safety Gate sẽ `ABORT_REFERENCED` và giữ file R2 an toàn) hay xóa bản ghi `product_images` không có `order_items` tham chiếu? (Khuyến nghị: giữ nguyên `product_images` ở giai đoạn MVP để tránh mất ảnh lịch sử và đúng nguyên tắc thận trọng).

---

## 5. Thiết kế Product Pin / Priority

- `[Đề xuất thiết kế]` Tái sử dụng cùng mô hình đã được PO chốt cho Social (`V24`) và Video (`V25`):
  - `is_pinned TINYINT(1) NOT NULL DEFAULT 0`
  - `priority_level INT NOT NULL DEFAULT 0` (`CHECK (priority_level >= 0 AND priority_level <= 1000)`)
  - `priority_until DATETIME(3) NULL` (`NULL` = vô thời hạn; đánh giá tại thời điểm truy vấn)
  - `priority_updated_at DATETIME(3) NULL`
  - `priority_updated_by BIGINT NULL` (FK -> `users.id`)
- **Phạm vi sort đề xuất:**
  - `newest` (mặc định của catalog): `effectivePinned DESC, effectivePriority DESC, p.createdAt DESC, p.id DESC`.
  - `price_asc`, `price_desc`, `best_selling`: **giữ nguyên thuật toán hiện tại**, không chèn Pin/Priority để tránh sai lệch kỳ vọng lọc giá/bán chạy của người mua.
- **Tác động schema & query:**
  - Thêm 5 cột + 1 FK + 1 CHECK + 1 index `idx_products_feed_priority (status, deleted_at, is_pinned, priority_level, priority_until, created_at, id)` trên bảng `products`.
  - Cập nhật `ProductRepository.searchPublicProductIdsNewest` (cả `value` và `countQuery` không đổi tổng số dòng).
  - Các sản phẩm `deletedAt != null` hoặc `status != ACTIVE` tự động bị loại khỏi public query; đồng thời chặn Admin bật Pin/Priority cho sản phẩm đã xóa mềm hoặc không `ACTIVE`.
- `[Cần PO quyết định]`
  1. PO xác nhận có đưa **Product Pin/Priority** vào ngay task `ADMIN-PRODUCT-02A` hay tách thành sub-task riêng?
  2. PO xác nhận phạm vi áp dụng Pin/Priority: chỉ sort mặc định `newest` (không áp dụng `price_asc`, `price_desc`, `best_selling`)?
  3. Có cho phép bật Pin/Priority khi sản phẩm đang `DRAFT`/`PENDING`/`INACTIVE`/`REJECTED` không? (Khuyến nghị: chặn, giống quy tắc Social không ưu tiên bài `HIDDEN`).

---

## 6. Thiết kế Admin Review Management

### 6.1. API đề xuất (`/api/v1/admin/reviews`)

| Method | Endpoint | Chức năng | Ghi chú |
|---|---|---|---|
| `GET` | `/api/v1/admin/reviews` | Liệt kê toàn bộ `ProductReview` hoặc `StoreReview` | Params: `reviewType` (`PRODUCT` \| `STORE`, bắt buộc hoặc mặc định `PRODUCT`), `status` (`VISIBLE` \| `HIDDEN` \| `DELETED`), `productId` / `storeId`, `userId`, `rating` (1..5), `keyword`, `page`, `size` (max 50). Batch load media/product/store/user tránh N+1. |
| `DELETE` | `/api/v1/admin/reviews/{reviewType}/{reviewId}` | Admin xóa mềm đánh giá (`DELETED`) | Body optional `{ reason }`. Lock `FOR UPDATE`, chặn nếu đã `DELETED` (`409 REVIEW_ALREADY_DELETED`), detach `MediaLink` (`PRODUCT_REVIEW` / `STORE_REVIEW`), đặt `status = DELETED`, ghi `review_moderation_logs` (`action = ADMIN_DELETE`). |
| `GET` | `/api/v1/admin/reviews/moderation-logs` | Xem lịch sử kiểm duyệt Review | Params: `reviewType`, `reviewId`, `actorUserId`, `targetAuthorUserId`, `action`, `page`, `size` (max 50). Batch load `actorName`, `targetAuthorName`. |

### 6.2. Hành vi bắt buộc của `ReviewStatus.DELETED`
- `[Đã xác minh từ source]` Toàn bộ query public & thống kê sao (`findPublicVisibleReviews`, `findVisibleRatingStatsByProductIdIn`, `findVisibleRatingCountsByProductId`, `findVisibleMediaStatsByProductId`, và tương ứng cho `StoreReviewRepository`) đều lọc `status = 'VISIBLE'`, nên review `DELETED` tự động:
  - Không hiển thị công khai.
  - Không tính vào điểm trung bình sao (`averageRating`) hay `reviewCount` hay media stats.
- `[Đề xuất thiết kế]` Ràng buộc chuyển trạng thái (State Machine):
  - `VISIBLE -> HIDDEN` (`HIDE` / `RESOLVE_REPORT_HIDE`): cho phép.
  - `HIDDEN -> VISIBLE` (`UNHIDE`): cho phép.
  - `VISIBLE | HIDDEN -> DELETED` (`ADMIN_DELETE`): cho phép; **một chiều**, không cho phép `UNHIDE` hoặc `HIDE` lại review đã `DELETED` (trả `409 REVIEW_ALREADY_DELETED`).
  - `DELETED -> DELETED`: trả `409 REVIEW_ALREADY_DELETED` (idempotent guard chống ghi log trùng & detach media trùng).
- **Xử lý Media khi Admin xóa đánh giá:**
  - Gọi `mediaLinkService.detachAllMediaForCascadeCleanup(reviewType == PRODUCT ? PRODUCT_REVIEW : STORE_REVIEW, List.of(reviewId))`.
  - Media đi qua `MediaDeleteOutbox` + `MediaReferenceSafetyService` như chuẩn hệ thống.
- **Xử lý `ReviewReport` đang `PENDING` & `ReviewReply`:**
  - `[Cần PO quyết định]`
    1. Khi Admin xóa (`DELETED`) một review đang có `ReviewReport` ở trạng thái `PENDING`, có tự động đóng các báo cáo `PENDING` liên quan (chuyển sang `RESOLVED_HIDDEN` hoặc thêm trạng thái mới) hay giữ nguyên để Admin xử lý riêng?
    2. Có giữ nguyên `ReviewReply` trong DB để đối chiếu (chỉ ẩn cùng review vì review không hiển thị công khai) hay xóa `ReviewReply`? (Khuyến nghị: giữ nguyên `ReviewReply` để bảo toàn dữ liệu đối chiếu).
    3. `AdminReviewModerationController.GET /api/v1/admin/reviews`: dùng `reviewType` bắt buộc (`PRODUCT` hoặc `STORE`) để phân trang ổn định tại DB (tránh merge hai bảng trong bộ nhớ Java) — PO xác nhận cách thiết kế này?
    4. `AdminReviewModerationController` khi gọi `HIDE`/`UNHIDE` với review đã `DELETED`: trả `409 REVIEW_ALREADY_DELETED` (thay vì `return null` như code hiện tại của `hideReview`/`unhideReview`).

---

## 7. Thiết kế Audit Log & Flyway Migration dự kiến (`V26`)

> **Lưu ý:** Không tạo file SQL trong task này. Đây là đặc tả để triển khai ở task Backend `ADMIN-PRODUCT-02A`.

### 7.1. Bảng mới `product_moderation_logs` (theo pattern `video_moderation_logs` của `V25`)
```sql
CREATE TABLE product_moderation_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  product_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  product_name_snapshot VARCHAR(255) NOT NULL,
  actor_user_id BIGINT NOT NULL,
  action VARCHAR(40) NOT NULL,
  before_state VARCHAR(500) NULL,
  after_state VARCHAR(500) NULL,
  reason VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  KEY idx_product_mod_logs_product (product_id, created_at),
  KEY idx_product_mod_logs_actor (actor_user_id, created_at),
  CONSTRAINT fk_product_mod_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users(id)
) ENGINE=InnoDB;
```
- **Không** đặt FK cứng `product_id -> products(id)` nếu muốn độc lập hoàn toàn với vòng đời sản phẩm (nhất quán với `video_moderation_logs`), hoặc có thể đặt FK vì `products` chỉ soft delete. Không cần đặt `ON DELETE CASCADE`.
- Enum Java `ProductModerationAction`: `UPDATE_STATUS`, `ADMIN_DELETE_PRODUCT`, `PIN_PRODUCT`, `UNPIN_PRODUCT`, `UPDATE_PRIORITY`, `RESET_PRIORITY`.

### 7.2. Mở rộng bảng `products` (chỉ khi PO phê duyệt Pin/Priority cho Product)
```sql
ALTER TABLE products
  ADD COLUMN is_pinned TINYINT(1) NOT NULL DEFAULT 0 AFTER status,
  ADD COLUMN priority_level INT NOT NULL DEFAULT 0 AFTER is_pinned,
  ADD COLUMN priority_until DATETIME(3) NULL AFTER priority_level,
  ADD COLUMN priority_updated_at DATETIME(3) NULL AFTER priority_until,
  ADD COLUMN priority_updated_by BIGINT NULL AFTER priority_updated_at,
  ADD KEY idx_products_feed_priority (status, deleted_at, is_pinned, priority_level, priority_until, created_at, id),
  ADD CONSTRAINT fk_products_priority_updated_by FOREIGN KEY (priority_updated_by) REFERENCES users(id),
  ADD CONSTRAINT chk_products_priority_level CHECK (priority_level >= 0 AND priority_level <= 1000);
```

### 7.3. Mở rộng ENUM cho Review
```sql
ALTER TABLE reviews
  MODIFY COLUMN status ENUM('VISIBLE','HIDDEN','DELETED') NOT NULL DEFAULT 'VISIBLE';

ALTER TABLE store_reviews
  MODIFY COLUMN status ENUM('VISIBLE','HIDDEN','DELETED') NOT NULL DEFAULT 'VISIBLE';

ALTER TABLE review_moderation_logs
  MODIFY COLUMN action ENUM('HIDE','UNHIDE','RESOLVE_REPORT_HIDE','DISMISS_REPORT','ADMIN_DELETE') NOT NULL;
```
- **Impact & Rollback:** Tương thích ngược hoàn toàn với dữ liệu cũ (chỉ thêm giá trị mới vào cuối ENUM). Nếu cần rollback trước khi có dữ liệu `DELETED`/`ADMIN_DELETE`, chỉ cần revert `ALTER TABLE` về danh sách ENUM cũ; không được rollback nếu DB đã chứa bản ghi `DELETED`.

---

## 8. Security, Transaction, Concurrency & Idempotency

- **Security:**
  - Gắn `@PreAuthorize("hasRole('ADMIN')")` cho cả `AdminProductController` và `AdminReviewModerationController`.
  - Không trả `storageKey`, `uploadToken`, `claimToken`, hay signed URL nội bộ trong bất kỳ DTO Admin nào.
- **Transaction:**
  - Toàn bộ thao tác mutate (đổi trạng thái, xóa mềm sản phẩm/đánh giá, cập nhật/reset Pin/Priority), detach `MediaLink`, và ghi log kiểm duyệt phải nằm trong cùng một `@Transactional`. Nếu bất kỳ bước nào lỗi -> rollback đồng bộ (không để mất `MediaLink` hoặc có log giả).
- **Concurrency & Locking:**
  - `AdminProduct`: luôn lock `Product` bằng `productRepository.lockByIdForUpdate(id)` (`SELECT ... FOR UPDATE`).
  - `AdminReview`: luôn lock `ProductReview`/`StoreReview` bằng `lockByIdForUpdate(id)`. Nếu xử lý kèm `ReviewReport`, giữ đúng thứ tự khóa `Review -> ReviewReport` (tránh AB-BA deadlock).
  - Detach Media: `MediaLinkService.detachAllMediaForCascadeCleanup` đã lock `media_files` theo `id ASC`.
- **Idempotency:**
  - Xóa lặp lại `Product` đã `deletedAt != null` -> `409 PRODUCT_ALREADY_DELETED`.
  - Xóa lặp lại `Review` đã `status == DELETED` -> `409 REVIEW_ALREADY_DELETED`.
  - `HIDE`/`UNHIDE` trên review `DELETED` -> `409 REVIEW_ALREADY_DELETED`.
  - Giới hạn `size` tối đa `50` ở mọi Admin Read API, tie-breaker ổn định theo `id DESC`.

---

## 9. Test Matrix dự kiến (cho `ADMIN-PRODUCT-02A` / `ADMIN-PRODUCT-03`)

| Nhóm kiểm thử | Kịch bản bắt buộc |
|---|---|
| **Security** | `CUSTOMER` và `SELLER` bị `403` trên toàn bộ `/api/v1/admin/products/**` và `/api/v1/admin/reviews/**`; `ADMIN` truy cập thành công; actor lấy từ JWT chứ không từ body. |
| **Product Read** | Filter `status`, `storeId`, `categoryId`, `keyword` (tên/SKU/store), `includeDeleted=true/false`, `pinnedOnly`, pagination ổn định `size <= 50`; detail trả đúng variants/images/mediaImages an toàn không lộ token. |
| **Product Status** | Đổi trạng thái ghi `product_moderation_logs`; đổi trạng thái trên sản phẩm đã xóa mềm trả `409 PRODUCT_ALREADY_DELETED` (không khôi phục). |
| **Product Soft Delete & Media** | Xóa mềm set `deletedAt`, `status=INACTIVE`, reset Pin/Priority, detach `MediaLink(PRODUCT)` -> tạo `MediaDeleteOutbox(PENDING)`; nếu `order_items.product_image` còn tham chiếu thì Safety Gate chuyển `RETAIN_SNAPSHOT`; nếu `product_images.image_url` còn tham chiếu thì `ABORT_REFERENCED`; nếu còn `MediaLink` nơi khác thì giữ `ATTACHED`; không xóa `products`/`product_variants`/`order_items`. |
| **Product Pin/Priority** | Validate `priorityLevel` `0..1000`, `priorityUntil > now`, reset về mặc định, hết hạn tự mất hiệu lực trong query `newest`, không ảnh hưởng `price_asc`/`price_desc`/`best_selling`. |
| **Review Read & Logs** | List `PRODUCT`/`STORE` review lọc `status` (`VISIBLE`/`HIDDEN`/`DELETED`), `rating`, `keyword`, `productId`/`storeId`; `moderation-logs` lọc `reviewType`/`reviewId`/`actorUserId`/`action` và batch load tên User. |
| **Review `DELETED` & Media** | Admin xóa chuyển `DELETED`, ẩn khỏi public API và **không tính vào `averageRating`/`reviewCount`**, giữ nguyên dòng DB + `review_moderation_logs`, detach `MediaLink(PRODUCT_REVIEW/STORE_REVIEW)` vào Outbox; xóa lặp lại trả `409`; `HIDE`/`UNHIDE` trên review `DELETED` trả `409`. |
| **Concurrency & Rollback** | Hai request Admin xóa cùng một Product/Review đồng thời: 1 thành công `200`, 1 nhận `409`, không ghi trùng log, không enqueue trùng Outbox; lỗi giữa transaction rollback toàn bộ. |

---

## 10. Rủi ro & Phương án giảm thiểu

1. **Rò rỉ xóa file ảnh cũ (`product_images` legacy):**
   - *Mức độ:* Trung bình. *Giảm thiểu:* Safety Gate hiện đã chặn `ABORT_REFERENCED` nếu URL còn trong `product_images`, tuyệt đối không xóa nhầm R2; chỉ cần ghi nhận rõ trong UI/tài liệu để Admin biết.
2. **Đơn hàng & Giỏ hàng chứa sản phẩm vừa xóa mềm:**
   - *Mức độ:* Thấp (đã có guard). *Giảm thiểu:* `ProductRepository.findActivePublicById` lọc `deletedAt IS NULL`; cần bổ sung test xác nhận checkout từ chối sản phẩm đã xóa mềm của Admin (vì `ProductService.deleteProduct` cũ đã có cùng semantics).
3. **Thay đổi MySQL ENUM (`reviews.status`, `store_reviews.status`, `review_moderation_logs.action`):**
   - *Mức độ:* Trung bình. *Giảm thiểu:* Dùng Flyway migration `V26` chỉ append giá trị mới vào cuối ENUM; kiểm chứng trực tiếp trên MariaDB local trong integration test.
4. **Hiệu năng query `keyword` + `Pin/Priority` trên bảng `products`:**
   - *Mức độ:* Thấp (MVP). *Giảm thiểu:* Thêm `idx_products_feed_priority` và dùng 2-step ID pagination hiện có (`searchPublicProductIdsNewest` -> `findWithDetailsByIdIn`).

---

## 11. Các quyết định còn cần PO duyệt trước khi code `ADMIN-PRODUCT-02A`

1. **Product Pin/Priority:** Có triển khai ngay trong `ADMIN-PRODUCT-02A` không, chỉ áp dụng cho sort `newest` (không ảnh hưởng `price_asc`/`price_desc`/`best_selling`), và có chặn ưu tiên sản phẩm không `ACTIVE`?
2. **Product Soft Delete – Variants & `product_images` legacy:**
   - Có giữ nguyên `ProductVariant.status` hay tự động set `INACTIVE`?
   - Có giữ nguyên các dòng `product_images` legacy (để Safety Gate bảo vệ file) hay xử lý xóa riêng?
3. **Review `DELETED` – `ReviewReport` đang `PENDING` & `ReviewReply`:**
   - Khi Admin xóa `DELETED` một review đang có báo cáo `PENDING`, có tự đóng các báo cáo `PENDING` không?
   - Giữ nguyên `ReviewReply` trong DB (khuyến nghị) hay xóa?
4. **Review List API:** Xác nhận dùng query param `reviewType=PRODUCT|STORE` phân trang độc lập từng bảng tại DB (không trộn 2 bảng trong bộ nhớ Java).

---

## 12. Lộ trình triển khai đề xuất

1. **`ADMIN-PRODUCT-01` (Task hiện tại):** Audit & Design Backend (`AWAITING PO REVIEW`).
2. **`ADMIN-PRODUCT-02A` (Backend):** Migration `V26`, `@PreAuthorize`, Product Read/Detail/Status/Soft Delete/Pin-Priority/Logs, Review Read/Delete(`DELETED`)/Logs, Integration Tests.
3. **`ADMIN-PRODUCT-02B` (Frontend):** Route `/admin/products`, mở rộng `/admin/reviews` (tab Tất cả đánh giá, Xóa `DELETED`, Nhật ký kiểm duyệt).
4. **`ADMIN-PRODUCT-03` (Verification):** Kiểm thử tích hợp Product/Review + Media Cleanup/R2 Safety + Browser/E2E.

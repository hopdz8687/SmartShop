# 13. Thiết kế chi tiết Product Review & Store Review (RV-01)

**Ngày lập:** 02/12/2026  
**Trạng thái tài liệu:** **DESIGN ONLY – Đang chờ chủ dự án duyệt trước khi tạo migration hoặc viết code**  
**Tham chiếu:** `AGENTS.md`, `SMARTSHOP_MEDIA_REVIEW_ROADMAP.md`, `docs/02-Requirements.md`, `docs/06-Database-Design.md`, `docs/12-Decision-Log.md` (ADR-019, ADR-020, ADR-026), kết quả audit `RV-00`, `V1__init_schema.sql`, `V4__add_return_requests_table.sql`, `V6__add_media_management.sql`.

> [!IMPORTANT]
> Tài liệu này phân tách rõ:
> - **[ĐÃ XÁC NHẬN]**: Quy tắc nghiệp vụ đã được chủ dự án chốt ở đề bài RV-01 và các ADR đã khóa.
> - **[ĐỀ XUẤT KỸ THUẬT]**: Thiết kế Schema V7, API Contract, Media/Statistics/Moderation đang chờ duyệt — **chưa phải quyết định chính thức**.
> - **[CÂU HỎI CÒN MỞ]**: Các điểm cần chủ dự án xác nhận trước khi sang `RV-02`.

---

## 1. Quy tắc nghiệp vụ

### 1.1. Product Review `[ĐÃ XÁC NHẬN]`
- Chỉ Customer sở hữu `OrderItem` (`orders.user_id = currentUserId`) mới được đánh giá khi `SellerOrder` chứa `OrderItem` đó ở trạng thái `DELIVERED`.
- Mỗi `OrderItem` có tối đa **một** Product Review.
- `rating` tổng thể từ `1` đến `5` sao, **bắt buộc**.
- `comment` **tùy chọn**.
- **Không** chấm sao riêng cho từng tiêu chí; 4 tiêu chí gợi ý hoàn toàn tùy chọn để hỗ trợ viết nhận xét:
  `Chất lượng sản phẩm`, `Đúng mô tả`, `Đóng gói sản phẩm`, `Giá trị so với giá tiền`.

### 1.2. Store Review `[ĐÃ XÁC NHẬN]`
- Chỉ Customer sở hữu `SellerOrder` (`orders.user_id = currentUserId`) mới được đánh giá Store tương ứng khi `SellerOrder` ở trạng thái `DELIVERED`.
- Mỗi `SellerOrder` có tối đa **một** Store Review.
- `rating` tổng thể từ `1` đến `5` sao, **bắt buộc**.
- `comment` **tùy chọn**.
- **Không** chấm sao riêng cho từng tiêu chí; 4 tiêu chí gợi ý hoàn toàn tùy chọn:
  `Tư vấn và hỗ trợ khách hàng`, `Thái độ phục vụ`, `Tốc độ xử lý đơn hàng`, `Đóng gói và chuẩn bị hàng`.

### 1.3. Quy tắc chung `[ĐÃ XÁC NHẬN]`
- Customer được chỉnh sửa Review của chính mình **không giới hạn số lần**; chỉnh sửa cập nhật bản ghi hiện có, không tạo bản ghi mới.
- Customer được xóa Review của chính mình.
- Khi Return/Refund (`return_requests`) đang xử lý trên `SellerOrder`, tạm khóa tạo/sửa Review.
- Seller Reply và Admin Moderation thuộc phạm vi MVP.
- Thống kê (Statistics) tính động bằng Backend query; chưa cần bảng/cột cache.
- Hỗ trợ ảnh và video qua Media module hiện có (`V6`).

---

## 2. Audit & Thiết kế Database (Đề xuất Migration V7)

### 2.1. Đối chiếu hiện trạng DDL V1–V6
- `V1__init_schema.sql` đã có bảng `reviews` (`id`, `user_id`, `product_id`, `order_item_id` `UNIQUE`, `rating` `1..5`, `comment`, `status ENUM('VISIBLE','HIDDEN')`, `created_at`, `updated_at`).
- `V1` chưa có bảng `store_reviews`, chưa có bảng/cột cho Seller Reply, Report và Moderation Audit.
- `V6__add_media_management.sql` đã có `media_files` và `media_links(media_id, entity_type, entity_id, display_order)` với `MediaEntityType.PRODUCT_REVIEW`, `MediaEntityType.STORE_REVIEW` — **tái sử dụng trực tiếp**, không tạo bảng `review_media` riêng.
- Không tạo bảng `review_criteria_ratings` vì không có điểm sao riêng từng tiêu chí `[ĐÃ XÁC NHẬN]`.

### 2.2. Thiết kế bảng & xử lý xóa / bảo toàn lịch sử `[ĐỀ XUẤT KỸ THUẬT]`
1. **Mở rộng bảng `reviews` (Product Review)**:
   - Bổ sung `edited_at DATETIME(3) NULL`, `deleted_at DATETIME(3) NULL`, `deleted_by_user_id BIGINT NULL`.
   - Mở rộng `status` từ `ENUM('VISIBLE','HIDDEN')` thành `ENUM('VISIBLE','HIDDEN','DELETED')` (hoặc `VARCHAR(20)` — giữ `ENUM` tương thích dữ liệu `V1` hiện có trên MariaDB/MySQL).
   - **Phân tích xóa Review & Unique Constraint**:
     - `reviews` hiện có `UNIQUE KEY uk_reviews_order_item (order_item_id)`.
     - **Đề xuất (Phương án A)**: Dùng soft-delete (`status = 'DELETED'`, `deleted_at`, `deleted_by_user_id`) và **giữ nguyên** `uk_reviews_order_item(order_item_id)` (tương tự `uk_store_reviews_seller_order(seller_order_id)`), nghĩa là sau khi xóa Review, Customer **không tạo lại** Review mới cho cùng `OrderItem`/`SellerOrder` để bảo toàn lịch sử kiểm duyệt và chống spam tạo-xóa liên tục.
     - **Phương án thay thế (Phương án B)**: Nếu chủ dự án muốn Customer được **đánh giá lại sau khi xóa**, không nên xóa `UNIQUE` mà cho phép `create` khôi phục/ghi đè bản ghi đang `DELETED` (hoặc dùng cột generated nullable `active_order_item_id` trên MariaDB 10.11). Cần chốt ở mục 9.
2. **Tạo bảng `store_reviews` (Store Review)**:
   - Cột: `id`, `user_id`, `store_id`, `seller_order_id` (`UNIQUE`), `rating` (`TINYINT UNSIGNED`, `CHECK(rating BETWEEN 1 AND 5)`), `comment` (`TEXT`), `status ENUM('VISIBLE','HIDDEN','DELETED')`, `edited_at`, `deleted_at`, `deleted_by_user_id`, `created_at`, `updated_at`.
   - Index: `uk_store_reviews_seller_order(seller_order_id)`, `idx_store_reviews_store_status_created(store_id, status, created_at)`, `idx_store_reviews_user(user_id)`.
3. **Tạo bảng `review_replies` (Seller Reply)**:
   - Lưu phản hồi của Seller cho cả Product Review và Store Review theo khóa `(review_type ENUM('PRODUCT','STORE'), review_id)` với `UNIQUE KEY uk_review_reply_target(review_type, review_id)` — mỗi Review có tối đa 1 phản hồi chính thức của Store; Seller được tạo/cập nhật/xóa phản hồi của chính Store mình; `store_id` & `seller_user_id` lưu tường minh để kiểm tra ownership và audit.
4. **Tạo bảng `review_reports` (Customer Report)**:
   - Lưu báo cáo vi phạm của Customer: `(review_type, review_id, reporter_user_id, reason_code, reason_detail, status ENUM('PENDING','RESOLVED_HIDDEN','DISMISSED'), handled_by_user_id, resolution_note, handled_at, created_at, updated_at)`.
   - `UNIQUE KEY uk_review_reports_unique_reporter(review_type, review_id, reporter_user_id)` (mỗi user báo cáo tối đa 1 lần cho 1 review; tránh spam).
5. **Tạo bảng `review_moderation_logs` (Moderation Audit Trail)**:
   - Lưu lịch sử mọi thao tác ẩn/hiện/xử lý báo cáo của Admin (`review_type`, `review_id`, `report_id` nullable, `actor_user_id`, `action`, `previous_status`, `new_status`, `reason`, `created_at`).

### 2.3. SQL dự kiến cho Migration V7 `[CHỈ LÀ ĐỀ XUẤT – KHÔNG TẠO FILE / KHÔNG CHẠY]`

```sql
-- Proposed V7__add_review_management.sql (DRAFT FOR REVIEW ONLY)
-- Compatible with MySQL 8 / MariaDB 10.11 (InnoDB, DATETIME(3))

ALTER TABLE reviews
  MODIFY COLUMN status ENUM('VISIBLE','HIDDEN','DELETED') NOT NULL DEFAULT 'VISIBLE',
  ADD COLUMN edited_at DATETIME(3) NULL AFTER status,
  ADD COLUMN deleted_at DATETIME(3) NULL AFTER edited_at,
  ADD COLUMN deleted_by_user_id BIGINT NULL AFTER deleted_at,
  ADD CONSTRAINT fk_reviews_deleted_by FOREIGN KEY (deleted_by_user_id) REFERENCES users(id);

CREATE TABLE store_reviews (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  seller_order_id BIGINT NOT NULL,
  rating TINYINT UNSIGNED NOT NULL,
  comment TEXT NULL,
  status ENUM('VISIBLE','HIDDEN','DELETED') NOT NULL DEFAULT 'VISIBLE',
  edited_at DATETIME(3) NULL,
  deleted_at DATETIME(3) NULL,
  deleted_by_user_id BIGINT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_store_reviews_seller_order (seller_order_id),
  KEY idx_store_reviews_store_status_created (store_id, status, created_at),
  KEY idx_store_reviews_user (user_id),
  CONSTRAINT fk_store_reviews_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_store_reviews_store FOREIGN KEY (store_id) REFERENCES stores(id),
  CONSTRAINT fk_store_reviews_seller_order FOREIGN KEY (seller_order_id) REFERENCES seller_orders(id),
  CONSTRAINT fk_store_reviews_deleted_by FOREIGN KEY (deleted_by_user_id) REFERENCES users(id),
  CONSTRAINT chk_store_reviews_rating CHECK (rating BETWEEN 1 AND 5)
) ENGINE=InnoDB;

CREATE TABLE review_replies (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  review_type ENUM('PRODUCT','STORE') NOT NULL,
  review_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  seller_user_id BIGINT NOT NULL,
  reply_text VARCHAR(2000) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_review_reply_target (review_type, review_id),
  KEY idx_review_replies_store (store_id),
  CONSTRAINT fk_review_replies_store FOREIGN KEY (store_id) REFERENCES stores(id),
  CONSTRAINT fk_review_replies_seller FOREIGN KEY (seller_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE review_reports (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  review_type ENUM('PRODUCT','STORE') NOT NULL,
  review_id BIGINT NOT NULL,
  reporter_user_id BIGINT NOT NULL,
  reason_code ENUM('SPAM','OFFENSIVE','FAKE_REVIEW','INAPPROPRIATE_MEDIA','OTHER') NOT NULL,
  reason_detail VARCHAR(1000) NULL,
  status ENUM('PENDING','RESOLVED_HIDDEN','DISMISSED') NOT NULL DEFAULT 'PENDING',
  handled_by_user_id BIGINT NULL,
  resolution_note VARCHAR(1000) NULL,
  handled_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_review_reports_unique_reporter (review_type, review_id, reporter_user_id),
  KEY idx_review_reports_status_created (status, created_at),
  KEY idx_review_reports_target (review_type, review_id),
  CONSTRAINT fk_review_reports_reporter FOREIGN KEY (reporter_user_id) REFERENCES users(id),
  CONSTRAINT fk_review_reports_handler FOREIGN KEY (handled_by_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE review_moderation_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  review_type ENUM('PRODUCT','STORE') NOT NULL,
  review_id BIGINT NOT NULL,
  report_id BIGINT NULL,
  actor_user_id BIGINT NOT NULL,
  action ENUM('HIDE','UNHIDE','RESOLVE_REPORT_HIDE','DISMISS_REPORT') NOT NULL,
  previous_status VARCHAR(20) NOT NULL,
  new_status VARCHAR(20) NOT NULL,
  reason VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_review_mod_logs_target_created (review_type, review_id, created_at),
  CONSTRAINT fk_review_mod_logs_report FOREIGN KEY (report_id) REFERENCES review_reports(id),
  CONSTRAINT fk_review_mod_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users(id)
) ENGINE=InnoDB;
```

> **Lưu ý mapping Java (ADR-020)**: Toàn bộ `BIGINT` map sang `Long`, enum map `@Enumerated(EnumType.STRING)`.

---

## 3. Seller Reply & Admin Moderation `[ĐỀ XUẤT KỸ THUẬT]`

| Chức năng | Quyền hạn | Quy tắc & Audit Trail |
|---|---|---|
| **Seller Reply** | Chỉ `SELLER` sở hữu `Store` của Review (`review.product.store.user.id == actorUserId` hoặc `storeReview.store.user.id == actorUserId`) | Chỉ phản hồi Review ở trạng thái `VISIBLE`; không sửa `rating`/`comment`/`media` của Customer; Seller có thể sửa/xóa phản hồi của chính mình. |
| **Customer Report** | `CUSTOMER` đã đăng nhập (không cho tự report Review của chính mình) | Chỉ report Review đang `VISIBLE`. Tạo row `review_reports` với `status = PENDING`. |
| **Admin Moderation** | `ADMIN` | Ẩn (`VISIBLE → HIDDEN`) / Hiện (`HIDDEN → VISIBLE`) Review kèm `reason`; xử lý `review_reports` (`PENDING → RESOLVED_HIDDEN` kèm ẩn Review, hoặc `PENDING → DISMISSED` giữ nguyên Review). Mọi thao tác ghi `review_moderation_logs`. Không cho Admin sửa/khôi phục Review đã `DELETED` bởi Customer. |
| **Hiển thị công khai & Thống kê** | `PUBLIC` | Chỉ Review `status = VISIBLE` được hiển thị công khai và tính trong Statistics. Review `HIDDEN` chỉ Admin (và chủ Review / Seller liên quan nếu cần) thấy trạng thái ẩn; không tính vào điểm trung bình. |

---

## 4. Ma trận ảnh hưởng Return/Refund (Đối chiếu ADR-026 & `ReturnRequestStatus`)

Theo `ADR-026` và [ReturnRequestStatus.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/returns/entity/ReturnRequestStatus.java#L3-L12), một `ReturnRequest` áp dụng cho **toàn bộ `SellerOrder`**. Do đó, cả **Store Review** (theo `sellerOrderId`) và **Product Review** (theo `orderItemId` thuộc `SellerOrder`) đều phải khóa `SellerOrder` và kiểm tra trạng thái `ReturnRequest` mới nhất / đang hiệu lực trên `SellerOrder` đó:

| Trạng thái `ReturnRequest` trên `SellerOrder` | Ý nghĩa nghiệp vụ (ADR-026) | Tạo Review | Sửa Review | Xóa Review `[ĐỀ XUẤT]` |
|---|---|---|---|---|
| **Chưa có `ReturnRequest`** | Đơn `DELIVERED` bình thường | Cho phép | Cho phép | Cho phép |
| `REQUESTED` | Đang chờ Seller duyệt trả hàng | **Khóa (`409`)** | **Khóa (`409`)** | Cho phép (hoặc Khóa — cần chốt) |
| `APPROVED` | Đã duyệt trả hàng, chờ gửi hàng hoàn | **Khóa (`409`)** | **Khóa (`409`)** | Cho phép (hoặc Khóa — cần chốt) |
| `DISPUTED` | Đang khiếu nại lên Admin | **Khóa (`409`)** | **Khóa (`409`)** | Cho phép (hoặc Khóa — cần chốt) |
| `RETURN_SHIPPED` | Khách đã gửi hàng hoàn chiều về | **Khóa (`409`)** | **Khóa (`409`)** | Cho phép (hoặc Khóa — cần chốt) |
| `RETURN_RECEIVED` | Shop/Admin đã nhận hàng hoàn, chờ hoàn tiền | **Khóa (`409`)** | **Khóa (`409`)** | Cho phép (hoặc Khóa — cần chốt) |
| `REFUNDED` | Đã hoàn tiền toàn bộ `SellerOrder` (kết thúc) | **Cần chốt** (Đề xuất: **Khóa**, vì đơn đã hoàn tiền) | **Cần chốt** (Đề xuất: **Khóa**) | Cho phép |
| `REJECTED` | Yêu cầu trả hàng bị từ chối (chưa khiếu nại hoặc Admin giữ từ chối) | Cho phép | Cho phép | Cho phép |
| `CANCELLED` | Khách đã hủy yêu cầu trả hàng | Cho phép | Cho phép | Cho phép |

> Ghi chú concurrency: Khi tạo/sửa Review, luôn `lockByIdForUpdate(sellerOrderId)` trước khi kiểm tra `SellerOrder.status == DELIVERED` và `ReturnRequest` đang hoạt động để tránh race condition với `ReturnService.createReturnRequest()` (vốn cũng khóa `sellerOrderRepository.lockByIdForUpdate(sellerOrderId)`).

---

## 5. API Contract `[ĐỀ XUẤT KỸ THUẬT – CHỜ DUYỆT]`

Tất cả response bọc trong `ApiResponse<T>` hiện có.

### 5.1. Public Review Listing & Statistics
- **`GET /api/v1/products/{productId}/reviews`** (`PUBLIC`)
  - Query params: `rating` (`1..5`, optional), `mediaFilter` (`ALL` | `IMAGE` | `VIDEO` | `IMAGE_AND_VIDEO`, default `ALL`), `hasComment` (`Boolean`, optional), `sort` (`newest`, default `newest`), `page` (`0`), `size` (`10`, max `50`).
  - Response: `Page<ProductReviewResponse>` (`id`, `productId`, `orderItemId`, `authorName`, `authorAvatarUrl`, `variantDescription`, `rating`, `comment`, `edited`, `editedAt`, `createdAt`, `media[]`, `sellerReply`).
- **`GET /api/v1/products/{productId}/reviews/summary`** (`PUBLIC`)
  - Response: `ReviewSummaryResponse` (`averageRating`, `totalVisibleReviews`, `ratingCounts` `{1..5}`, `withImageCount`, `withVideoCount`, `withImageAndVideoCount`).
- **`GET /api/v1/stores/{storeId}/reviews`** (`PUBLIC`) — filter/pagination tương tự cho Store Review (`Page<StoreReviewResponse>`).
- **`GET /api/v1/stores/{storeId}/reviews/summary`** (`PUBLIC`) — `ReviewSummaryResponse`.

### 5.2. Customer Product & Store Review CRUD + Order Eligibility
- **`POST /api/v1/reviews/products`** (`CUSTOMER`)
  - Request: `{ orderItemId (required), rating (1..5, required), comment (max 2000, optional), mediaIds (optional, <= 6) }`.
  - Validation & Errors: `401` chưa đăng nhập; `403 ACCESS_DENIED` không sở hữu `OrderItem`; `404 ORDER_ITEM_NOT_FOUND`; `409 INVALID_ORDER_STATE` (`SellerOrder != DELIVERED`), `409 REVIEW_LOCKED_BY_RETURN` (có Return đang xử lý), `409 REVIEW_ALREADY_EXISTS` (`uk_reviews_order_item` / đã có review); `400 VALIDATION_ERROR` (`rating` ngoài `1..5`, media sai owner/status/purpose/limit).
  - Response: `201 Created` (`ProductReviewResponse`).
- **`PUT /api/v1/reviews/products/{reviewId}`** (`CUSTOMER`)
  - Request: `{ rating (1..5, required), comment (optional), mediaIds (optional, danh sách media cuối cùng sau khi chỉnh sửa) }`.
  - Errors: `401`, `403` không phải tác giả, `404` không tồn tại hoặc đã `DELETED`, `409 REVIEW_HIDDEN` (không cho sửa review đã bị Admin ẩn — cần chốt) hoặc `409 REVIEW_LOCKED_BY_RETURN`.
- **`DELETE /api/v1/reviews/products/{reviewId}`** (`CUSTOMER`)
  - Soft delete (`status = DELETED`), detach media an toàn qua `MediaLinkService.detachMedia()`. Errors: `401`, `403`, `404`.
- **`POST /api/v1/reviews/stores`** (`CUSTOMER`), **`PUT /api/v1/reviews/stores/{reviewId}`** (`CUSTOMER`), **`DELETE /api/v1/reviews/stores/{reviewId}`** (`CUSTOMER`): đối xứng hoàn toàn theo `sellerOrderId`.
- **`GET /api/v1/orders/{orderId}/review-status`** (`CUSTOMER`) *(hoặc tích hợp tóm tắt vào detail đơn hàng)*: Trả về trạng thái đã đánh giá / có thể đánh giá của từng `SellerOrder` và `OrderItem` thuộc đơn hàng để UI `OrderDetailPage` hiển thị nút "Đánh giá" / "Sửa đánh giá" / "Đang khóa do trả hàng".

### 5.3. Seller Reply
- **`PUT /api/v1/seller/reviews/{reviewType}/{reviewId}/reply`** (`SELLER`, `reviewType = PRODUCT | STORE`)
  - Request: `{ replyText (NotBlank, max 2000) }`.
  - Errors: `401`, `403` không sở hữu Store của Review, `404` Review không tồn tại hoặc `DELETED`, `409 REVIEW_NOT_VISIBLE` nếu Review bị `HIDDEN`.
- **`DELETE /api/v1/seller/reviews/{reviewType}/{reviewId}/reply`** (`SELLER`) — xóa phản hồi của chính Store.

### 5.4. Customer Report & Admin Moderation
- **`POST /api/v1/reviews/{reviewType}/{reviewId}/reports`** (`CUSTOMER`)
  - Request: `{ reasonCode (SPAM|OFFENSIVE|FAKE_REVIEW|INAPPROPRIATE_MEDIA|OTHER), reasonDetail (max 1000, optional) }`.
  - Errors: `401`, `403` tự report Review của mình, `404` Review không tồn tại/không `VISIBLE`, `409 REPORT_ALREADY_EXISTS` đã report Review này.
- **`GET /api/v1/admin/reviews/reports`** (`ADMIN`) — danh sách báo cáo phân trang theo `status` (`PENDING`, `RESOLVED_HIDDEN`, `DISMISSED`).
- **`PUT /api/v1/admin/reviews/reports/{reportId}`** (`ADMIN`) — xử lý báo cáo (`action: RESOLVE_HIDE | DISMISS`, `resolutionNote`).
- **`PUT /api/v1/admin/reviews/{reviewType}/{reviewId}/moderation`** (`ADMIN`) — ẩn/hiện trực tiếp (`action: HIDE | UNHIDE`, `reason`), ghi `review_moderation_logs`.

---

## 6. Media Integration `[ĐỀ XUẤT KỸ THUẬT]`

- **Tái sử dụng hoàn toàn V6 + `MediaLinkService` + `MediaUploader`**:
  - Upload trước qua `POST /api/v1/media/upload` với `purpose = PRODUCT_REVIEW` hoặc `STORE_REVIEW`.
  - `MediaValidationService` đã gán `MediaVisibility.PUBLIC`, cho phép `IMAGE` (<= 5 MB) và `VIDEO` (<= 50 MB).
  - `MediaLinkService` cần mở khóa `PRODUCT_REVIEW` và `STORE_REVIEW` (lock bản ghi review `FOR UPDATE`, xác minh `review.user.id == actorUserId`, giới hạn **tối đa 5 ảnh + 1 video** mỗi Review đã có sẵn ở `maxAllowedForPurposeAndType()`).
- **Chống tin tưởng dữ liệu Client**: Backend chỉ nhận `mediaIds`, không nhận URL hay visibility từ Frontend; kiểm tra `owner = currentUserId`, `status = PENDING_ATTACH`, `purpose` khớp `entityType` (`PRODUCT_REVIEW` / `STORE_REVIEW`).
- **Sửa Review (`PUT`)**:
  - So sánh danh sách `mediaIds` hiện tại trên `media_links` và `mediaIds` mới trong request:
    - ID bị bỏ ra → gọi `MediaLinkService.detachMedia(...)` (xóa link, chuyển `PENDING_DELETE` + `MediaDeleteOutbox` nếu không còn reference).
    - ID mới thêm → gọi `MediaLinkService.attachMedia(...)` (chuyển `PENDING_ATTACH → ATTACHED`).
    - Cập nhật `display_order` theo thứ tự mới.
- **Ẩn (`HIDDEN`) vs Xóa mềm (`DELETED`)**:
  - Khi Admin ẩn Review (`HIDDEN`): **giữ nguyên `media_links` và file R2** (chỉ lọc không hiển thị công khai), để nếu Admin `UNHIDE` về `VISIBLE` thì ảnh/video không bị mất.
  - Khi Customer xóa mềm Review (`DELETED`): gọi `MediaLinkService.detachMedia(...)` cho toàn bộ media đang gắn với Review đó để đưa vào `MediaDeleteOutbox` dọn dẹp R2 an toàn nếu không còn entity nào tham chiếu.

---

## 7. Review Statistics Design `[ĐỀ XUẤT KỸ THUẬT]`

- **Chỉ tiêu trả về** (`ReviewSummaryResponse`):
  - `averageRating`: làm tròn 1 chữ số thập phân (hoặc `0.0` nếu chưa có review).
  - `totalVisibleReviews`: tổng số review có `status = 'VISIBLE'`.
  - `ratingCounts`: map số lượng cho từng mức `1`, `2`, `3`, `4`, `5`.
  - `withImageCount`, `withVideoCount`, `withImageAndVideoCount`.
- **Chiến lược query (không N+1, không tính ở Frontend)**:
  - Dùng 1–2 aggregate query (`GROUP BY rating` + `COUNT` với `EXISTS` trên `media_links` & `media_files`) lọc `status = 'VISIBLE'` cho `product_id` hoặc `store_id`.
  - Khi lọc `mediaFilter` trên danh sách phân trang (`ALL`, `IMAGE`, `VIDEO`, `IMAGE_AND_VIDEO`), dùng `EXISTS` subquery trên `media_links` + `media_files` ở tầng DB và batch-load `media_links` + `review_replies` cho các `reviewId` trong trang hiện tại (`IN (:reviewIds)`), đảm bảo không N+1 và phân trang chính xác.

---

## 8. Test Plan (Dự kiến cho RV-02 → RV-07)

1. **Ownership & Authorization**: Customer khác không thể tạo/sửa/xóa Review của người khác (`403`); Seller khác không thể reply Review của Store khác (`403`); Customer/Seller không gọi được API Admin (`403`); chưa đăng nhập nhận `401`.
2. **Delivery Condition (`DELIVERED`)**: Từ chối (`409`) tạo Review khi `SellerOrder` là `PENDING`/`CONFIRMED`/`PROCESSING`/`SHIPPED`/`CANCELLED`; chỉ cho phép khi `DELIVERED`.
3. **Duplicate Review**: Tạo lần 2 cho cùng `orderItemId` hoặc `sellerOrderId` bị từ chối (`409`).
4. **Create / Edit / Delete**: Tạo hợp lệ (có và không có `comment`/`mediaIds`), sửa cập nhật chính bản ghi hiện có + cập nhật `editedAt`, xóa mềm chuyển `DELETED` và không còn xuất hiện trong public list/summary.
5. **ReturnRequest Locking**: Ma trận trạng thái — khóa tạo/sửa khi có `ReturnRequest` ở `REQUESTED`, `APPROVED`, `DISPUTED`, `RETURN_SHIPPED`, `RETURN_RECEIVED`; mở lại khi `CANCELLED` hoặc `REJECTED`.
6. **Media Attach/Detach & Ownership**: Chặn gắn media của user khác (`403`), sai purpose (`PRODUCT_IMAGE` vào review -> `400`), vượt quá 5 ảnh hoặc 1 video (`400`); khi sửa gỡ ảnh hoặc xóa review thì media tách link và vào `MediaDeleteOutbox`.
7. **Seller Reply**: Seller phản hồi Review `VISIBLE` của Store mình thành công, không làm thay đổi `rating`/`comment` của Customer; chặn reply khi Review `HIDDEN`.
8. **Customer Report & Admin Moderation**: Customer report Review `VISIBLE`; chặn report trùng (`409`) và tự report (`403`); Admin ẩn/hiện & xử lý report có ghi `review_moderation_logs`.
9. **Statistics, Filter & Pagination**: Kiểm tra phân trang, lọc `rating`, `hasComment`, `IMAGE`, `VIDEO`, `IMAGE_AND_VIDEO`, và đảm bảo Review `HIDDEN`/`DELETED` bị loại khỏi cả list lẫn statistics.
10. **Concurrent Create Review**: Hai request song song tạo Review trên cùng `orderItemId` hoặc `sellerOrderId` — chỉ 1 request thành công (`201`), request còn lại nhận `409` (không bị `500` do `DataIntegrityViolationException` chưa bắt).

---

## 9. Câu hỏi còn mở cần chủ dự án chốt trước RV-02

1. **Đánh giá lại sau khi xóa**: Khi Customer xóa Review của mình (`DELETED`), có cho phép tạo Review mới cho cùng `OrderItem`/`SellerOrder` đó nữa không? *(Đề xuất: Không, giữ `UNIQUE` để chống spam).*
2. **Trạng thái `ReturnRequest = REFUNDED`**: Khi đơn đã hoàn tiền xong (`REFUNDED`), Customer có còn được tạo/sửa Review không? *(Đề xuất: Khóa tạo/sửa vì giao dịch đã hoàn tiền).*
3. **Quyền xóa Review khi đang có ReturnRequest**: Khi Return đang xử lý (`REQUESTED`..`RETURN_RECEIVED`), ngoài khóa tạo/sửa thì có khóa luôn **Xóa** Review không?
4. **Sửa Review bị Admin ẩn (`HIDDEN`)**: Khi Admin đã ẩn Review vi phạm, Customer có được sửa để tự hiển thị lại không? *(Đề xuất: Khóa sửa khi `HIDDEN`, chỉ Admin `UNHIDE`).*
5. **Seller Reply**: Một Review chỉ cho Seller phản hồi 1 lần (có thể sửa phản hồi) hay nhiều lần?

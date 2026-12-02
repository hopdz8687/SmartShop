# 13. Thiết kế chi tiết Product Review & Store Review (RV-01 – Bản sửa đổi)

**Ngày cập nhật:** 02/12/2026  
**Trạng thái tài liệu:** **DESIGN ONLY – Đang chờ chủ dự án duyệt thiết kế sửa đổi trước khi sang RV-02**  
**Tham chiếu:** `AGENTS.md`, `SMARTSHOP_MEDIA_REVIEW_ROADMAP.md`, `docs/02-Requirements.md`, `docs/06-Database-Design.md`, `docs/12-Decision-Log.md` (ADR-019, ADR-020, ADR-026), kết quả audit `RV-00`, `V1__init_schema.sql`, `V4__add_return_requests_table.sql`, `V6__add_media_management.sql`.

> [!IMPORTANT]
> Tài liệu này phân tách rõ:
> - **[ĐÃ XÁC NHẬN]**: Quy tắc nghiệp vụ đã được chủ dự án chốt cho RV-01.
> - **[ĐỀ XUẤT KỸ THUẬT]**: Thiết kế Schema V7, API Contract, Hard Delete ordering, Moderation Logs, Media & Statistics đang chờ duyệt — **chưa phải quyết định chính thức**.

---

## 1. Quyết định nghiệp vụ đã được chủ dự án xác nhận `[ĐÃ XÁC NHẬN]`

### 1.1. Product Review
- Chỉ Customer sở hữu `OrderItem` (`orders.user_id = currentUserId`) được đánh giá khi `SellerOrder` chứa `OrderItem` đó ở trạng thái `DELIVERED`.
- Mỗi `OrderItem` có tối đa **một** Product Review đang tồn tại.
- `rating` tổng thể `1–5` sao, **bắt buộc**; `comment` **tùy chọn**.
- Không chấm sao riêng cho từng tiêu chí; 4 tiêu chí gợi ý hoàn toàn tùy chọn để hỗ trợ viết nhận xét:
  `Chất lượng sản phẩm`, `Đúng mô tả`, `Đóng gói sản phẩm`, `Giá trị so với giá tiền`.

### 1.2. Store Review
- Chỉ Customer sở hữu `SellerOrder` (`orders.user_id = currentUserId`) được đánh giá Store tương ứng khi `SellerOrder` ở trạng thái `DELIVERED`.
- Mỗi `SellerOrder` có tối đa **một** Store Review đang tồn tại.
- `rating` tổng thể `1–5` sao, **bắt buộc**; `comment` **tùy chọn**.
- Không chấm sao riêng từng tiêu chí; 4 tiêu chí gợi ý hoàn toàn tùy chọn:
  `Tư vấn và hỗ trợ khách hàng`, `Thái độ phục vụ`, `Tốc độ xử lý đơn hàng`, `Đóng gói và chuẩn bị hàng`.

### 1.3. Quy tắc chung đã chốt
1. Customer xóa Review bằng **HARD DELETE** – xóa vĩnh viễn bản ghi Review.
2. Sau khi xóa, Customer **được phép tạo Review mới** cho cùng `OrderItem`/`SellerOrder` nếu vẫn đáp ứng điều kiện nghiệp vụ.
3. Customer được sửa Review của chính mình không giới hạn số lần; chỉnh sửa cập nhật bản ghi hiện có, không tạo bản ghi mới.
4. Mỗi Review có tối đa **một Seller Reply** chính thức. Seller được sửa phản hồi không giới hạn số lần.
5. Review mới tạo mặc định có trạng thái `VISIBLE`. Admin chỉ ẩn Review (`HIDDEN`) khi có vi phạm hoặc sau khi xử lý báo cáo; Admin có thể khôi phục Review (`UNHIDE` về `VISIBLE`).
6. Khi `ReturnRequest` đang xử lý: **khóa tạo/sửa** Review nhưng **vẫn cho phép Customer xóa** Review của mình.
7. Khi `ReturnRequest = REFUNDED`: **khóa tạo/sửa** Review.
8. Review đang ở trạng thái `HIDDEN` **không được Customer chỉnh sửa**; chỉ Admin có quyền quyết định `UNHIDE`.
9. Statistics tính động bằng Backend query, chưa sử dụng cache.
10. Product Review và Store Review sử dụng Media module hiện tại (`V6`).

---

## 2. Thiết kế Database & Hard Delete (Đề xuất Migration V7)

### 2.1. Đối chiếu hiện trạng DDL V1–V6
- `V1__init_schema.sql` đã có bảng `reviews` (`id`, `user_id`, `product_id`, `order_item_id`, `rating` `1..5`, `comment`, `status ENUM('VISIBLE','HIDDEN')`, `created_at`, `updated_at`, `UNIQUE KEY uk_reviews_order_item(order_item_id)`).
- `V6__add_media_management.sql` đã có `media_files` và `media_links(media_id, entity_type, entity_id, display_order)` với `MediaEntityType.PRODUCT_REVIEW`, `MediaEntityType.STORE_REVIEW` — **tái sử dụng trực tiếp**, không tạo bảng `review_media` riêng.
- Không tạo bảng `review_criteria_ratings` vì không có điểm sao riêng từng tiêu chí `[ĐÃ XÁC NHẬN]`.

### 2.2. Thiết kế Hard Delete & Unique Constraint cho phép đánh giá lại `[ĐỀ XUẤT KỸ THUẬT]`
1. **Không dùng soft-delete**:
   - Không thêm `status = DELETED`, `deleted_at` hay `deleted_by_user_id` trên `reviews` và `store_reviews`.
   - `reviews` giữ nguyên `status ENUM('VISIBLE','HIDDEN') NOT NULL DEFAULT 'VISIBLE'` và chỉ bổ sung `edited_at DATETIME(3) NULL` (để hiển thị dấu hiệu đã chỉnh sửa khi Customer cập nhật nội dung/sao).
   - `store_reviews` tạo mới với `status ENUM('VISIBLE','HIDDEN') NOT NULL DEFAULT 'VISIBLE'` và `edited_at DATETIME(3) NULL`.
2. **UNIQUE Constraint & Đánh giá lại**:
   - `reviews` giữ `UNIQUE KEY uk_reviews_order_item (order_item_id)`.
   - `store_reviews` đặt `UNIQUE KEY uk_store_reviews_seller_order (seller_order_id)`.
   - Vì `DELETE` xóa vĩnh viễn dòng trong `reviews`/`store_reviews` (Hard Delete), tại mọi thời điểm chỉ có tối đa 1 bản ghi Review cho mỗi `OrderItem`/`SellerOrder`; sau khi xóa, ràng buộc `UNIQUE` không còn dòng cũ nên Customer có thể tạo Review mới nếu vẫn đủ điều kiện nghiệp vụ.
3. **Xử lý Seller Reply, Reports và bảo toàn Moderation Logs**:
   - `review_replies` và `review_reports` gắn với Review qua `(review_type, review_id)` và **được xóa cùng transaction** khi Customer Hard Delete Review gốc (vì Review gốc không còn tồn tại).
   - **Bảo toàn `review_moderation_logs`**: Bảng `review_moderation_logs` lưu lịch sử kiểm duyệt của Admin không sử dụng `ON DELETE CASCADE`.
     - Khóa ngoại `fk_review_mod_logs_report` dùng `ON DELETE SET NULL` (khi `review_reports` bị xóa do Hard Delete Review, cột `report_id` trong log tự chuyển `NULL`, dòng log vẫn được giữ nguyên).
     - `review_moderation_logs` không gắn FK cứng tới `reviews`/`store_reviews` (vì đa hình `review_type` + `review_id`) và lưu thêm `target_author_user_id` (`FK -> users(id)`) để giữ đầy đủ dấu vết audit ngay cả khi Review gốc đã bị Hard Delete.
4. **Thứ tự xử lý Hard Delete an toàn với `MediaLinkService` và concurrency**:
   - `MediaLinkService.detachMedia(actorUserId, entityType, entityId, mediaIds)` hiện có yêu cầu entity đích phải còn tồn tại trong DB để gọi `lockAndAuthorizeTargetEntity()` (`FOR UPDATE`) trước khi khóa `media_files` theo ID tăng dần, xóa `media_links`, và nếu `existsByMediaId(mediaId) == false` mới chuyển `PENDING_DELETE` + tạo `MediaDeleteOutbox`.
   - Do đó, trong một `@Transactional` duy nhất của `DELETE /api/v1/reviews/.../{reviewId}`:
     1. Khóa bản ghi Review đích (`lockByIdForUpdate(reviewId)`) — nếu không tồn tại trả `404` (chống double-delete đồng thời).
     2. Kiểm tra `review.user.id == currentUserId` (`403` nếu không phải chủ sở hữu).
     3. Lấy toàn bộ `mediaIds` đang liên kết qua `MediaLinkRepository`; nếu có, gọi `mediaLinkService.detachMedia(currentUserId, entityType, reviewId, mediaIds)` **trước khi** xóa dòng Review. Nhờ `mediaLinkRepository.existsByMediaId(...)`, media còn được entity khác tham chiếu sẽ giữ `ATTACHED`, không bị xóa nhầm.
     4. Xóa `review_replies` theo `(reviewType, reviewId)`.
     5. Xóa `review_reports` theo `(reviewType, reviewId)` (`review_moderation_logs.report_id` tự `SET NULL`, log được bảo toàn).
     6. Xóa vĩnh viễn bản ghi `reviews` / `store_reviews` và `flush()`.
     7. Khi transaction commit thành công, `MediaDeleteOutbox` worker chạy bất đồng bộ để xóa file vật lý trên Cloudflare R2. Nếu bất kỳ bước nào lỗi, toàn bộ transaction rollback (Review, Reply, Reports, `media_links`, `MediaDeleteOutbox` không bị lệch trạng thái).

### 2.3. SQL dự kiến cho Migration V7 `[CHỈ LÀ ĐỀ XUẤT – KHÔNG TẠO FILE / KHÔNG CHẠY]`

```sql
-- Proposed V7__add_review_management.sql (DRAFT FOR REVIEW ONLY)
-- Compatible with MySQL 8 / MariaDB 10.11 (InnoDB, DATETIME(3))

ALTER TABLE reviews
  ADD COLUMN edited_at DATETIME(3) NULL AFTER status;

CREATE TABLE store_reviews (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  seller_order_id BIGINT NOT NULL,
  rating TINYINT UNSIGNED NOT NULL,
  comment TEXT NULL,
  status ENUM('VISIBLE','HIDDEN') NOT NULL DEFAULT 'VISIBLE',
  edited_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_store_reviews_seller_order (seller_order_id),
  KEY idx_store_reviews_store_status_created (store_id, status, created_at),
  KEY idx_store_reviews_user (user_id),
  CONSTRAINT fk_store_reviews_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_store_reviews_store FOREIGN KEY (store_id) REFERENCES stores(id),
  CONSTRAINT fk_store_reviews_seller_order FOREIGN KEY (seller_order_id) REFERENCES seller_orders(id),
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
  target_author_user_id BIGINT NOT NULL,
  report_id BIGINT NULL,
  actor_user_id BIGINT NOT NULL,
  action ENUM('HIDE','UNHIDE','RESOLVE_REPORT_HIDE','DISMISS_REPORT') NOT NULL,
  previous_status VARCHAR(20) NOT NULL,
  new_status VARCHAR(20) NOT NULL,
  reason VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_review_mod_logs_target_created (review_type, review_id, created_at),
  KEY idx_review_mod_logs_author_created (target_author_user_id, created_at),
  CONSTRAINT fk_review_mod_logs_author FOREIGN KEY (target_author_user_id) REFERENCES users(id),
  CONSTRAINT fk_review_mod_logs_report FOREIGN KEY (report_id) REFERENCES review_reports(id) ON DELETE SET NULL,
  CONSTRAINT fk_review_mod_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users(id)
) ENGINE=InnoDB;
```

> **Lưu ý mapping Java (ADR-020)**: Toàn bộ `BIGINT` map sang `Long`, enum map `@Enumerated(EnumType.STRING)`.

---

## 3. Seller Reply & Admin Moderation `[ĐÃ XÁC NHẬN + ĐỀ XUẤT KỸ THUẬT]`

| Chức năng | Quyền hạn | Quy tắc & Audit Trail |
|---|---|---|
| **Seller Reply** | Chỉ `SELLER` sở hữu `Store` của Review (`review.product.store.user.id == actorUserId` hoặc `storeReview.store.user.id == actorUserId`) | Tối đa 1 Reply chính thức/Review; Seller được sửa Reply không giới hạn số lần (`updated_at` tự động cập nhật); không được sửa `rating`/`comment`/`media` của Customer; chỉ tạo/sửa Reply khi Review ở trạng thái `VISIBLE`. `[ĐỀ XUẤT]` Seller có thể xóa Reply của chính Store mình. |
| **Customer Report** | `CUSTOMER` đã đăng nhập (không cho tự report Review của chính mình) | Chỉ report Review đang `VISIBLE`. Tạo row `review_reports` với `status = PENDING`. Chống report trùng bằng `uk_review_reports_unique_reporter`. |
| **Admin Moderation** | `ADMIN` | Review mặc định `VISIBLE`. Admin ẩn (`VISIBLE → HIDDEN`) / hiện (`HIDDEN → VISIBLE`) Review kèm `reason`; xử lý `review_reports` (`PENDING → RESOLVED_HIDDEN` kèm ẩn Review, hoặc `PENDING → DISMISSED` giữ nguyên Review). Mọi thao tác ghi `review_moderation_logs`. |
| **Review `HIDDEN`** | `CUSTOMER` / `PUBLIC` | Customer **không được sửa** Review đang `HIDDEN` (`409 REVIEW_HIDDEN`). Chỉ Admin có quyền `UNHIDE`. Review `HIDDEN` không hiển thị công khai và không tính trong Statistics. |

---

## 4. Ma trận ảnh hưởng Return/Refund (ADR-026 & `ReturnRequestStatus`)

Theo `ADR-026` và [ReturnRequestStatus.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/returns/entity/ReturnRequestStatus.java#L3-L12), một `ReturnRequest` áp dụng cho **toàn bộ `SellerOrder`**. Do đó, cả **Product Review** (theo `OrderItem` thuộc `SellerOrder`) và **Store Review** (theo `SellerOrder`) đều phải khóa `SellerOrder` (`lockByIdForUpdate`) và kiểm tra trạng thái `ReturnRequest` hiện có trên `SellerOrder`:

| Trạng thái `ReturnRequest` trên `SellerOrder` | Ý nghĩa nghiệp vụ (ADR-026) | CREATE | EDIT | DELETE |
|---|---|---|---|---|
| **Chưa có `ReturnRequest`** | Đơn `DELIVERED` bình thường | Cho phép | Cho phép | Cho phép |
| `REQUESTED` | Đang chờ Seller duyệt trả hàng | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (nếu là chủ Review) |
| `APPROVED` | Đã duyệt trả hàng, chờ gửi hàng hoàn | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (nếu là chủ Review) |
| `DISPUTED` | Đang khiếu nại lên Admin | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (nếu là chủ Review) |
| `RETURN_SHIPPED` | Khách đã gửi hàng hoàn chiều về | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (nếu là chủ Review) |
| `RETURN_RECEIVED` | Shop/Admin đã nhận hàng hoàn, chờ hoàn tiền | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (nếu là chủ Review) |
| `REFUNDED` | Đã hoàn tiền toàn bộ `SellerOrder` | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** `[ĐỀ XUẤT]` (hoặc Khóa — xem mục 9) |
| `REJECTED` | Yêu cầu trả hàng bị từ chối | Cho phép | Cho phép | Cho phép |
| `CANCELLED` | Khách đã hủy yêu cầu trả hàng | Cho phép | Cho phép | Cho phép |

> **Concurrency với `ReturnService`**: `ReturnService.createReturnRequest()` khóa `sellerOrderRepository.lockByIdForUpdate(sellerOrderId)`. Khi Review `CREATE`/`EDIT` cũng gọi `sellerOrderRepository.lockByIdForUpdate(sellerOrderId)` trước khi kiểm tra `SellerOrder.status == DELIVERED` và danh sách `ReturnRequest`, mọi thao tác song song giữa tạo ReturnRequest và tạo/sửa Review được tuần tự hóa an toàn.

---

## 5. API Contract `[ĐỀ XUẤT KỸ THUẬT – CHỜ DUYỆT]`

Tất cả response bọc trong `ApiResponse<T>` hiện có.

### 5.1. Public Review Listing & Statistics
- **`GET /api/v1/products/{productId}/reviews`** (`PUBLIC`)
  - Query params: `rating` (`1..5`, optional), `mediaFilter` (`ALL` | `IMAGE` | `VIDEO` | `IMAGE_AND_VIDEO`, default `ALL`), `hasComment` (`Boolean`, optional), `sort` (`newest`, default `newest`), `page` (`0`), `size` (`10`, max `50`).
  - Chỉ trả Review `status = VISIBLE` (Review đã Hard Delete không còn trong DB).
  - Response: `Page<ProductReviewResponse>` (`id`, `productId`, `orderItemId`, `authorName`, `authorAvatarUrl`, `variantDescription`, `rating`, `comment`, `edited`, `editedAt`, `createdAt`, `media[]`, `sellerReply`).
- **`GET /api/v1/products/{productId}/reviews/summary`** (`PUBLIC`)
  - Response: `ReviewSummaryResponse` (`averageRating`, `totalVisibleReviews`, `ratingCounts` `{1..5}`, `withImageCount`, `withVideoCount`, `withImageAndVideoCount`).
- **`GET /api/v1/stores/{storeId}/reviews`** (`PUBLIC`) — filter/pagination tương tự cho Store Review (`Page<StoreReviewResponse>`).
- **`GET /api/v1/stores/{storeId}/reviews/summary`** (`PUBLIC`) — `ReviewSummaryResponse`.

### 5.2. Customer Product & Store Review CRUD + Order Eligibility
- **`POST /api/v1/reviews/products`** (`CUSTOMER`)
  - Request: `{ orderItemId (required), rating (1..5, required), comment (max 2000, optional), mediaIds (optional, <= 6) }`.
  - Validation & Errors: `401` chưa đăng nhập; `403 ACCESS_DENIED` không sở hữu `OrderItem`; `404 ORDER_ITEM_NOT_FOUND`; `409 INVALID_ORDER_STATE` (`SellerOrder != DELIVERED`), `409 REVIEW_LOCKED_BY_RETURN` (`ReturnRequest` đang xử lý hoặc `REFUNDED`), `409 REVIEW_ALREADY_EXISTS`; `400 VALIDATION_ERROR` (`rating` ngoài `1..5`, media sai owner/status/purpose/limit).
  - Response: `201 Created` (`ProductReviewResponse`, `status = VISIBLE`).
- **`PUT /api/v1/reviews/products/{reviewId}`** (`CUSTOMER`)
  - Request: `{ rating (1..5, required), comment (optional), mediaIds (optional, danh sách media cuối cùng sau khi chỉnh sửa) }`.
  - Cập nhật bản ghi hiện có và set `editedAt = now()`.
  - Errors: `401`, `403` không phải tác giả, `404` không tồn tại, `409 REVIEW_HIDDEN` (Review bị Admin ẩn không được sửa), `409 REVIEW_LOCKED_BY_RETURN`.
- **`DELETE /api/v1/reviews/products/{reviewId}`** (`CUSTOMER`)
  - Thực hiện **Hard Delete** bản ghi Review theo đúng thứ tự mục 2.2 (detach media → xóa reply → xóa reports → xóa review). Vẫn cho phép khi `ReturnRequest` đang xử lý.
  - Errors: `401`, `403`, `404`.
- **`POST /api/v1/reviews/stores`**, **`PUT /api/v1/reviews/stores/{reviewId}`**, **`DELETE /api/v1/reviews/stores/{reviewId}`** (`CUSTOMER`): đối xứng hoàn toàn theo `sellerOrderId`.
- **`GET /api/v1/orders/{orderId}/review-status`** (`CUSTOMER`): trả về trạng thái `canCreate`, `canEdit`, `canDelete`, `lockReason`, và `reviewId` hiện có (nếu có) cho từng `SellerOrder` và `OrderItem` thuộc đơn hàng để UI `OrderDetailPage` hiển thị nút thao tác chính xác.

### 5.3. Seller Reply
- **`PUT /api/v1/seller/reviews/{reviewType}/{reviewId}/reply`** (`SELLER`, `reviewType = PRODUCT | STORE`)
  - Request: `{ replyText (NotBlank, max 2000) }`.
  - Tạo mới nếu chưa có Reply, hoặc cập nhật Reply hiện có (không giới hạn số lần, `updated_at` tự cập nhật).
  - Errors: `401`, `403` không sở hữu Store của Review, `404` Review không tồn tại, `409 REVIEW_NOT_VISIBLE` nếu Review đang `HIDDEN`.
- **`DELETE /api/v1/seller/reviews/{reviewType}/{reviewId}/reply`** (`SELLER`) — `[ĐỀ XUẤT]` xóa phản hồi của chính Store.

### 5.4. Customer Report & Admin Moderation
- **`POST /api/v1/reviews/{reviewType}/{reviewId}/reports`** (`CUSTOMER`)
  - Request: `{ reasonCode (SPAM|OFFENSIVE|FAKE_REVIEW|INAPPROPRIATE_MEDIA|OTHER), reasonDetail (max 1000, optional) }`.
  - Errors: `401`, `403` tự report Review của mình, `404` Review không tồn tại/không `VISIBLE`, `409 REPORT_ALREADY_EXISTS`.
- **`GET /api/v1/admin/reviews/reports`** (`ADMIN`) — danh sách báo cáo phân trang theo `status` (`PENDING`, `RESOLVED_HIDDEN`, `DISMISSED`).
- **`PUT /api/v1/admin/reviews/reports/{reportId}`** (`ADMIN`) — xử lý báo cáo (`action: RESOLVE_HIDE | DISMISS`, `resolutionNote`), ghi `review_moderation_logs`.
- **`PUT /api/v1/admin/reviews/{reviewType}/{reviewId}/moderation`** (`ADMIN`) — ẩn/hiện trực tiếp (`action: HIDE | UNHIDE`, `reason`), ghi `review_moderation_logs`.

---

## 6. Media Integration `[ĐỀ XUẤT KỸ THUẬT]`

- **Tái sử dụng `V6` + `MediaLinkService` + `MediaUploader`**:
  - Upload qua `POST /api/v1/media/upload` với `purpose = PRODUCT_REVIEW` hoặc `STORE_REVIEW`; `MediaValidationService` tự gán `MediaVisibility.PUBLIC`, cho phép `IMAGE` (<= 5 MB) và `VIDEO` (<= 50 MB).
  - Mở khóa `PRODUCT_REVIEW` và `STORE_REVIEW` trong `MediaLinkService` (lock Review `FOR UPDATE`, kiểm tra `review.user.id == actorUserId`, giới hạn **tối đa 5 ảnh + 1 video** mỗi Review đã có ở `maxAllowedForPurposeAndType()`).
- **Sửa Review (`PUT`)**:
  - Tính diff giữa `mediaIds` hiện tại trên `media_links` và `mediaIds` mới:
    - Media bị bỏ ra → `MediaLinkService.detachMedia(...)` (chỉ đưa vào `MediaDeleteOutbox` nếu không còn entity khác tham chiếu).
    - Media mới thêm → `MediaLinkService.attachMedia(...)` (`PENDING_ATTACH → ATTACHED`).
    - Cập nhật `display_order` theo thứ tự mới.
- **Ẩn (`HIDDEN`) vs Hard Delete**:
  - Khi Admin `HIDE` Review (`HIDDEN`): **giữ nguyên `media_links` và file R2** (chỉ ẩn khỏi public), để khi Admin `UNHIDE` về `VISIBLE` thì ảnh/video còn nguyên.
  - Khi Customer **Hard Delete** Review: gọi `MediaLinkService.detachMedia(...)` **trước khi** xóa dòng Review để đưa media không còn tham chiếu vào `MediaDeleteOutbox` dọn dẹp R2 bất đồng bộ.

---

## 7. Review Statistics Design `[ĐỀ XUẤT KỸ THUẬT]`

- **Chỉ tiêu trả về** (`ReviewSummaryResponse`):
  - `averageRating`: làm tròn 1 chữ số thập phân (`0.0` nếu chưa có review).
  - `totalVisibleReviews`: tổng số review có `status = 'VISIBLE'` (Review đã Hard Delete không còn trong bảng, Review `HIDDEN` bị loại ở `WHERE status = 'VISIBLE'`).
  - `ratingCounts`: số lượng cho từng mức `1..5`.
  - `withImageCount`, `withVideoCount`, `withImageAndVideoCount`.
- **Chiến lược query (không N+1, không tính ở Frontend)**:
  - Dùng aggregate SQL query (`GROUP BY rating` + `COUNT` với `EXISTS` trên `media_links` & `media_files`) lọc `status = 'VISIBLE'`.
  - Khi lọc `mediaFilter` trên danh sách phân trang (`ALL`, `IMAGE`, `VIDEO`, `IMAGE_AND_VIDEO`), lọc bằng `EXISTS` subquery ở tầng DB và batch-load `media_links` + `review_replies` theo danh sách `reviewIds` của trang hiện tại (`IN (:reviewIds)`).

---

## 8. Test Plan (Dự kiến cho RV-02 → RV-07)

1. **Ownership & Authorization**: Customer khác không thể tạo/sửa/xóa Review của người khác (`403`); Seller khác không thể reply Review của Store khác (`403`); chưa đăng nhập nhận `401`.
2. **Delivery Condition (`DELIVERED`)**: Từ chối (`409`) tạo Review khi `SellerOrder` chưa `DELIVERED`; chỉ cho phép khi `DELIVERED`.
3. **Duplicate Review**: Tạo lần 2 cho cùng `orderItemId` hoặc `sellerOrderId` khi Review đầu còn tồn tại bị từ chối (`409`).
4. **Create / Edit / Hard Delete & Re-review**:
   - Tạo hợp lệ (có/không `comment`, `mediaIds`), sửa cập nhật chính bản ghi hiện có + cập nhật `editedAt`.
   - Hard Delete xóa vĩnh viễn dòng khỏi `reviews`/`store_reviews`, xóa `review_replies` & `review_reports`, bảo toàn `review_moderation_logs` (`report_id = NULL`), và không còn trong public list/summary.
   - Sau Hard Delete, tạo Review mới cho cùng `OrderItem`/`SellerOrder` thành công nếu vẫn đủ điều kiện.
5. **ReturnRequest Locking (CREATE / EDIT / DELETE)**:
   - Khóa `CREATE` và `EDIT` khi `ReturnRequest` ở `REQUESTED`, `APPROVED`, `DISPUTED`, `RETURN_SHIPPED`, `RETURN_RECEIVED`, `REFUNDED`.
   - Cho phép `DELETE` (Hard Delete) khi `ReturnRequest` đang xử lý (`REQUESTED`..`RETURN_RECEIVED`).
   - Mở lại `CREATE`/`EDIT` khi `ReturnRequest` là `REJECTED` hoặc `CANCELLED`.
6. **Media Attach/Detach & Ownership**: Chặn gắn media của user khác (`403`), sai purpose (`400`), vượt quá 5 ảnh hoặc 1 video (`400`); khi sửa gỡ ảnh hoặc Hard Delete Review thì `media_links` bị xóa và chỉ media hết tham chiếu mới vào `MediaDeleteOutbox` (không xóa nhầm media còn được entity khác tham chiếu).
7. **Seller Reply**: Tối đa 1 Reply/Review, sửa không giới hạn số lần (`updated_at` cập nhật), không thay đổi `rating`/`comment` của Customer, chặn reply khi Review `HIDDEN`.
8. **Customer Report & Admin Moderation**: Report Review `VISIBLE`; chặn report trùng (`409`) và tự report (`403`); Admin `HIDE`/`UNHIDE` & xử lý report có ghi `review_moderation_logs`; Customer bị chặn sửa khi Review đang `HIDDEN` (`409`).
9. **Statistics, Filter & Pagination**: Kiểm tra phân trang, lọc `rating`, `hasComment`, `IMAGE`, `VIDEO`, `IMAGE_AND_VIDEO`, và đảm bảo Review `HIDDEN` hoặc đã Hard Delete không nằm trong list/statistics.
10. **Concurrency**:
    - Hai request song song tạo Review trên cùng `orderItemId` / `sellerOrderId` → 1 thành công (`201`), 1 nhận `409`.
    - Hai request song song Hard Delete cùng `reviewId` → 1 thành công, 1 nhận `404` (không tạo duplicate outbox).
    - Tạo Review song song với `ReturnService.createReturnRequest()` khóa chung `SellerOrder` → tuần tự an toàn.

---

## 9. Rủi ro & điểm kỹ thuật cần chủ dự án lưu ý trước RV-02

1. **Lách kiểm duyệt bằng Hard Delete Review `HIDDEN`**: Nếu Admin đã ẩn Review vi phạm (`HIDDEN`), theo thiết kế Hard Delete + đánh giá lại hiện tại, Customer có thể xóa vĩnh viễn Review `HIDDEN` đó rồi tạo Review mới (`VISIBLE`). Cần xác nhận xem:
   - *Phương án A*: Cho phép Customer Hard Delete cả Review `HIDDEN` (hợp nhất với quyền xóa tự do), audit vẫn còn trong `review_moderation_logs`.
   - *Phương án B*: Khóa `DELETE` nếu Review đang bị Admin `HIDDEN` (chỉ Admin mới được xử lý/giữ làm bằng chứng).
2. **Xóa Review khi `ReturnRequest = REFUNDED`**: Hiện đã chốt khóa `CREATE`/`EDIT` khi `REFUNDED`. Nếu muốn khóa luôn `DELETE` khi `REFUNDED`, có thể áp dụng cùng điều kiện với `CREATE`/`EDIT`; hiện tài liệu đề xuất vẫn cho phép `DELETE`.
3. **Thao tác Seller xóa Reply (`DELETE /api/v1/seller/reviews/{reviewType}/{reviewId}/reply`)**: Đã đề xuất kèm `PUT` sửa Reply không giới hạn; cần xác nhận có cho Seller xóa Reply hay chỉ cho phép sửa.

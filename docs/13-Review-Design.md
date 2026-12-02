# 13. Thiết kế chi tiết Product Review & Store Review (RV-01 – Đã duyệt; Schema V7–V8 đã triển khai)

**Ngày cập nhật:** 02/12/2026  
**Trạng thái:** **RV-01 – APPROVED; RV-02 SCHEMA V7–V8 IMPLEMENTED**  
**Tham chiếu:** `AGENTS.md`, `SMARTSHOP_MEDIA_REVIEW_ROADMAP.md`, `docs/02-Requirements.md`, `docs/06-Database-Design.md`, `docs/12-Decision-Log.md` (ADR-019, ADR-020, ADR-026), kết quả audit `RV-00`, `V1__init_schema.sql`, `V4__add_return_requests_table.sql`, `V6__add_media_management.sql`.

> [!IMPORTANT]
> Tài liệu này phân tách rõ:
> - **[ĐÃ XÁC NHẬN]**: Các quyết định nghiệp vụ đã được Project Owner chốt chính thức.
> - **[ĐÃ DUYỆT / ĐÃ TRIỂN KHAI]**: Schema V7–V8 và API Contract đã được Project Owner chốt; V7 và V8 đã được tạo, áp dụng trên `smartshop_test` và push lên `main`.

---

## 1. Quyết định nghiệp vụ đã được Project Owner xác nhận `[ĐÃ XÁC NHẬN]`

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
1. **Hard Delete & Tạo lại Review**:
   - Customer xóa Review của chính mình bằng **HARD DELETE** – xóa vĩnh viễn bản ghi Review (không giữ bản ghi Review cũ dưới dạng soft-delete).
   - Customer được phép Hard Delete Review của chính mình **kể cả khi Review đang ở trạng thái `HIDDEN`**.
   - Sau khi xóa (dù xóa Review `VISIBLE` hay `HIDDEN`), Customer **được phép tạo Review mới** cho cùng `OrderItem`/`SellerOrder` nếu vẫn đáp ứng đầy đủ điều kiện nghiệp vụ.
   - Phải bảo toàn `review_moderation_logs` sau khi Review bị xóa; việc xóa Review không được làm mất các audit log kiểm duyệt đã phát sinh.
2. **Chỉnh sửa Review**:
   - Customer được sửa Review của chính mình không giới hạn số lần; chỉnh sửa cập nhật bản ghi hiện có, không tạo bản ghi mới.
   - Review đang ở trạng thái `HIDDEN` **không được Customer chỉnh sửa**; chỉ Admin có quyền quyết định `UNHIDE`.
3. **Seller Reply**:
   - Mỗi Review có tối đa **một Seller Reply** chính thức.
   - Seller sở hữu Store được **tạo Reply**, **sửa không giới hạn số lần** (`updated_at` cập nhật mỗi lần sửa) và **xóa Reply** của Store mình.
   - Seller không được thao tác Reply của Store khác.
   - Không được sửa nội dung, `rating` hoặc media của Customer thông qua chức năng Reply.
   - Quy tắc theo trạng thái Review:
     - Review `VISIBLE`: Cho phép **Tạo**, **Sửa** và **Xóa** Reply của Store mình.
     - Review `HIDDEN`: **Không cho phép Tạo/Sửa** Reply; **vẫn cho phép Xóa** Reply của Store mình.
   - Khi Customer Hard Delete Review, Reply tương ứng phải được xóa cùng transaction.
4. **Moderation & Customer Report**:
   - Review mới mặc định có trạng thái `VISIBLE`.
   - Admin chỉ ẩn Review (`HIDDEN`) khi có vi phạm hoặc sau khi xử lý báo cáo; Admin có thể khôi phục Review (`UNHIDE` về `VISIBLE`).
   - **Giới hạn Customer Report**: Mỗi Customer chỉ được tạo tối đa **một Report** cho cùng một Review (áp dụng cho cả Product Review và Store Review). Nếu Report trước đó đã được Admin xử lý với trạng thái `DISMISSED`, Customer **vẫn không được gửi Report mới** cho Review đó; không tự động mở lại quyền báo cáo sau `DISMISSED`.
   - **Moderation Log chỉ lưu metadata**: `review_moderation_logs` chỉ lưu metadata kiểm duyệt (`review_type`, `review_id`, `target_author_user_id`, `report_id`, Admin thực hiện, hành động kiểm duyệt, trạng thái trước/sau, lý do/ghi chú nếu có, thời điểm thực hiện); **không** lưu snapshot nội dung Review, comment, rating hay media; không bổ sung cơ chế lưu trữ nội dung Review đã bị Hard Delete. Sau khi Review bị Hard Delete, hệ thống bảo toàn metadata kiểm duyệt nhưng không còn nội dung Review gốc để hiển thị lại từ Moderation Log.
5. **Return / Refund**:
   - Khi `ReturnRequest` đang xử lý (`REQUESTED`, `APPROVED`, `DISPUTED`, `RETURN_SHIPPED`, `RETURN_RECEIVED`): **khóa `CREATE` và `EDIT`**, nhưng **vẫn cho phép Customer Hard Delete** Review của chính mình.
   - Khi `ReturnRequest = REFUNDED`: **khóa `CREATE` và `EDIT`**, nhưng **vẫn cho phép Customer Hard Delete** Review của chính mình (không áp dụng nhầm quy tắc khóa `CREATE`/`EDIT` cho `DELETE`).
6. **Statistics & Media**:
   - Statistics tính động bằng Backend query, chưa sử dụng cache.
   - Product Review và Store Review sử dụng Media module hiện tại (`V6`).

---

## 2. Thiết kế Database, Hard Delete & Moderation Audit

### 2.1. Đối chiếu hiện trạng DDL V1–V6
- `V1__init_schema.sql` đã có bảng `reviews` (`id`, `user_id`, `product_id`, `order_item_id`, `rating` `1..5`, `comment`, `status ENUM('VISIBLE','HIDDEN')`, `created_at`, `updated_at`, `UNIQUE KEY uk_reviews_order_item(order_item_id)`).
- `V6__add_media_management.sql` đã có `media_files` và `media_links(media_id, entity_type, entity_id, display_order)` với `MediaEntityType.PRODUCT_REVIEW`, `MediaEntityType.STORE_REVIEW` — **tái sử dụng trực tiếp**, không tạo bảng `review_media` riêng.
- Không tạo bảng `review_criteria_ratings` vì không có điểm sao riêng từng tiêu chí `[ĐÃ XÁC NHẬN]`.

### 2.2. Thiết kế Hard Delete, Tạo lại Review & Bảo toàn Audit `[ĐÃ DUYỆT]`
1. **Không dùng soft-delete**:
   - Không có `status = DELETED`, `deleted_at` hay `deleted_by_user_id` trên `reviews` và `store_reviews`.
   - `reviews` giữ nguyên `status ENUM('VISIBLE','HIDDEN') NOT NULL DEFAULT 'VISIBLE'`, bổ sung `edited_at DATETIME(3) NULL`.
   - `store_reviews` tạo mới với `status ENUM('VISIBLE','HIDDEN') NOT NULL DEFAULT 'VISIBLE'` và `edited_at DATETIME(3) NULL`.
2. **UNIQUE Constraint & Khả năng tạo lại Review**:
   - `reviews` giữ `UNIQUE KEY uk_reviews_order_item (order_item_id)`.
   - `store_reviews` đặt `UNIQUE KEY uk_store_reviews_seller_order (seller_order_id)`.
   - Vì `DELETE` xóa vĩnh viễn dòng khỏi `reviews`/`store_reviews`, sau khi xóa (cả `VISIBLE` lẫn `HIDDEN`), constraint `UNIQUE` không còn dòng cũ nên Customer tạo được Review mới nếu `SellerOrder` vẫn là `DELIVERED` và không bị khóa bởi `ReturnRequest`.
3. **Xử lý đồng bộ mọi trường hợp Hard Delete**:
   - Customer có thể Hard Delete khi Review đang `VISIBLE` hoặc `HIDDEN`.
   - Customer có thể Hard Delete khi `ReturnRequest` đang xử lý (`REQUESTED`..`RETURN_RECEIVED`) hoặc đã `REFUNDED`.
   - Sau khi Hard Delete Review `VISIBLE` hoặc `HIDDEN`, nếu `SellerOrder = DELIVERED` và không có `ReturnRequest` đang xử lý/`REFUNDED`, Customer tạo lại Review mới thành công với trạng thái mặc định `VISIBLE`.
4. **Xử lý Reply, Reports và bảo toàn `review_moderation_logs` (chỉ metadata)**:
   - `review_replies` và `review_reports` thuộc về Review bị xóa nên bị xóa cùng transaction theo `(review_type, review_id)` khi Customer Hard Delete Review gốc. *(Khi Review vẫn còn tồn tại, **không** xóa Report đã `DISMISSED` để tránh mở lại quyền Report).*
   - `review_moderation_logs` **chỉ lưu metadata kiểm duyệt** và **được bảo toàn vĩnh viễn** sau khi Review hoặc Report bị xóa:
     - **Không** lưu snapshot nội dung Review, `comment`, `rating` hoặc media. Sau khi Review bị Hard Delete, hệ thống **không còn nội dung Review gốc** để hiển thị lại từ Moderation Log.
     - Không sử dụng `ON DELETE CASCADE`.
     - Khóa ngoại `fk_review_mod_logs_report` dùng **`ON DELETE SET NULL`** — khi `review_reports` bị xóa do Hard Delete Review, `report_id` trong log tự động chuyển thành `NULL`, toàn bộ metadata kiểm duyệt vẫn được giữ nguyên.
     - Bảng `review_moderation_logs` lưu metadata: `review_type`, `review_id`, `target_author_user_id` (`FK -> users(id)`), `report_id`, `actor_user_id`, `action`, `review_status_before`, `review_status_after`, `report_status_before`, `report_status_after`, `reason`, `created_at`. Bốn trường trạng thái cho phép `NULL` để chỉ ghi nhận đối tượng thực sự có chuyển trạng thái.
5. **Thứ tự xử lý Hard Delete an toàn với `MediaLinkService` và concurrency**:
   - `MediaLinkService.detachMedia(actorUserId, entityType, entityId, mediaIds)` yêu cầu bản ghi Review đích phải còn tồn tại khi gọi `lockAndAuthorizeTargetEntity()` (`FOR UPDATE`) trước khi khóa `media_files` theo ID tăng dần, xóa `media_links`, kiểm tra `existsByMediaId()`, và chỉ chuyển media không còn tham chiếu sang `PENDING_DELETE` + tạo `MediaDeleteOutbox`.
   - Thứ tự bắt buộc trong **một `@Transactional` duy nhất**:
     1. Khóa Review đích `FOR UPDATE` (`lockByIdForUpdate(reviewId)`) — nếu không tồn tại trả `404 REVIEW_NOT_FOUND` (chống race condition khi xóa đồng thời).
     2. Kiểm tra `review.user.id == currentUserId` (`403 ACCESS_DENIED` nếu không phải chủ Review). *(Không chặn theo `status = HIDDEN`, không chặn theo `ReturnRequest`)*.
     3. Lấy toàn bộ `mediaIds` đang liên kết qua `MediaLinkRepository`; nếu có, gọi `mediaLinkService.detachMedia(currentUserId, entityType, reviewId, mediaIds)` **trước khi** xóa dòng Review.
     4. Xóa `review_replies` theo `(reviewType, reviewId)`.
     5. Xóa `review_reports` theo `(reviewType, reviewId)` (`review_moderation_logs.report_id` tự `SET NULL`, lịch sử log được giữ nguyên).
     6. Xóa vĩnh viễn bản ghi `reviews` / `store_reviews` và `flush()`.
     7. Khi transaction commit thành công, `MediaDeleteOutbox` worker chạy bất đồng bộ để xóa file vật lý trên R2. Nếu bất kỳ bước nào lỗi, toàn bộ transaction rollback (Review, Reply, Reports, `media_links`, `MediaDeleteOutbox` được khôi phục nguyên vẹn).

### 2.3. Schema Migration V7–V8 `[ĐÃ TRIỂN KHAI]`

```sql
-- V7__add_review_management.sql (implemented)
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
  review_status_before VARCHAR(20) NULL,
  review_status_after VARCHAR(20) NULL,
  report_status_before VARCHAR(20) NULL,
  report_status_after VARCHAR(20) NULL,
  reason VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_review_mod_logs_target_created (review_type, review_id, created_at),
  KEY idx_review_mod_logs_author_created (target_author_user_id, created_at),
  CONSTRAINT fk_review_mod_logs_author FOREIGN KEY (target_author_user_id) REFERENCES users(id),
  CONSTRAINT fk_review_mod_logs_report FOREIGN KEY (report_id) REFERENCES review_reports(id) ON DELETE SET NULL,
  CONSTRAINT fk_review_mod_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users(id)
) ENGINE=InnoDB;
```



**Migration V8 – sửa tính nullable của Moderation Log (đã triển khai):**

```sql
ALTER TABLE review_moderation_logs
  MODIFY COLUMN review_status_before VARCHAR(20) NULL,
  MODIFY COLUMN review_status_after VARCHAR(20) NULL;
```

V8 không thay đổi các bảng, index hoặc foreign key khác. Sau V8, cả bốn cột trạng thái (`review_status_before`, `review_status_after`, `report_status_before`, `report_status_after`) đều nullable, đúng quy tắc chỉ ghi cặp trạng thái của đối tượng thực sự thay đổi.

> **Lưu ý mapping Java (ADR-020)**: Toàn bộ `BIGINT` map sang `Long`, enum map `@Enumerated(EnumType.STRING)`.

---

### Quy ước ghi nhận trạng thái trong Moderation Log

- Tách riêng trạng thái Review và trạng thái Report bằng bốn cột nullable: `review_status_before`, `review_status_after`, `report_status_before`, `report_status_after`. Không dùng một cặp trạng thái chung vì một thao tác xử lý Report có thể đồng thời thay đổi cả hai đối tượng.
- `HIDE` / `UNHIDE` trực tiếp: chỉ điền cặp `review_status_before/after`; cặp Report để `NULL`.
- `RESOLVE_REPORT_HIDE`: ghi cặp Report `PENDING → RESOLVED_HIDDEN`; chỉ ghi cặp Review nếu hành động này thực sự làm Review đổi trạng thái (ví dụ `VISIBLE → HIDDEN`). Nếu Review đã `HIDDEN` từ trước do một thao tác kiểm duyệt khác, cặp Review để `NULL`.
- `DISMISS_REPORT`: chỉ điền cặp `report_status_before/after` (ví dụ `PENDING → DISMISSED`); cặp Review để `NULL` vì Review không đổi trạng thái.
- Quy tắc chung: chỉ ghi cặp trạng thái khi đối tượng thực sự chuyển trạng thái; cặp không thay đổi phải để `NULL`, không ghi lặp trạng thái cũ/mới giống nhau. Vì vậy `HIDE`/`UNHIDE` trực tiếp cũng chỉ tạo log khi có chuyển trạng thái thực tế; không tạo log chuyển trạng thái giả cho thao tác no-op. Các cột này chỉ ghi metadata trạng thái, không lưu snapshot nội dung Review.

---

## 3. Seller Reply & Admin Moderation

| Chức năng | Quyền hạn | Quy tắc & Audit Trail |
|---|---|---|
| **Seller Reply** `[ĐÃ XÁC NHẬN]` | Chỉ `SELLER` sở hữu `Store` của Review (`review.product.store.user.id == actorUserId` hoặc `storeReview.store.user.id == actorUserId`) | Tối đa 1 Reply chính thức/Review. Seller được tạo, sửa không giới hạn số lần (`updated_at` cập nhật mỗi lần sửa) và **xóa Reply** của Store mình. Không được sửa nội dung, `rating` hay media của Customer. Khi Review `HIDDEN`: **không cho phép tạo/sửa** Reply, **vẫn cho phép xóa** Reply của Store mình. Khi Customer Hard Delete Review, Reply bị xóa cùng transaction. |
| **Customer Report** `[ĐÃ XÁC NHẬN + ĐỀ XUẤT]` | `CUSTOMER` đã đăng nhập (không cho tự report Review của chính mình) | Chỉ report Review đang `VISIBLE`. Mỗi Customer chỉ được gửi tối đa **1 Report** cho cùng 1 Review (kể cả Product Review lẫn Store Review), ràng buộc bởi `uk_review_reports_unique_reporter (review_type, review_id, reporter_user_id)`. Nếu Report cũ đã bị xử lý `DISMISSED`, **không** mở lại quyền Report và **không** xóa Report đã `DISMISSED` khi Review còn tồn tại; Report mới bị từ chối với `409 REPORT_ALREADY_EXISTS`. |
| **Admin Moderation** `[ĐÃ XÁC NHẬN + ĐỀ XUẤT]` | `ADMIN` | Review mặc định `VISIBLE`. Admin ẩn (`VISIBLE → HIDDEN`) hoặc khôi phục (`HIDDEN → VISIBLE`) kèm `reason`; xử lý `review_reports` (`PENDING → RESOLVED_HIDDEN` kèm ẩn Review, hoặc `PENDING → DISMISSED` giữ nguyên Review). Mọi thao tác ghi metadata vào `review_moderation_logs` (không lưu snapshot nội dung Review). |
| **Review `HIDDEN`** `[ĐÃ XÁC NHẬN]` | `CUSTOMER` / `PUBLIC` | Customer **không được sửa** Review đang `HIDDEN` (`409 REVIEW_HIDDEN`), chỉ Admin được `UNHIDE`. Customer **vẫn được Hard Delete** Review `HIDDEN` của mình. Review `HIDDEN` không hiển thị công khai và không tính trong Statistics. |

---

## 4. Ma trận ảnh hưởng Return/Refund (ADR-026 & `ReturnRequestStatus`) `[ĐÃ XÁC NHẬN]`

Theo `ADR-026` và [ReturnRequestStatus.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/returns/entity/ReturnRequestStatus.java#L3-L12), một `ReturnRequest` áp dụng cho **toàn bộ `SellerOrder`**. Do đó, cả **Product Review** (theo `OrderItem` thuộc `SellerOrder`) và **Store Review** (theo `SellerOrder`) đều phải khóa `SellerOrder` (`lockByIdForUpdate`) và kiểm tra trạng thái `ReturnRequest` trên `SellerOrder`:

| Trạng thái `ReturnRequest` trên `SellerOrder` | Ý nghĩa nghiệp vụ (ADR-026) | CREATE | EDIT | DELETE (Hard Delete) |
|---|---|---|---|---|
| **Chưa có `ReturnRequest`** | Đơn `DELIVERED` bình thường | Cho phép | Cho phép | Cho phép |
| `REQUESTED` | Đang chờ Seller duyệt trả hàng | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (chủ Review) |
| `APPROVED` | Đã duyệt trả hàng, chờ gửi hàng hoàn | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (chủ Review) |
| `DISPUTED` | Đang khiếu nại lên Admin | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (chủ Review) |
| `RETURN_SHIPPED` | Khách đã gửi hàng hoàn chiều về | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (chủ Review) |
| `RETURN_RECEIVED` | Shop/Admin đã nhận hàng hoàn, chờ hoàn tiền | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (chủ Review) |
| `REFUNDED` | Đã hoàn tiền toàn bộ `SellerOrder` | **Khóa (`409`)** | **Khóa (`409`)** | **Cho phép** (chủ Review) |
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
  - Thực hiện **Hard Delete** bản ghi Review theo đúng thứ tự mục 2.2 (detach media → xóa reply → xóa reports → xóa review). Được phép với cả Review `VISIBLE` lẫn `HIDDEN`, và được phép khi `ReturnRequest` đang xử lý hoặc `REFUNDED`.
  - Response: `200 OK` (`ApiResponse.ok("Product review deleted", null)`).
  - Errors: `401`, `403 ACCESS_DENIED`, `404 REVIEW_NOT_FOUND`.
- **`POST /api/v1/reviews/stores`**, **`PUT /api/v1/reviews/stores/{reviewId}`**, **`DELETE /api/v1/reviews/stores/{reviewId}`** (`CUSTOMER`): đối xứng hoàn toàn theo `sellerOrderId`.
- **`GET /api/v1/orders/{orderId}/review-status`** (`CUSTOMER`): trả về `canCreate`, `canEdit`, `canDelete`, `lockReason`, `reviewId`, `reviewStatus` hiện có cho từng `SellerOrder` và `OrderItem` thuộc đơn hàng.

### 5.3. Seller Reply
- **`PUT /api/v1/seller/reviews/{reviewType}/{reviewId}/reply`** (`SELLER`, `reviewType = PRODUCT | STORE`)
  - Request: `{ replyText (NotBlank, max 2000) }`.
  - Tạo mới nếu chưa có Reply, hoặc cập nhật Reply hiện có (không giới hạn số lần, `updated_at` cập nhật mỗi lần sửa).
  - Errors: `401`, `403 ACCESS_DENIED` không sở hữu Store của Review, `404 REVIEW_NOT_FOUND`, `409 REVIEW_HIDDEN` (không cho tạo/sửa Reply khi Review đang `HIDDEN`).
- **`DELETE /api/v1/seller/reviews/{reviewType}/{reviewId}/reply`** (`SELLER`, `reviewType = PRODUCT | STORE`)
  - Xóa Reply của Store sở hữu Review; **được phép thực hiện kể cả khi Review đang ở trạng thái `HIDDEN`**.
  - Kiểm tra quyền sở hữu Store và khóa bản ghi Review đích `FOR UPDATE` trước khi xóa Reply để đồng bộ với thao tác xóa đồng thời.
  - Response: `200 OK` (`ApiResponse.ok("Seller reply deleted", null)`).
  - Errors: `401`, `403 ACCESS_DENIED` không sở hữu Store, `404 REVIEW_NOT_FOUND` (Review không tồn tại) hoặc `404 REVIEW_REPLY_NOT_FOUND` (Reply không tồn tại / đã bị xóa bởi request đồng thời).

### 5.4. Customer Report & Admin Moderation
- **`POST /api/v1/reviews/{reviewType}/{reviewId}/reports`** (`CUSTOMER`)
  - Request: `{ reasonCode (SPAM|OFFENSIVE|FAKE_REVIEW|INAPPROPRIATE_MEDIA|OTHER), reasonDetail (max 1000, optional) }`.
  - Mỗi Customer chỉ được gửi tối đa 1 Report cho cùng 1 Review (`uk_review_reports_unique_reporter`). Nếu Customer đã từng Report Review này (dù đang `PENDING`, `RESOLVED_HIDDEN` hay đã `DISMISSED`), hệ thống từ chối với `409 REPORT_ALREADY_EXISTS`.
  - Errors: `401`, `403 ACCESS_DENIED` tự report Review của mình, `404 REVIEW_NOT_FOUND` (Review không tồn tại/không `VISIBLE`), `409 REPORT_ALREADY_EXISTS`.
- **`GET /api/v1/admin/reviews/reports`** (`ADMIN`) — danh sách báo cáo phân trang theo `status` (`PENDING`, `RESOLVED_HIDDEN`, `DISMISSED`).
- **`PUT /api/v1/admin/reviews/reports/{reportId}`** (`ADMIN`) — xử lý báo cáo (`action: RESOLVE_HIDE | DISMISS`, `resolutionNote`), ghi `review_moderation_logs`.
- **`PUT /api/v1/admin/reviews/{reviewType}/{reviewId}/moderation`** (`ADMIN`) — ẩn/hiện trực tiếp (`action: HIDE | UNHIDE`, `reason`), ghi `review_moderation_logs`.

---

## 6. Media Integration `[ĐỀ XUẤT KỸ THUẬT – CHỜ DUYỆT]`

- **Tái sử dụng `V6` + `MediaLinkService` + `MediaUploader`**:
  - Upload qua `POST /api/v1/media/upload` với `purpose = PRODUCT_REVIEW` hoặc `STORE_REVIEW`; `MediaValidationService` gán `MediaVisibility.PUBLIC`, cho phép `IMAGE` (<= 5 MB) và `VIDEO` (<= 50 MB).
  - Mở khóa `PRODUCT_REVIEW` và `STORE_REVIEW` trong `MediaLinkService` (lock Review `FOR UPDATE`, kiểm tra `review.user.id == actorUserId`, giới hạn **tối đa 5 ảnh + 1 video** mỗi Review).
- **Sửa Review (`PUT`)**:
  - Tính diff `mediaIds`: ID bị bỏ ra → `MediaLinkService.detachMedia(...)`; ID mới → `MediaLinkService.attachMedia(...)`; cập nhật `display_order`.
- **Ẩn (`HIDDEN`) vs Hard Delete**:
  - Khi Admin `HIDE` Review (`HIDDEN`): **giữ nguyên `media_links` và file R2** (chỉ ẩn khỏi public), để khi Admin `UNHIDE` về `VISIBLE` thì ảnh/video còn nguyên.
  - Khi Customer **Hard Delete** Review: gọi `MediaLinkService.detachMedia(...)` **trước khi** xóa dòng Review để kiểm tra `existsByMediaId()` và đưa media không còn tham chiếu vào `MediaDeleteOutbox` dọn R2 bất đồng bộ.

---

## 7. Review Statistics Design `[ĐỀ XUẤT KỸ THUẬT – CHỜ DUYỆT]`

- **Chỉ tiêu trả về** (`ReviewSummaryResponse`): `averageRating` (làm tròn 1 chữ số thập phân, `0.0` nếu rỗng), `totalVisibleReviews`, `ratingCounts` (`1..5`), `withImageCount`, `withVideoCount`, `withImageAndVideoCount`.
- **Chiến lược query**: Aggregate SQL query lọc `status = 'VISIBLE'` (`GROUP BY rating` + `EXISTS` trên `media_links` & `media_files`). Review `HIDDEN` bị loại ở `WHERE status = 'VISIBLE'`; Review đã Hard Delete không còn tồn tại trong bảng. Lọc `mediaFilter` ở tầng DB và batch-load `media_links` + `review_replies` theo `reviewIds` của trang hiện tại (không N+1, không tính ở Frontend).

---

## 8. Test Plan (Dự kiến cho RV-02 → RV-07)

1. **Ownership & Authorization**: Customer khác không thể tạo/sửa/xóa Review của người khác (`403`); Seller khác không thể tạo/sửa/xóa Reply của Store khác (`403`); chưa đăng nhập nhận `401`.
2. **Delivery Condition (`DELIVERED`) & Duplicate**: Từ chối (`409`) tạo Review khi `SellerOrder` chưa `DELIVERED`; từ chối (`409`) khi tạo trùng cho cùng `orderItemId`/`sellerOrderId` trong lúc Review cũ còn tồn tại.
3. **Create / Edit / Hard Delete `VISIBLE` & `HIDDEN` + Re-review**:
   - Tạo hợp lệ (`VISIBLE` mặc định), sửa cập nhật bản ghi hiện có + `editedAt`.
   - Customer Hard Delete Review `VISIBLE` thành công và tạo lại Review mới cho cùng `OrderItem`/`SellerOrder`.
   - **Customer Hard Delete Review đang `HIDDEN` thành công**.
   - **Customer tạo Review mới sau khi xóa Review `HIDDEN`** thành công nếu vẫn đủ điều kiện (`DELIVERED`, không khóa Return).
   - Customer bị chặn sửa khi Review đang `HIDDEN` (`409 REVIEW_HIDDEN`).
4. **ReturnRequest Locking (`CREATE` / `EDIT` / `DELETE`)**:
   - Khóa `CREATE` và `EDIT` khi `ReturnRequest` ở `REQUESTED`, `APPROVED`, `DISPUTED`, `RETURN_SHIPPED`, `RETURN_RECEIVED`.
   - **Customer không thể `CREATE`/`EDIT` khi `ReturnRequest = REFUNDED` (`409`)**.
   - **Customer vẫn Hard Delete Review thành công khi `ReturnRequest` đang xử lý và khi `ReturnRequest = REFUNDED`**.
   - Mở lại `CREATE`/`EDIT` khi `ReturnRequest` là `REJECTED` hoặc `CANCELLED`.
5. **Seller Reply**:
   - **Seller tạo Reply** cho Review `VISIBLE` của Store mình thành công.
   - **Seller sửa Reply nhiều lần** khi Review `VISIBLE` (kiểm tra `updated_at` cập nhật, nội dung/`rating`/media của Customer giữ nguyên).
   - **Seller xóa Reply khi Review `VISIBLE` thành công**.
   - **Seller xóa Reply khi Review `HIDDEN` thành công**.
   - **Seller không thể tạo/sửa Reply khi Review `HIDDEN`** (`409 REVIEW_HIDDEN`).
   - **Seller không thể xóa Reply của Store khác** (`403 ACCESS_DENIED`).
6. **Hard Delete Transaction Integrity & Moderation Logs**:
   - **Customer Hard Delete Review thì `review_replies` và `review_reports` bị xóa cùng transaction**.
   - **Moderation Log tồn tại sau khi Report bị xóa** và **`report_id` chuyển `NULL` khi Report liên quan bị xóa** (`ON DELETE SET NULL`).
   - **Moderation Log tồn tại sau khi Review bị Hard Delete**.
   - **Metadata kiểm duyệt vẫn được bảo toàn** (`review_type`, `review_id`, `target_author_user_id`, `actor_user_id`, `action`, `review_status_before`, `review_status_after`, `report_status_before`, `report_status_after`, `reason`, `created_at`).
   - **Không có snapshot nội dung Review trong Moderation Log** (không lưu `comment`, `rating`, media của Review).
7. **Media Cleanup & Rollback**:
   - Chặn gắn media của user khác (`403`), sai purpose (`400`), vượt quá 5 ảnh hoặc 1 video (`400`).
   - **Kiểm tra Media cleanup và rollback khi Hard Delete thất bại**: khi xóa thành công thì `media_links` bị xóa và chỉ media hết tham chiếu mới vào `MediaDeleteOutbox` (media còn được entity khác tham chiếu giữ nguyên `ATTACHED`); nếu bước xóa cuối cùng gặp lỗi thì rollback toàn bộ (Review, Reply, Reports, `media_links`, `MediaDeleteOutbox`).
8. **Customer Report & Admin Moderation**:
   - **Customer Report lần đầu thành công** (cho cả Product Review và Store Review).
   - **Customer gửi Report trùng khi Report trước còn `PENDING` bị từ chối** (`409 REPORT_ALREADY_EXISTS`).
   - **Customer gửi Report trùng sau khi Report trước `DISMISSED` vẫn bị từ chối** (`409 REPORT_ALREADY_EXISTS`, không tự động mở lại quyền Report).
   - **Customer khác vẫn có thể Report cùng Review nếu chưa từng Report**.
   - **Không thể Report Review của chính mình** (`403 ACCESS_DENIED`).
   - Admin `HIDE`/`UNHIDE` & xử lý report (`RESOLVE_HIDE`, `DISMISS`) có ghi metadata vào `review_moderation_logs`.
9. **Statistics, Filter & Pagination**: Phân trang, lọc `rating`, `hasComment`, `IMAGE`, `VIDEO`, `IMAGE_AND_VIDEO`; Review `HIDDEN` và Review đã Hard Delete không xuất hiện trong list hay statistics.
10. **Concurrency**:
    - Hai request song song tạo Review trên cùng `orderItemId`/`sellerOrderId` → 1 thành công (`201`), 1 nhận `409`.
    - Hai request song song Hard Delete cùng `reviewId` → 1 thành công, 1 nhận `404` (không tạo duplicate outbox).
    - **Hai request `DELETE` Reply đồng thời được xử lý an toàn** → 1 thành công (`200`), 1 nhận `404` (không lỗi `500`).
    - Tạo/sửa Review song song với `ReturnService.createReturnRequest()` khóa chung `SellerOrder` → tuần tự an toàn.

---

## 9. Rủi ro kỹ thuật & Các lưu ý triển khai

### 9.1. Rủi ro kỹ thuật cần lưu ý
1. **Quan hệ đa hình `(review_type, review_id)` trên `review_replies`, `review_reports`, `review_moderation_logs`**: Không có FK vật lý trỏ đồng thời 2 bảng `reviews` và `store_reviews`. Service phải luôn khóa bản ghi Review gốc `FOR UPDATE` trước mọi thao tác và xóa sạch `review_replies`/`review_reports` trong cùng transaction khi Hard Delete.
2. **Bảo toàn `review_moderation_logs` khi xóa `review_reports`**: Bắt buộc dùng `ON DELETE SET NULL` cho `fk_review_mod_logs_report` (không dùng `ON DELETE CASCADE`) và lưu `target_author_user_id` để lịch sử kiểm duyệt không bị mất khi Customer Hard Delete Review.
3. **Thứ tự Media detach trước khi xóa Review**: `MediaLinkService.detachMedia()` cần bản ghi Review còn tồn tại để kiểm tra quyền; nếu đảo thứ tự xóa Review trước sẽ lỗi `404`. Ngoài ra mọi lỗi ở bước sau phải rollback toàn transaction để tránh tạo `MediaDeleteOutbox` mồ côi.
4. **Concurrency SellerOrder & Double-Delete**: Khóa `SellerOrder` (`lockByIdForUpdate`) đồng bộ với `ReturnService`; khóa Review (`lockByIdForUpdate`) khi sửa/xóa Review hoặc tạo/sửa/xóa Reply.
5. **Tạo lại Review `VISIBLE` sau khi xóa Review `HIDDEN`**: Đã được Project Owner xác nhận cho phép; hệ thống giữ lại toàn bộ lịch sử ẩn trước đó trong `review_moderation_logs` (theo `target_author_user_id`, `review_type`, `review_id`) để Admin theo dõi nếu user tái phạm.

### 9.2. Trạng thái phê duyệt và triển khai
- Project Owner đã phê duyệt Schema V7 và API Contract tại mục 5.
- Migration V7 (`V7__add_review_management.sql`) và V8 (`V8__fix_review_moderation_log_nullable_status.sql`) đã được áp dụng trên `smartshop_test`; Agent báo cáo Flyway validate thành công 8 migrations, `BackendApplicationTests` 1/1 PASS và kiểm tra INSERT/ROLLBACK cho trường hợp `DISMISS_REPORT` có cặp Review `NULL`.
- V8 là migration bổ sung, không sửa V7 đã áp dụng. Kết quả test trên database được ghi nhận từ báo cáo Agent; tài liệu không khẳng định đã chạy lại độc lập trong lần đồng bộ này.
- Các rủi ro đa hình, thứ tự detach media và concurrency tại mục 9.1 vẫn là yêu cầu bắt buộc khi triển khai Backend.

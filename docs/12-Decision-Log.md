# 12. Decision Log – SmartShop

**Ngày chốt phiên bản tài liệu:** 26/11/2026

Decision Log là nơi ghi các quyết định kỹ thuật/nghiệp vụ đã được thống nhất. AI agent phải tuân thủ các quyết định trạng thái **LOCKED**. Chỉ thay đổi khi người dùng phê duyệt rõ ràng.

## 12.1. Quyết định LOCKED

| ID | Chủ đề | Quyết định |
|---|---|---|
| ADR-001 | Kiến trúc | Modular Monolith + Layered Architecture |
| ADR-002 | Backend | Java 21, Spring Boot, Spring Data JPA/Hibernate |
| ADR-003 | Frontend | ReactJS + Vite |
| ADR-004 | Database | MySQL-compatible; môi trường hiện tại MariaDB/XAMPP |
| ADR-005 | Seller/Store | Một Seller account sở hữu tối đa một Store trong MVP |
| ADR-006 | Checkout | Một Order cha, một Seller Order cho mỗi Store |
| ADR-007 | Payment | COD only; một Payment cho mỗi Seller Order trong schema MVP |
| ADR-008 | Cart | Một Cart persistent/User; checkout theo selected `cartItemIds` |
| ADR-009 | Variant | Flat Variant MVP; giá/SKU/tồn kho ở Product Variant |
| ADR-010 | Snapshot | Snapshot người nhận ở Order; snapshot sản phẩm/variant/giá ở Order Item |
| ADR-011 | Cancellation | Customer chỉ hủy PENDING; Seller hủy PENDING/CONFIRMED trước shipment |
| ADR-012 | Inventory | Conditional atomic stock decrement; restore only after successful cancellation update |
| ADR-013 | Parent status | OrderService derive parent status từ non-cancelled Seller Orders |
| ADR-014 | Shipment | Shipment status logistics-only; Seller Order status là business lifecycle |
| ADR-015 | Delivery | MVP Admin/operator được phân quyền xác nhận DELIVERED |
| ADR-016 | Chat | REST API MVP; WebSocket/STOMP future |
| ADR-017 | AI | Chỉ dùng public catalog; 2-step LLM filter + DB query + LLM response |
| ADR-018 | AI data | Không dùng purchase history cá nhân; không vector DB MVP |
| ADR-019 | ORM schema | `spring.jpa.hibernate.ddl-auto=none`; Flyway quản lý schema |
| ADR-020 | Java mapping | signed BIGINT → Long; DECIMAL → BigDecimal; enum → EnumType.STRING |
| ADR-021 | Image storage | File ảnh ngoài MySQL; DB lưu URL/path và metadata |
| ADR-022 | Frontend UI stack | ReactJS + Vite, Tailwind CSS, shadcn/ui |
| ADR-023 | Frontend utilities | Lucide React, React Router, Axios, TanStack Query, React Hook Form + Zod |
| ADR-024 | AI coding workflow | Một Agent chính, Agent Mode truyền thống có human review; không mặc định Autopilot/Multi-Agent |
| ADR-025 | UI/UX guidance | UI UX Pro Max Skill; browser tool ưu tiên built-in, Playwright/MCP tùy nhu cầu |
| ADR-026 | Return & Refund (MVP) | Trả toàn bộ `SellerOrder` trong 15 ngày từ `deliveredAt`; khiếu nại 48 giờ; `APPROVED → RETURN_SHIPPED → RETURN_RECEIVED → REFUNDED`; COD phải `PAID` trước `REFUNDED`; chỉ Admin duyệt hoàn phí ship; restock có điều kiện |
| ADR-027 | VNPay Payment Integration (MVP) | Tách `payment_transactions` (cấp `Order`) + giữ `payments` (cấp `SellerOrder`); Seller chỉ `confirm` đơn VNPay khi `PAID`; chặn hủy khi transaction `PENDING`; IPN là nguồn sự thật duy nhất; IPN muộn/lệch → `RECONCILIATION_REQUIRED`; hoàn tiền thủ công qua Admin & Merchant Portal; Scheduled Job idempotent hủy đơn quá hạn |

## 12.2. Trạng thái Order và Payment

### Seller Order
`PENDING → CONFIRMED → PROCESSING → SHIPPED → DELIVERED`

Cancellation:
- Customer: chỉ từ `PENDING`.
- Seller: từ `PENDING` hoặc `CONFIRMED`, trước shipment.
- `CANCELLED` là trạng thái kết thúc.
- Chuyển trạng thái phải có điều kiện, kiểm tra quyền và transaction.

### Parent Order
Enum đã chốt: `PENDING`, `PROCESSING`, `PARTIALLY_SHIPPED`, `SHIPPED`, `DELIVERED`, `CANCELLED`. Không có `PARTIALLY_CANCELLED`.

OrderService tính trạng thái từ các Seller Order chưa hủy:
- Không còn Seller Order hợp lệ (tất cả cancelled) → CANCELLED.
- Tất cả còn lại DELIVERED → DELIVERED.
- Có shipment progress trong khi vẫn còn đơn chưa hoàn tất → PARTIALLY_SHIPPED hoặc SHIPPED theo ma trận cụ thể.
- Tất cả còn lại PENDING → PENDING.
- Còn lại → PROCESSING.

### Payment COD
- PENDING: chưa xác nhận thu tiền.
- PAID: đã xác nhận thu tiền.
- CANCELLED: hủy trước khi thu tiền.
- FAILED: thu tiền/thanh toán thất bại.
- REFUNDED: đã thu rồi hoàn lại.
- Đã PAID thì không được đổi thẳng sang CANCELLED.

### Return & Refund (ADR-026 – LOCKED trong Task 15.2)
- **Phạm vi**: Một `ReturnRequest` áp dụng cho **toàn bộ `SellerOrder`** (không tạo `return_items` trong MVP).
- **Điều kiện & thời hạn**: Chỉ tạo khi `SellerOrder = DELIVERED` và trong vòng **15 ngày** kể từ `Shipment.deliveredAt` (múi giờ `Asia/Ho_Chi_Minh`). Customer có **48 giờ** kể từ `rejectedAt` để gửi khiếu nại (`DISPUTED`).
- **Quy trình trạng thái**: `REQUESTED → APPROVED / REJECTED`; `REJECTED → DISPUTED → APPROVED / REJECTED`; `APPROVED → RETURN_SHIPPED → RETURN_RECEIVED → REFUNDED`. Customer chỉ hủy (`CANCELLED`) khi `REQUESTED` hoặc `APPROVED` (bị chặn sau `RETURN_SHIPPED`).
- **Vận đơn chiều về (`RETURN_SHIPPED`)**: Bắt buộc `returnProviderId` (`ACTIVE`) và `returnTrackingCode`; `returnShippedAt` do Backend tự ghi nhận theo giờ hệ thống (không nhận từ Client).
- **Hoàn tiền & COD**: Mặc định hoàn `subtotal - discount_amount`; chỉ **Admin** được duyệt hoàn thêm `shipping_fee` đối với lỗi Shop/vận chuyển; không vượt `payment.amount`; không hoàn lượt Voucher; `Payment` bắt buộc ở trạng thái `PAID` trước khi chuyển sang `REFUNDED`.
- **Tồn kho & quyền hạn**: Chỉ cộng lại tồn kho (`ProductVariant`) khi xác nhận `RETURN_RECEIVED` với `restock = true` (hàng hỏng `restock = false` không cộng kho). Admin có quyền giải quyết tranh chấp và xác nhận nhận hàng hoàn thay Seller khi cần thiết; thông tin tài khoản ngân hàng được che với Seller.

### VNPay Payment Integration (ADR-027 – LOCKED trong Task 16.1.1)
- **Kiến trúc**: Tách `payment_transactions` (và `payment_transaction_items`) gắn với `Order` cha để hỗ trợ 1 giao dịch VNPay cho nhiều Store và retry nhiều lần với `txn_ref` duy nhất; giữ nguyên `payments` (`1–1` theo `SellerOrder`) cho nghiệp vụ COD, hủy đơn và Return & Refund.
- **Điều kiện xử lý & hủy đơn**: Đối với đơn `VNPAY`, Seller chỉ được `confirmSellerOrder` khi `Payment.paymentStatus == PAID` (`COD` giữ nguyên quy trình hiện tại). Không cho Customer/Seller hủy `SellerOrder` khi đang có `PaymentTransaction` `PENDING`.
- **Xác thực & đối soát**: Return URL chỉ đọc và hiển thị UI; **IPN** (`HMAC-SHA512`) là nguồn sự thật duy nhất để chuyển `Payment` sang `PAID`. Mọi luồng tranh chấp (`IPN`, `Retry`, `Cancel`, `Scheduled Job`, `Admin Reconciliation`) khóa theo thứ tự **`Order → PaymentTransaction`**. Nếu IPN thành công đến muộn sau khi hết hạn/đã hủy hoặc phân bổ tiền không hợp lệ → ghi nhận bằng chứng và chuyển `RECONCILIATION_REQUIRED` để Admin đối soát thủ công sang `RECONCILED` (1 lần duy nhất, không ghi đè bằng chứng IPN ban đầu, không sửa snapshot tài chính): `SETTLED_MANUALLY` chỉ được phép cập nhật `Payment` `PENDING → PAID` (`collectedBy = VNPAY`) khi tất cả `SellerOrder` & `Payment` liên quan đều hợp lệ/chưa hủy và Seller vẫn tự xác nhận đơn; nếu có `SellerOrder` đã hủy/không hợp lệ thì phải xử lý theo `REFUNDED_TO_CUSTOMER` (hoặc `DUPLICATE_OR_INVALID`) mà không đánh dấu `PAID`.
- **Hoàn tiền & Hết hạn**: MVP hoàn tiền thủ công qua Admin và VNPay Merchant Portal (chưa tích hợp Refund API). Có Scheduled Job idempotent (múi giờ `Asia/Ho_Chi_Minh`, khóa `Order → PaymentTransaction`) xử lý giao dịch hết hạn và đơn `VNPAY` quá hạn chưa thanh toán: xét **toàn bộ `PaymentTransaction`** của `Order` và trạng thái `Payment` (`!= PAID`) — chặn hủy nếu còn giao dịch `PENDING` còn hạn, `SUCCEEDED`, `RECONCILIATION_REQUIRED` hoặc `RECONCILED (SETTLED_MANUALLY)`; cho phép hủy `SellerOrder` `PENDING` để giải phóng tồn kho & voucher khi mọi giao dịch đều là `FAILED`/`EXPIRED`/`CANCELLED` hoặc `RECONCILED` với `REFUNDED_TO_CUSTOMER`/`DUPLICATE_OR_INVALID`.

## 12.3. Các quyết định schema v2.1
- 24 bảng vật lý.
- Xóa duplicate index `idx_seller_orders_cancelled_by`.
- Thêm `CANCELLED` vào `payments.payment_status`.
- Bỏ `PARTIALLY_CANCELLED` khỏi `orders.order_status`.
- Giữ snapshot tiền khi hủy một phần.
- Phí ship/discount được phân bổ ở Seller Order; tổng cha bằng tổng con.
- Schema có attribute tables nhưng MVP không triển khai dynamic attributes.
- Giá/tồn kho thuộc Variant, không phải Product.

## 12.4. Chưa quyết định đầy đủ – không tự suy đoán
1. Chính sách duyệt/kiểm duyệt Product trước khi hiển thị công khai.
2. Actor và quy trình chính xác xác nhận COD đã thu (`PAID`): trong MVP (Task 07.9, 28/11/2026), người dùng đã chốt `ADMIN` xác nhận qua `PUT /api/v1/admin/payments/{id}/mark-paid` khi `SellerOrder` = `DELIVERED` và `Payment` = `PENDING`; mở rộng cho shipper/đối soát tự động để sau MVP.
3. Quy tắc xử lý giao hàng thất bại, hoàn hàng, đổi trả.
4. Chi tiết công thức phân bổ shipping fee/discount (đã chốt cấp Seller Order; trong Task 12.2 ngày 30/11/2026 đã chốt **phí vận chuyển cố định 25.000 VND cho mỗi `SellerOrder`**, phương thức `STANDARD` mặc định, cấu hình qua `app.shipping.standard-fee`, chưa có free shipping/voucher/carrier integration; công thức `discount_amount` tiếp tục giữ `0` trong MVP).
5. AI có cho Guest dùng hay bắt buộc đăng nhập.
6. Nhà cung cấp AI và giới hạn chi phí/rate limit cụ thể.
7. Dịch vụ lưu ảnh production (hiện chỉ chốt lưu file ngoài DB).
8. Ma trận chi tiết trạng thái cha cho mọi tổ hợp Seller Order nếu cần khác quy tắc tổng quát ở trên.

Khi cần một quyết định chưa chốt, agent phải nêu câu hỏi hoặc đề xuất các lựa chọn có ưu/nhược điểm; không tự đóng quyết định.

## 12.5. Quy trình thay đổi quyết định
Mỗi thay đổi cần ghi:
- ID quyết định liên quan.
- Quyết định cũ và mới.
- Lý do.
- Bảng/API/module bị ảnh hưởng.
- Migration/data migration cần thiết.
- Test cần cập nhật.
- Ngày và người phê duyệt.


## 12.6. Quyết định công nghệ và quy trình mới – 26/11/2026

### ADR-022 – Frontend UI stack (LOCKED)
- ReactJS + Vite.
- Tailwind CSS cho styling, layout và responsive.
- shadcn/ui cho UI component source có thể tái sử dụng/tùy chỉnh.
- Không thêm Bootstrap hoặc UI framework khác nếu chưa được duyệt.

### ADR-023 – Frontend utilities (LOCKED)
- Lucide React: icons.
- React Router: client-side routing.
- Axios: HTTP client.
- TanStack Query: server-state/cache.
- React Hook Form + Zod: form và validation; dùng `@hookform/resolvers` để tích hợp.
- Chưa khóa số phiên bản package. Cần xác minh tương thích với toolchain thực tế trước khi cài.

### ADR-024 – AI coding workflow (LOCKED)
- Một Agent chính làm việc theo Agent Mode truyền thống.
- Người dùng giữ quyền quyết định phạm vi, nghiệp vụ, kiến trúc quan trọng và nghiệm thu.
- Không mặc định dùng Autopilot, Ralph Loop, Multi-Agent hoặc nhiều plugin. Chỉ cân nhắc khi có nhu cầu cụ thể và được người dùng duyệt.

### ADR-025 – UI/UX Skill và browser tools (LOCKED)
- UI UX Pro Max là Skill hỗ trợ Agent thiết kế UI/UX; không phải dependency runtime của website.
- Ưu tiên browser tool tích hợp sẵn. Playwright/MCP browser là tùy chọn, chỉ thêm khi có nhu cầu kiểm thử tự động cụ thể.
- Antigravity và Copilot dùng chung repository instructions nhưng có thể cần cài/cấu hình Skill và tool riêng cho từng môi trường.

### Quy trình triển khai đã thống nhất
Chuẩn bị toolchain/framework/dependencies và Agent instructions → smoke test → phân tích nghiệp vụ/API Contract → Frontend Design System/UI với Mock Data → Backend theo API Contract → tích hợp → kiểm thử và nghiệm thu.

### Review & Moderation (RV-01 – Cập nhật 02/12/2026)

#### 1. Quyết định đã được Project Owner xác nhận
- **Product Review**: Chỉ Customer sở hữu `OrderItem` đánh giá khi `SellerOrder` = `DELIVERED`; tối đa 1 Review đang tồn tại/`OrderItem`; `rating` `1–5` bắt buộc; `comment` tùy chọn; 4 tiêu chí chỉ là gợi ý viết nhận xét (không chấm sao riêng).
- **Store Review**: Chỉ Customer sở hữu `SellerOrder` đánh giá Store khi `SellerOrder` = `DELIVERED`; tối đa 1 Review đang tồn tại/`SellerOrder`; `rating` `1–5` bắt buộc; `comment` tùy chọn; 4 tiêu chí chỉ là gợi ý viết nhận xét (không chấm sao riêng).
- **Quyết định 1 – Hard Delete Review (kể cả `HIDDEN`) & Tạo lại**: Customer xóa Review bằng **HARD DELETE** (xóa vĩnh viễn bản ghi Review, không dùng soft-delete), **kể cả khi Review đang `HIDDEN`**; sau khi xóa, Customer được phép tạo Review mới cho cùng `OrderItem`/`SellerOrder` nếu vẫn đáp ứng điều kiện nghiệp vụ; phải bảo toàn `review_moderation_logs` sau khi Review bị xóa.
- **Quyết định 2 – Return / Refund & `REFUNDED`**: Khi `ReturnRequest` đang xử lý (`REQUESTED`..`RETURN_RECEIVED`) hoặc ở trạng thái `REFUNDED`: **khóa `CREATE` và `EDIT`**, nhưng **vẫn cho phép Customer Hard Delete** Review của chính mình (không áp dụng nhầm quy tắc khóa `CREATE`/`EDIT` cho `DELETE`).
- **Quyết định 3 – Seller Reply**: Mỗi Review có tối đa 1 **Seller Reply** chính thức; Seller sở hữu Store được **tạo Reply**, **sửa không giới hạn số lần** (`updated_at` cập nhật) và **xóa Reply** của Store mình; không được thao tác Reply của Store khác; không được sửa nội dung/`rating`/media của Customer; khi Review `HIDDEN` thì **không cho phép tạo/sửa** Reply, **vẫn cho phép Seller xóa** Reply của Store mình; khi Customer Hard Delete Review, Reply tương ứng phải bị xóa cùng transaction.
- **Quyết định 4 (Quyết định A) – Giới hạn Customer Report**: Mỗi Customer chỉ được tạo tối đa **một Report** cho cùng một Review (áp dụng cho cả Product Review và Store Review). Nếu Report trước đó đã được Admin xử lý với trạng thái `DISMISSED`, Customer **vẫn không được gửi Report mới** cho Review đó; không tự động mở lại quyền báo cáo sau `DISMISSED`.
- **Quyết định 5 (Quyết định B) – Phạm vi dữ liệu Moderation Log**: `review_moderation_logs` **chỉ lưu metadata kiểm duyệt** (`review_type`, `review_id`, `target_author_user_id`, `report_id`, `actor_user_id`, `action`, các trường trạng thái trước/sau, `reason`, `created_at`); **không** lưu snapshot nội dung Review, comment, rating hoặc media; không bổ sung cơ chế lưu trữ nội dung Review đã bị Hard Delete; vẫn bảo toàn lịch sử kiểm duyệt sau khi Review hoặc Report bị Hard Delete.
- **Quyết định 6 – Tách trạng thái Review và Report trong Moderation Log**: Dùng bốn cột nullable `review_status_before`, `review_status_after`, `report_status_before`, `report_status_after`. `HIDE`/`UNHIDE` chỉ ghi cặp Review; `RESOLVE_REPORT_HIDE` ghi cả cặp Review và Report; `DISMISS_REPORT` chỉ ghi cặp Report. Cặp trạng thái không thay đổi trong hành động phải để `NULL`, không ghi trạng thái lặp.
- **Moderation & Chỉnh sửa**: Review mới mặc định `VISIBLE`. Admin ẩn (`HIDDEN`) khi có vi phạm hoặc sau khi xử lý báo cáo, và có thể khôi phục (`UNHIDE`). Customer được sửa Review `VISIBLE` không giới hạn số lần; Review `HIDDEN` không được Customer chỉnh sửa, chỉ Admin được `UNHIDE`.
- **Statistics & Media**: Statistics tính động bằng Backend query (chưa cache); ảnh/video dùng Media module hiện có (`V6`, `media_links`).

#### 2. Schema và API đã được Project Owner phê duyệt; V7–V8 đã triển khai
- **Schema V7** (`V7__add_review_management.sql`): bổ sung `reviews.edited_at`; tạo `store_reviews`, `review_replies`, `review_reports`, `review_moderation_logs`; giữ `fk_review_mod_logs_report ON DELETE SET NULL` và `target_author_user_id` để bảo toàn metadata kiểm duyệt khi Review/Report bị Hard Delete.
- **Schema V8** (`V8__fix_review_moderation_log_nullable_status.sql`): đổi `review_status_before` và `review_status_after` thành nullable. Cả bốn cột trạng thái Review/Report đều nullable để chỉ ghi nhận đối tượng thực sự chuyển trạng thái.
- **Kiểm thử theo báo cáo Agent trên `smartshop_test`**: Flyway validate/migrate thành công đến V8; `BackendApplicationTests` 1/1 PASS; xác minh schema, index/FK và INSERT/ROLLBACK cho trường hợp `DISMISS_REPORT` với cặp trạng thái Review là `NULL`. Không sửa các migration V1–V7 sau khi đã áp dụng.
- **API Contract** tại `docs/13-Review-Design.md` đã được Project Owner phê duyệt.
- Thứ tự Hard Delete bắt buộc: khóa Review `FOR UPDATE` → `MediaLinkService.detachMedia()` trước khi xóa Review → xóa `review_replies` và `review_reports` → xóa vĩnh viễn Review → `MediaDeleteOutbox` dọn R2 bất đồng bộ.


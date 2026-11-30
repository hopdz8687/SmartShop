# 16. Thiết kế Tích hợp Thanh toán VNPay (Multi-Vendor E-commerce)

> **Trạng thái tài liệu:** Bản đề xuất kiến trúc (Task 16.1 – Analysis & Design Only). Chưa triển khai code hoặc thay đổi Database.

---

## 1. Hiện trạng kiến trúc và các bằng chứng từ code

### 1.1. Mô hình dữ liệu & Entity hiện tại
- **Quan hệ `Order → SellerOrder → Payment`**:
  - `orders` (1) → `seller_orders` (N, mỗi Store một `SellerOrder`, `UNIQUE KEY uk_order_store(order_id, store_id)`).
  - `seller_orders` (1) → `payments` (1) thông qua `UNIQUE KEY uk_payments_seller_order(seller_order_id)` tại [V1__init_schema.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V1__init_schema.sql#L266-L281) và [Payment.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/entity/Payment.java#L49-L55).
  - `payments.payment_method`: `ENUM('COD') NOT NULL DEFAULT 'COD'` ([PaymentMethod.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/entity/PaymentMethod.java) chỉ có `COD`).
  - `payments.payment_status`: `ENUM('PENDING','PAID','FAILED','CANCELLED','REFUNDED') NOT NULL DEFAULT 'PENDING'` ([PaymentStatus.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/entity/PaymentStatus.java)).
- **Flyway migrations hiện có**: `V1__init_schema.sql`, `V2__add_voucher_tables.sql`, `V3__seed_shipping_providers.sql`, `V4__add_return_requests_table.sql`.

### 1.2. Luồng nghiệp vụ hiện tại
- **Checkout** ([CheckoutService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/service/CheckoutService.java#L316-L322), [CheckoutRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/dto/CheckoutRequest.java)):
  - `CheckoutRequest` chưa có trường `paymentMethod`.
  - `CheckoutService.checkout(...)` luôn tạo một bản ghi `Payment` với `PaymentMethod.COD`, `PaymentStatus.PENDING`, `amount = savedSellerOrder.getTotalAmount()` cho mỗi `SellerOrder`.
- **Hủy đơn** ([OrderService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/service/OrderService.java#L352-L408)):
  - Khi hủy một `SellerOrder` (`PENDING` bởi Customer hoặc `PENDING`/`CONFIRMED` bởi Seller), hệ thống kiểm tra `Payment`: nếu `PAID` thì chặn (`409 PAYMENT_ALREADY_PAID`); nếu `PENDING` thì gọi `paymentRepository.cancelPendingPayment(...)` chuyển sang `CANCELLED`.
- **Xác nhận COD PAID** ([PaymentService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/service/PaymentService.java#L49-L98)):
  - Admin gọi `PUT /api/v1/admin/payments/{id}/mark-paid` khi `SellerOrder.status == DELIVERED` và `Payment.paymentStatus == PENDING`.
- **Return & Refund** ([ReturnService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/returns/service/ReturnService.java#L459-L517)):
  - `confirmRefundByAdmin` yêu cầu `Payment.paymentStatus == PAID`, dùng `paymentRepository.markRefundedIfPaid` (`PAID → REFUNDED`), giữ nguyên quy trình hoàn tiền thủ công theo từng `SellerOrder`.
- **Frontend** ([CheckoutPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/order/pages/CheckoutPage.jsx#L889-L905)):
  - Đang hardcode hiển thị phương thức thanh toán duy nhất là COD.

### 1.3. Chênh lệch giữa Tài liệu & Code
- `V1__init_schema.sql` dòng 266 đã có ghi chú sẵn: `-- MVP: one COD payment per Seller Order. Online parent-order payments need a later redesign.`
- `docs/06-Database-Design.md` và `docs/12-Decision-Log.md` (ADR-007) ghi nhận COD only ở cấp `SellerOrder`; chưa có bảng lưu giao dịch cổng thanh toán (`vnp_TxnRef`, `vnp_TransactionNo`, `vnp_BankCode`, `vnp_PayDate`, lịch sử thử thanh toán).

---

## 2. Các vấn đề và giới hạn hiện tại

1. **Multi-vendor Checkout vs Single Online Transaction**: Khi khách mua hàng từ 3 Store trong 1 lần Checkout, hệ thống tạo 1 `Order` cha và 3 `SellerOrder` + 3 `Payment`. Khách hàng phải thanh toán **1 lần duy nhất** trên VNPay cho tổng số tiền của `Order` cha (`orders.total_amount`), không thể bắt khách chuyển hướng sang VNPay 3 lần.
2. **`uk_payments_seller_order` không lưu được nhiều lần thử thanh toán**: Nếu khách thanh toán VNPay thất bại hoặc đóng trình duyệt rồi bấm "Thanh toán lại", không thể tạo bản ghi `payments` mới cho cùng `seller_order_id`, và không lưu được vết các lần `vnp_TxnRef` khác nhau.
3. **Rủi ro hủy một phần (`SellerOrder` cancelled)**: Nếu đơn có 2 Store và khách/Seller hủy 1 Store *trước khi thanh toán VNPay hoàn tất*, tổng tiền cần thu thực tế không còn bằng `orders.total_amount` ban đầu mà bằng tổng `total_amount` của các `SellerOrder` chưa hủy.
4. **Thiếu dữ liệu đối soát cổng thanh toán**: Bảng `payments` không có cột lưu `vnp_TxnRef`, `vnp_TransactionNo`, `vnp_ResponseCode`, `vnp_PayDate`, `payment_url_expires_at` hay raw response code để đối soát và chống replay/idempotency.

---

## 3. So sánh các phương án kiến trúc Payment

| Tiêu chí | Phương án 1: Mỗi SellerOrder 1 giao dịch VNPay | Phương án 2: Chỉ 1 giao dịch VNPay trên `Order` cha (không có bảng Transaction) | Phương án 3 (Khuyến nghị): Tách `payment_transactions` (cấp `Order`) + giữ `payments` nghiệp vụ (cấp `SellerOrder`) |
|---|---|---|---|
| **Trải nghiệm khách hàng** | Rất tệ: mua 3 shop phải quét QR / nhập OTP 3 lần | Tốt: thanh toán 1 lần cho cả đơn | **Tốt**: thanh toán 1 lần cho cả đơn |
| **Lưu lịch sử thử lại (Retry)** | Khó (vướng `uk_payments_seller_order`) | Không lưu được nhiều `vnp_TxnRef` trên 1 `Order` | **Đầy đủ**: 1 `Order` có nhiều `PaymentTransaction` (mỗi lần thử có `txn_ref` riêng) |
| **Giữ nguyên COD, Order, Return** | Giữ được nhưng UX VNPay hỏng | Phải sửa `payments` / `uk_payments_seller_order` | **Giữ nguyên 100%** `Order → SellerOrder → Payment` và Return & Refund |
| **Xử lý hủy một phần trước thanh toán** | Tách rời | Dễ lệch tiền nếu dùng `orders.total_amount` | **Chính xác**: tính `amount` từ tổng `SellerOrder` chưa hủy tại thời điểm khởi tạo giao dịch |
| **Chống trùng & Idempotency** | Phức tạp | Dễ ghi đè trạng thái khi retry | **An toàn**: lock `txn_ref`, kiểm tra `vnp_Amount`, đánh dấu giao dịch cũ `EXPIRED`/`CANCELLED` |
| **Độ phức tạp triển khai** | Trung bình | Thấp nhưng thiếu an toàn | Trung bình, sạch và mở rộng được cho MoMo/ZaloPay sau này |

---

## 4. Phương án đề xuất và lý do

**Khuyến nghị: Phương án 3 — Tách lớp Giao dịch Cổng thanh toán (`payment_transactions`) gắn với `Order` cha, đồng thời giữ nguyên `payments` nghiệp vụ gắn với từng `SellerOrder`.**

**Lý do:**
1. **Không phá vỡ kiến trúc LOCKED**: `SellerOrder → Payment` (`1–1`), `PaymentService` (COD), `OrderService` (hủy đơn) và `ReturnService` (`PaymentStatus.PAID → REFUNDED`) đều hoạt động bình thường trên bảng `payments`.
2. **Đáp ứng đúng trải nghiệm Multi-Vendor**: Customer thanh toán **1 lần** tại VNPay cho toàn bộ `Order` (hoặc phần `SellerOrder` còn hiệu lực). Khi IPN thành công, Backend trong 1 `@Transactional` cập nhật `PaymentTransaction → SUCCEEDED` và cập nhật hàng loạt các `Payment` đang `PENDING` của các `SellerOrder` chưa hủy sang `PAID` (`paidAt = now`, `collectedBy = 'VNPAY'`).
3. **Hỗ trợ Retry an toàn**: Mỗi lần khách bấm "Thanh toán lại", Backend tạo một `PaymentTransaction` mới với `txn_ref` duy nhất (và vô hiệu hóa giao dịch `PENDING` cũ nếu cần), không bao giờ đụng `UNIQUE KEY uk_payments_seller_order`.

---

## 5. Sơ đồ luồng thanh toán (Mermaid)

```mermaid
sequenceDiagram
    actor Customer
    participant FE as "Frontend (Checkout / OrderDetail)"
    participant BE as "SmartShop Backend"
    participant DB as "MariaDB / MySQL"
    participant VNP as "VNPay Gateway v2.1.0"

    Customer->>FE: "Chọn VNPay & Đặt hàng"
    FE->>BE: "POST /api/v1/orders (paymentMethod=VNPAY)"
    BE->>DB: "Tạo Order, SellerOrders, Payments (VNPAY, PENDING), trừ kho"
    BE-->>FE: "OrderResponse (orderId, totalAmount)"

    FE->>BE: "POST /api/v1/payments/vnpay/create (orderId)"
    BE->>DB: "Kiểm tra ownership, tính số tiền từ SellerOrder chưa hủy"
    BE->>DB: "Tạo PaymentTransaction (INITIATED/PENDING, txnRef duy nhất)"
    BE-->>FE: "paymentUrl (đã ký HMAC-SHA512 bằng HashSecret)"

    FE->>VNP: "Redirect Customer sang VNPay"
    Customer->>VNP: "Thực hiện thanh toán"

    par "User-facing Redirect (KHÔNG cập nhật DB)"
        VNP-->>FE: "GET /payment/vnpay-return?vnp_...&vnp_SecureHash=..."
        FE->>BE: "GET /api/v1/payments/vnpay/return-verify?vnp_..."
        BE-->>FE: "Kết quả hiển thị UI (PENDING/SUCCEEDED/FAILED)"
    and "Server-to-Server Webhook (NGUỒN SỰ THẬT)"
        VNP->>BE: "GET /api/v1/payments/vnpay/ipn?vnp_...&vnp_SecureHash=..."
        BE->>BE: "Verify HMAC-SHA512 (loại vnp_SecureHash, vnp_SecureHashType)"
        BE->>DB: "Lock PaymentTransaction theo txnRef, kiểm tra vnp_Amount & trạng thái"
        alt "Chữ ký hợp lệ & chưa xử lý & vnp_ResponseCode=00 & vnp_TransactionStatus=00"
            BE->>DB: "Transaction -> SUCCEEDED; Payments (non-cancelled) -> PAID"
            BE-->>VNP: "{ RspCode: 00, Message: Confirm Success }"
        else "Đã xử lý trước đó"
            BE-->>VNP: "{ RspCode: 02, Message: Order already confirmed }"
        end
    end
```

---

## 6. Sơ đồ Database đề xuất

```mermaid
erDiagram
    ORDERS ||--o{ SELLER_ORDERS : "contains"
    ORDERS ||--o{ PAYMENT_TRANSACTIONS : "has attempts"
    SELLER_ORDERS ||--|| PAYMENTS : "has 1 business payment"
    PAYMENT_TRANSACTIONS ||--o{ PAYMENT_TRANSACTION_ITEMS : "covers seller_orders"
    PAYMENTS ||--o{ PAYMENT_TRANSACTION_ITEMS : "settled by"

    PAYMENTS {
        bigint id PK
        bigint seller_order_id UK
        enum payment_method "COD | VNPAY"
        decimal amount
        enum payment_status "PENDING | PAID | FAILED | CANCELLED | REFUNDED"
        datetime paid_at
        varchar collected_by
    }

    PAYMENT_TRANSACTIONS {
        bigint id PK
        bigint order_id FK
        bigint user_id FK
        varchar txn_ref UK "vnp_TxnRef duy nhất"
        enum provider "VNPAY"
        decimal amount "Tổng tiền tại lúc tạo GD"
        enum status "PENDING | SUCCEEDED | FAILED | EXPIRED | CANCELLED"
        varchar gateway_transaction_no "vnp_TransactionNo"
        varchar gateway_response_code "vnp_ResponseCode"
        varchar bank_code "vnp_BankCode"
        varchar pay_date "vnp_PayDate"
        datetime expires_at
        datetime paid_at
        datetime created_at
    }

    PAYMENT_TRANSACTION_ITEMS {
        bigint id PK
        bigint transaction_id FK
        bigint seller_order_id FK
        bigint payment_id FK
        decimal allocated_amount "Snapshot số tiền của SellerOrder"
    }
```

### Đề xuất Flyway Migration mới (dự kiến `V5__add_vnpay_payment_transactions.sql`)
1. Mở rộng `payments.payment_method`: `ALTER TABLE payments MODIFY COLUMN payment_method ENUM('COD','VNPAY') NOT NULL DEFAULT 'COD';` (giữ nguyên dữ liệu COD hiện có).
2. Tạo bảng `payment_transactions` (`UNIQUE KEY uk_payment_transactions_txn_ref(txn_ref)`, index `(order_id, status)`, `CHECK (amount > 0)`).
3. Tạo bảng `payment_transaction_items` (`UNIQUE KEY uk_pti_tx_seller_order(transaction_id, seller_order_id)`) để **đóng băng danh sách `SellerOrder` và số tiền từng `SellerOrder` tại thời điểm tạo URL VNPay**. Nhờ bảng này, dù sau đó có sự cố hoặc hủy đơn, IPN luôn biết chính xác giao dịch `txn_ref` đó thanh toán cho những `SellerOrder` nào và số tiền nào!

---

## 7. Bảng trạng thái và ma trận chuyển trạng thái

### 7.1. Trạng thái `PaymentTransaction.status`
| Trạng thái | Ý nghĩa |
|---|---|
| `PENDING` | Đã tạo URL VNPay, đang chờ IPN từ cổng thanh toán |
| `SUCCEEDED` | IPN hợp lệ xác nhận `vnp_ResponseCode = '00'` và `vnp_TransactionStatus = '00'` |
| `FAILED` | IPN báo giao dịch thất bại (`vnp_ResponseCode != '00'`) |
| `EXPIRED` | Quá `vnp_ExpireDate` (VD: 15 phút) chưa nhận được thanh toán thành công |
| `CANCELLED` | Bị thay thế bởi lần thử thanh toán mới hoặc toàn bộ `Order` bị hủy trước khi thanh toán |

### 7.2. Ma trận chuyển trạng thái `PaymentTransaction` & đồng bộ `Payment`
| Trạng thái hiện tại | Sự kiện | Trạng thái mới `PaymentTransaction` | Tác động lên `payments` (theo `payment_transaction_items`) |
|---|---|---|---|
| *(Chưa có)* | Tạo URL thanh toán VNPay | `PENDING` | Giữ `PENDING`; các `PaymentTransaction` `PENDING` trước đó của cùng `Order` chuyển `CANCELLED` (nếu chưa có IPN) |
| `PENDING` | IPN thành công (`00`/`00`) | `SUCCEEDED` | Cập nhật có điều kiện `PENDING → PAID`, `paidAt = now`, `collectedBy = 'VNPAY'` |
| `PENDING` | IPN thất bại (`!= 00`) | `FAILED` | Giữ `PENDING` (cho phép Customer thanh toán lại) |
| `PENDING` | Hết hạn (`expiresAt < now`) | `EXPIRED` | Giữ `PENDING` |
| `SUCCEEDED` | IPN gửi lặp lại | `SUCCEEDED` *(không đổi)* | Không đổi; trả `{ "RspCode": "02", "Message": "Order already confirmed" }` |

---

## 8. API Contract dự kiến

| Method | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| POST | `/api/v1/orders` | `CUSTOMER` | Bổ sung trường tùy chọn `paymentMethod` (`COD` \| `VNPAY`, mặc định `COD`) |
| POST | `/api/v1/payments/vnpay/create` | `CUSTOMER` | Body `{ "orderId": 123 }`. Kiểm tra `order.user_id`, có ít nhất 1 `Payment` `VNPAY` + `PENDING` thuộc `SellerOrder` chưa hủy. Trả `{ "transactionId", "txnRef", "paymentUrl", "amount", "expiresAt" }` |
| GET | `/api/v1/payments/vnpay/return-verify` | `CUSTOMER` | Nhận toàn bộ query `vnp_*` từ Frontend trang Return, verify `vnp_SecureHash` trên Backend, trả trạng thái giao dịch hiện tại trong DB (chỉ đọc, **không cập nhật PAID**) |
| GET | `/api/v1/payments/vnpay/ipn` | `PUBLIC` (xác thực bằng HMAC-SHA512) | Webhook VNPay gọi server-to-server. Trả JSON chuẩn VNPay `{ "RspCode": "...", "Message": "..." }` |
| GET | `/api/v1/orders/{orderId}/payment-status` | `CUSTOMER` | Tra cứu trạng thái thanh toán của Order (bao gồm giao dịch gần nhất và trạng thái từng `SellerOrder`) |

---

## 9. Các tình huống lỗi và biện pháp xử lý

1. **Customer quay về Return URL nhưng giả mạo tham số**: `return-verify` luôn kiểm tra `vnp_SecureHash` bằng `HashSecret` và **chỉ đọc trạng thái từ DB**, không bao giờ tự set `PAID` tại Return URL.
2. **Customer đóng trình duyệt / mất mạng sau khi trả tiền trên VNPay**: VNPay vẫn gọi `vnp_IpnUrl` server-to-server để cập nhật `SUCCEEDED` + `PAID`. Khi khách mở lại `OrderDetailPage`, FE thấy trạng thái đã `PAID`.
3. **IPN đến trước Return URL hoặc đến sau Return URL**:
   - IPN đến trước: Return URL đọc DB thấy `SUCCEEDED` → hiển thị thành công ngay.
   - IPN đến sau vài giây: Return URL hiển thị "Đang xác nhận thanh toán..." và polling `GET /orders/{orderId}/payment-status` trong thời gian ngắn.
4. **IPN gửi lặp lại nhiều lần**: Dùng conditional update `WHERE txn_ref = :txnRef AND status = 'PENDING'` (hoặc lock row `PaymentTransaction FOR UPDATE`). Nếu đã `SUCCEEDED` → trả `RspCode: "02"` và không cập nhật lại.
5. **Customer bấm "Thanh toán lại" nhiều lần / 2 tab song song**: Lock `Order` bằng `SELECT id FROM orders WHERE id = :id FOR UPDATE` khi tạo `PaymentTransaction`; chặn nếu đã có `PaymentTransaction` `SUCCEEDED` hoặc không còn `SellerOrder` nào cần thu; chuyển `PENDING` cũ → `CANCELLED` (nếu IPN của giao dịch cũ về muộn sau khi đã bị `CANCELLED` → từ chối hoặc đánh dấu cần đối soát thủ công, không ghi nhận 2 lần).
6. **Hủy một phần `SellerOrder` trước hoặc sau thanh toán**:
   - *Trước thanh toán VNPay*: `OrderService.cancelSellerOrder` chuyển `SellerOrder` → `CANCELLED` và `Payment` → `CANCELLED`. Khi khởi tạo URL VNPay, Backend chỉ cộng `totalAmount` của các `SellerOrder` chưa hủy có `Payment = PENDING` và lưu vào `payment_transaction_items`. Do đó số tiền VNPay khớp 100% với phần còn lại.
   - *Sau khi IPN đã thanh toán (`Payment = PAID`)*: Customer/Seller bị chặn hủy trực tiếp (`409 PAYMENT_ALREADY_PAID`); phải đi qua quy trình hoàn tiền (Return & Refund).
   - *Edge case: Customer hủy 1 `SellerOrder` đúng lúc giao dịch VNPay `PENDING` đang chạy ngoài cổng VNPay*: Khi IPN về, Backend đối chiếu các `SellerOrder` trong `payment_transaction_items`; nếu có `SellerOrder` đã chuyển `CANCELLED` trong lúc chờ thanh toán, vẫn ghi nhận giao dịch tổng `SUCCEEDED` để không mất dấu tiền khách đã trả, cập nhật `PAID` cho các `SellerOrder` hợp lệ, và đánh dấu cảnh báo cần hoàn tiền chênh lệch cho phần đã hủy.
7. **Return & Refund sau khi thanh toán VNPay**: `ReturnService.confirmRefundByAdmin` vẫn hoạt động vì `payments.payment_status` đã là `PAID` → chuyển sang `REFUNDED` (trong MVP hoàn tiền thủ công qua chuyển khoản/đối soát VNPay Merchant Portal; tự động gọi API Refund của VNPay là mở rộng sau MVP).

---

## 10. Bảo mật và cấu hình Sandbox

- **Tham chiếu chuẩn VNPay Payment Gateway v2.1.0**:
  - `vnp_Version = "2.1.0"`, `vnp_Command = "pay"`, `vnp_CurrCode = "VND"`, `vnp_Locale = "vn"`, `vnp_OrderType = "other"`.
  - `vnp_Amount`: `amount.multiply(100).longValueExact()` (VNPay yêu cầu nhân 100, không có phần thập phân).
  - Thuật toán ký: **HMAC-SHA512** bằng `vnp_HashSecret` trên chuỗi query đã sắp xếp key theo thứ tự từ điển tăng dần (`TreeMap`), URL-encode (`UTF-8` / `+` cho khoảng trắng), loại bỏ `vnp_SecureHash` và `vnp_SecureHashType` khi verify.
- **Bảo mật cấu hình**:
  - `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_PAY_URL` (`https://sandbox.vnpayment.vn/paymentv2/vpcpay.html`), `VNPAY_RETURN_URL`, `VNPAY_EXPIRE_MINUTES=15` lưu qua biến môi trường trong `application.properties`, tuyệt đối không commit secret và không đưa `HashSecret` ra Frontend.
  - Không log `vnp_SecureHash` hay `HashSecret` ra console/log file.
  - Dùng `MessageDigest.isEqual(...)` (constant-time comparison) khi so sánh chữ ký HMAC.
  - Note Sandbox local: `vnp_IpnUrl` trên VNPay Sandbox yêu cầu URL public (có thể dùng ngrok/tunnel khi test webhook thật, hoặc test IPN endpoint qua Integration Test MockMvc với chữ ký HMAC-SHA512 hợp lệ).

---

## 11. Ảnh hưởng đến các module hiện có

- **COD**: Giữ nguyên 100% luồng hiện tại (`PaymentMethod.COD`, `AdminCodPaymentsPage`, `markCodPaymentPaid` chỉ lọc `paymentMethod == COD`).
- **Checkout & Voucher**: `CheckoutService` chỉ thêm lựa chọn `paymentMethod` (`COD`/`VNPAY`); logic tính giá, phân bổ voucher, trừ kho, snapshot tiền không đổi.
- **Order & SellerOrder**: Snapshot tài chính giữ nguyên. Cần làm rõ quyết định nghiệp vụ: khi chọn `VNPAY`, `SellerOrder` vẫn ở `PENDING` cho Seller xác nhận hay chờ thanh toán `PAID` xong Seller mới được `CONFIRM`?
- **Return & Refund**: Tương thích sẵn vì `PaymentStatus.PAID → REFUNDED` đã có trong `ReturnService`.

---

## 12. Danh sách quyết định cần Chủ dự án xác nhận trước khi triển khai

1. **Trạng thái `SellerOrder` khi chưa thanh toán VNPay**:
   - *Phương án A (Khuyên dùng)*: `SellerOrder` vẫn ở `PENDING`, nhưng **chặn Seller `confirmSellerOrder` nếu `paymentMethod == VNPAY` và `paymentStatus != PAID`** (tránh Seller chuẩn bị/gửi hàng khi khách chưa trả tiền).
   - *Phương án B*: Cho phép Seller xác nhận ngay, chỉ kiểm tra thanh toán sau.
2. **Hủy đơn khi đang chờ thanh toán VNPay (`VNPAY` + `PENDING`)**:
   - Cho phép Customer hủy `SellerOrder` khi `PaymentTransaction` đang `PENDING` (như thiết kế mục 9.6), hay tạm khóa hủy trong 15 phút giao dịch VNPay còn hiệu lực?
3. **Chính sách hoàn tiền cho đơn VNPay trong MVP**:
   - Giữ quy trình **Admin xác nhận hoàn tiền thủ công** (chuyển khoản hoặc thao tác trên VNPay Merchant Portal rồi bấm `REFUNDED` trong hệ thống như Task 15.2), hay có cần tích hợp API Refund tự động của VNPay?
4. **Tự động hủy/hết hạn đơn VNPay chưa thanh toán**:
   - Nếu khách đặt đơn VNPay nhưng bỏ ngang không thanh toán sau X phút/giờ, có cần job tự hủy đơn + hoàn kho trong Task 16, hay để khách tự bấm "Thanh toán lại" hoặc "Hủy đơn" thủ công trong MVP?

---

## 13. Lộ trình triển khai đề xuất

- **Task 16.1**: Phân tích & thiết kế tích hợp VNPay *(Đã hoàn thành trong tài liệu này)*.
- **Task 16.2**: Database & Backend VNPay (`V5__add_vnpay_payment_transactions.sql`, `PaymentMethod.VNPAY`, `PaymentTransaction` + `PaymentTransactionItem`, `VnPaySigner` HMAC-SHA512, `VnPayService`, `VnPayController`, cập nhật `CheckoutService` & `OrderService`, Integration Tests đầy đủ cho IPN idempotency, sai chữ ký, sai số tiền, retry, hủy một phần).
- **Task 16.3**: Frontend thanh toán VNPay (chọn `COD` / `VNPay` ở `CheckoutPage`, trang `/payment/vnpay-return`, nút **Thanh toán lại** trên `OrderDetailPage` & `OrdersPage`, hiển thị badge `VNPAY`).
- **Task 16.4**: Kiểm thử E2E Sandbox (ngrok/VNPay Sandbox hoặc giả lập IPN), tinh chỉnh UX polling trạng thái và nghiệm thu toàn luồng.

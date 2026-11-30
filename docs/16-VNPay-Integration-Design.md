# 16. Thiết kế Tích hợp Thanh toán VNPay (Multi-Vendor E-commerce)

> **Trạng thái tài liệu:** Đã cập nhật theo quyết định nghiệp vụ LOCKED (Task 16.1.1). Chỉ là tài liệu thiết kế, chưa triển khai code hoặc thay đổi Database.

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
        enum status "PENDING | SUCCEEDED | FAILED | EXPIRED | CANCELLED | RECONCILIATION_REQUIRED | RECONCILED"
        varchar gateway_transaction_no "vnp_TransactionNo"
        varchar gateway_response_code "vnp_ResponseCode"
        varchar bank_code "vnp_BankCode"
        varchar pay_date "vnp_PayDate"
        enum reconciliation_outcome "NONE | REFUNDED_TO_CUSTOMER | SETTLED_MANUALLY | DUPLICATE_OR_INVALID"
        decimal reconciled_refund_amount "So tien thuc te hoan khi doi soat"
        varchar reconciliation_reference "Ma tham chieu hoan tien thu cong"
        varchar reconciliation_note "Ghi chu doi soat (bat buoc khi xu ly)"
        datetime expires_at
        datetime paid_at
        datetime reconciled_at
        bigint reconciled_by_user_id FK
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

## 7. Bảng trạng thái, thời hạn và ma trận chuyển trạng thái

### 7.1. Múi giờ & Thời hạn (Timeouts)
- **Múi giờ chuẩn**: Toàn bộ nghiệp vụ VNPay (`vnp_CreateDate`, `vnp_ExpireDate`, `expires_at`, Scheduled Job) sử dụng cố định **`Asia/Ho_Chi_Minh` (`GMT+7`)**.
- **Thời hạn giao dịch VNPay (`expires_at`)**: `15 phút` kể từ lúc tạo `PaymentTransaction` (cấu hình qua `app.vnpay.transaction-expire-minutes=15`), khớp với `vnp_ExpireDate` gửi sang VNPay.
- **Thời hạn thanh toán đơn VNPay (`order_payment_deadline`)**: `30 phút` kể từ `orders.created_at` (cấu hình qua `app.vnpay.order-expire-minutes=30`), cho phép khách thử thanh toán lại (retry) nếu lần đầu thất bại hoặc hết hạn 15 phút mà đơn vẫn còn trong cửa sổ 30 phút.

### 7.2. Trạng thái `PaymentTransaction.status`
| Trạng thái | Ý nghĩa |
|---|---|
| `PENDING` | Đã tạo URL VNPay, đang chờ IPN từ cổng thanh toán (`expires_at` chưa quá hạn) |
| `SUCCEEDED` | IPN hợp lệ xác nhận `vnp_ResponseCode = '00'` và `vnp_TransactionStatus = '00'`, đã phân bổ `PAID` hợp lệ |
| `FAILED` | IPN báo giao dịch thất bại (`vnp_ResponseCode != '00'`) |
| `EXPIRED` | Quá `expires_at` mà chưa nhận được IPN thành công (do Scheduled Job hoặc kiểm tra biên đóng lại) |
| `CANCELLED` | Giao dịch `PENDING` cũ bị đóng khi khách tạo giao dịch retry mới |
| `RECONCILIATION_REQUIRED` | IPN báo **thành công** (`00`/`00`) nhưng đến muộn sau khi giao dịch đã `EXPIRED`/`CANCELLED`, hoặc `SellerOrder`/`Payment` không còn hợp lệ để phân bổ `PAID` — cần Admin đối soát thủ công |
| `RECONCILED` | Admin đã xử lý xong đối soát thủ công (hoàn tiền trên VNPay Merchant Portal hoặc xác nhận khớp sổ) |

### 7.3. Ma trận chuyển trạng thái `PaymentTransaction` & đồng bộ `Payment`
| Trạng thái hiện tại | Sự kiện | Trạng thái mới `PaymentTransaction` | Tác động lên `payments` (theo `payment_transaction_items`) |
|---|---|---|---|
| *(Chưa có)* | Tạo URL thanh toán VNPay (hoặc Retry với `txn_ref` mới) | `PENDING` | Nếu còn giao dịch `PENDING` cũ của cùng `Order` → đóng sang `CANCELLED` trước khi tạo `txn_ref` mới |
| `PENDING` | IPN thành công (`00`/`00`), còn trong hạn/hợp lệ và phân bổ khớp 100% | `SUCCEEDED` | Cập nhật có điều kiện `PENDING → PAID`, `paidAt = now`, `collectedBy = 'VNPAY'` |
| `PENDING` | IPN thất bại (`!= 00`) | `FAILED` | Giữ `PENDING` (cho phép retry trong thời hạn đơn) |
| `PENDING` | Scheduled Job quét quá `expires_at` | `EXPIRED` | Giữ `PENDING`; nếu quá `order_payment_deadline`, Job hủy `SellerOrder` (`PENDING → CANCELLED`), hoàn kho & hoàn voucher |
| `EXPIRED` / `CANCELLED` | IPN thành công (`00`/`00`) đến muộn / đúng thời điểm biên | `RECONCILIATION_REQUIRED` | **Không** tự chuyển `SellerOrder`/`Payment` sang `PAID`; lưu đầy đủ `gateway_transaction_no`, `pay_date`, `bank_code` |
| `PENDING` | IPN thành công (`00`/`00`) nhưng có `SellerOrder` đã `CANCELLED` hoặc tiền phân bổ không khớp | `RECONCILIATION_REQUIRED` | **Không** tự phân bổ `PAID` sai lệch; lưu bằng chứng để Admin đối soát |
| `SUCCEEDED` / `RECONCILIATION_REQUIRED` / `RECONCILED` | IPN gửi lặp lại | *(Không đổi)* | Không đổi; trả `{ "RspCode": "02", "Message": "Order already confirmed" }` |
| `RECONCILIATION_REQUIRED` | Admin đối soát `SETTLED_MANUALLY` (toàn bộ `SellerOrder` & `Payment` còn `PENDING`) | `RECONCILED` | Trong cùng transaction: cập nhật có điều kiện các `Payment` liên quan `PENDING → PAID` (`paidAt = now`, `collectedBy = 'VNPAY'`); `SellerOrder` giữ `PENDING` để Seller xác nhận bình thường; không sửa snapshot tiền hay bằng chứng IPN ban đầu |
| `RECONCILIATION_REQUIRED` | Admin đối soát `REFUNDED_TO_CUSTOMER` hoặc `DUPLICATE_OR_INVALID` | `RECONCILED` | Không cập nhật `Payment` thành `PAID`, không sửa snapshot tài chính hay bằng chứng IPN ban đầu; ghi nhận người xử lý, thời điểm, kết quả, số tiền/mã tham chiếu hoàn (nếu có) và ghi chú |
| `RECONCILED` (`SETTLED_MANUALLY`) | Scheduled Job quét đơn quá hạn | *(Không đổi)* | `Payment` đã `PAID`; **chặn** Scheduled Job hủy đơn, `SellerOrder` tiếp tục quy trình Seller bình thường |
| `RECONCILED` (`REFUNDED_TO_CUSTOMER` / `DUPLICATE_OR_INVALID`) | Scheduled Job quét sau `order_payment_deadline` (mọi giao dịch khác không thuộc nhóm chặn) | *(Không đổi)* | Cho phép Job hủy `SellerOrder` còn `PENDING` (`PENDING → CANCELLED`), chuyển `Payment` chưa `PAID` (`PENDING → CANCELLED`), hoàn kho & hoàn voucher 1 lần |

---

## 8. API Contract dự kiến

| Method | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| POST | `/api/v1/orders` | `CUSTOMER` | Bổ sung trường tùy chọn `paymentMethod` (`COD` \| `VNPAY`, mặc định `COD`) |
| POST | `/api/v1/payments/vnpay/create` | `CUSTOMER` | Body `{ "orderId": 123 }`. Kiểm tra `order.user_id`, có ít nhất 1 `Payment` `VNPAY` + `PENDING` thuộc `SellerOrder` chưa hủy. Trả `{ "transactionId", "txnRef", "paymentUrl", "amount", "expiresAt" }` |
| GET | `/api/v1/payments/vnpay/return-verify` | `CUSTOMER` | Nhận toàn bộ query `vnp_*` từ Frontend trang Return, verify `vnp_SecureHash` trên Backend, trả trạng thái giao dịch hiện tại trong DB (chỉ đọc, **không cập nhật PAID**) |
| GET | `/api/v1/payments/vnpay/ipn` | `PUBLIC` (xác thực bằng HMAC-SHA512) | Webhook VNPay gọi server-to-server. Trả JSON chuẩn VNPay `{ "RspCode": "...", "Message": "..." }` |
| GET | `/api/v1/orders/{orderId}/payment-status` | `CUSTOMER` | Tra cứu trạng thái thanh toán của Order (bao gồm giao dịch gần nhất và trạng thái từng `SellerOrder`) |
| GET | `/api/v1/admin/payments/reconciliation` | `ADMIN` | Danh sách `PaymentTransaction` ở trạng thái `RECONCILIATION_REQUIRED` (hoặc lọc theo `status`) |
| PUT | `/api/v1/admin/payments/transactions/{id}/reconcile` | `ADMIN` | Xác nhận đối soát thủ công (`RECONCILIATION_REQUIRED → RECONCILED`) với `outcome`, `refundAmount`, `refundReference`, `note` |

---

## 9. Các tình huống lỗi, xử lý biên và Scheduled Job

1. **Customer quay về Return URL nhưng giả mạo tham số**: `return-verify` luôn kiểm tra `vnp_SecureHash` bằng `HashSecret` và **chỉ đọc trạng thái từ DB**, không bao giờ tự set `PAID` tại Return URL.
2. **Customer đóng trình duyệt / mất mạng sau khi trả tiền trên VNPay**: VNPay vẫn gọi `vnp_IpnUrl` server-to-server để cập nhật `SUCCEEDED` + `PAID`. Khi khách mở lại `OrderDetailPage`, FE thấy trạng thái đã `PAID`.
3. **IPN đến trước hoặc sau Return URL**:
   - IPN đến trước: Return URL đọc DB thấy `SUCCEEDED` → hiển thị thành công ngay.
   - IPN đến sau vài giây: Return URL hiển thị "Đang xác nhận thanh toán..." và polling `GET /orders/{orderId}/payment-status` trong thời gian ngắn.
4. **IPN gửi lặp lại, sai chữ ký, sai số tiền hoặc sai mã giao dịch**:
   - Sai chữ ký `vnp_SecureHash` → trả `RspCode: "97"`.
   - Không tìm thấy `vnp_TxnRef` → trả `RspCode: "01"`.
   - `vnp_Amount` không khớp `transaction.amount * 100` → trả `RspCode: "04"`.
   - Đã ở trạng thái kết thúc thành công/đã xử lý (`SUCCEEDED` / `RECONCILIATION_REQUIRED` / `RECONCILED`) → trả `RspCode: "02"` (idempotent).
5. **Quy tắc Retry & Chống 2 giao dịch cùng thanh toán**:
   - Mỗi lần thanh toán lại bắt buộc sinh `txn_ref` mới duy nhất.
   - Lock `Order` bằng `SELECT id FROM orders WHERE id = :id FOR UPDATE` trước khi tạo `PaymentTransaction`.
   - Chặn nếu đã có `PaymentTransaction` `SUCCEEDED` hoặc `RECONCILIATION_REQUIRED`, hoặc nếu `Order` đã quá `order_payment_deadline`.
   - Nếu đang có `PaymentTransaction` `PENDING` cũ chưa quá hạn → chuyển bản ghi cũ sang `CANCELLED` trong cùng transaction trước khi tạo `PENDING` mới.
6. **Chặn hủy khi đang có VNPay transaction `PENDING` & Xử lý đơn nhiều SellerOrder**:
   - Theo quyết định đã khóa: **không** cho Customer/Seller hủy `SellerOrder` khi `Order` đang có `PaymentTransaction` `PENDING` (`409 PAYMENT_TRANSACTION_PENDING`). Chỉ cho hủy khi mọi giao dịch của `Order` đã kết thúc an toàn (`FAILED`/`EXPIRED`/`CANCELLED`) và `Payment` vẫn `PENDING`.
   - Nếu 1 `SellerOrder` đã được hủy hợp lệ trước khi khách bấm "Thanh toán lại", Backend tính lại tổng tiền từ các `SellerOrder` chưa hủy có `Payment = PENDING` và đóng băng danh sách đó vào `payment_transaction_items`.
7. **Chuẩn hóa thứ tự khóa Database (`Order → PaymentTransaction`) & Xử lý IPN đến muộn / biên**:
   - **Thứ tự khóa thống nhất chống deadlock**: Mọi luồng có khả năng tranh chấp (`IPN`, `Create/Retry`, `Cancel SellerOrder`, `Scheduled Job`) đều bắt buộc khóa theo thứ tự **`Order (FOR UPDATE) → PaymentTransaction`**, sau đó mới cập nhật `SellerOrder` / `Payment`. Tuyệt đối không khóa hoặc cập nhật `PaymentTransaction` trước khi khóa `Order` nếu trong cùng transaction có bước thao tác/khóa `Order`.
   - **IPN Handler**: Tra cứu `orderId` từ `txn_ref` (read-only) → khóa `Order` (`SELECT id FROM orders WHERE id = :orderId FOR UPDATE`) → khóa/đọc `PaymentTransaction` → thực hiện conditional update (`WHERE id = :txId AND status = 'PENDING'`). Nếu `affectedRows == 0` do luồng khác vừa cập nhật trạng thái: kiểm tra lại trạng thái mới (nếu `SUCCEEDED`/`RECONCILIATION_REQUIRED`/`RECONCILED` thì trả `RspCode: "02"`, nếu `EXPIRED`/`CANCELLED` và IPN báo `00`/`00` thì chuyển `RECONCILIATION_REQUIRED`). Nếu có lỗi bất ngờ trong transaction → rollback toàn bộ.
   - **IPN thành công đến muộn hoặc lệch phân bổ**: Nếu IPN báo `00`/`00` khi `PaymentTransaction` đã `EXPIRED`/`CANCELLED`, hoặc bất kỳ `SellerOrder` nào trong `payment_transaction_items` đã `CANCELLED` / `Payment` không còn `PENDING` / tổng tiền phân bổ không khớp:
     - **Tuyệt đối không** đánh dấu `SellerOrder` hay `Payment` là `PAID`, và **không** bỏ qua im lặng.
     - Lưu đầy đủ bằng chứng cổng (`gateway_transaction_no`, `gateway_response_code`, `bank_code`, `pay_date`, `reconciliation_note`), chuyển `PaymentTransaction` sang **`RECONCILIATION_REQUIRED`**, trả `RspCode: "00"` để VNPay dừng retry.
   - **Luồng Admin Reconciliation (`RECONCILIATION_REQUIRED → RECONCILED`)**:
     - Khóa theo thứ tự **`Order (FOR UPDATE) → PaymentTransaction`** trong cùng một `@Transactional` và dùng conditional update `WHERE id = :id AND status = 'RECONCILIATION_REQUIRED'` để đảm bảo chỉ chuyển sang `RECONCILED` đúng 1 lần (chống 2 Admin thao tác đồng thời hoặc xử lý lặp; nếu `affectedRows == 0` trả `409 Conflict`). Tuyệt đối **không** ghi đè bằng chứng IPN ban đầu (`gateway_transaction_no`, `gateway_response_code`, `bank_code`, `pay_date`) và **không** sửa snapshot tài chính của `orders`/`seller_orders`.
     - **3 kết quả xử lý hợp lệ (`reconciliation_outcome`)**:
       1. **`SETTLED_MANUALLY` (Xác nhận thanh toán thủ công để đơn tiếp tục quy trình)**:
          - Admin bắt buộc xác minh giao dịch thực tế trên VNPay Merchant Portal (số tiền nhận được khớp `transaction.amount`, mã giao dịch và danh sách `payment_transaction_items`) và nhập `reconciliation_reference` + `reconciliation_note`.
          - **Điều kiện bắt buộc**: **Tất cả** `SellerOrder` trong `payment_transaction_items` phải chưa bị hủy (`status == PENDING`), **tất cả** `Payment` tương ứng phải đang `PENDING` (chưa `PAID`, chưa `CANCELLED`, chưa `REFUNDED`), và tổng `allocated_amount` khớp `transaction.amount`.
          - Nếu **bất kỳ** `SellerOrder` nào đã bị hủy hoặc `Payment` không còn `PENDING`: **từ chối `SETTLED_MANUALLY`** (`409 Conflict`), không cho phân bổ một phần; Admin phải chuyển sang hoàn tiền (`REFUNDED_TO_CUSTOMER`) hoặc đóng vô hiệu (`DUPLICATE_OR_INVALID`).
          - Khi hợp lệ: cập nhật `PaymentTransaction → RECONCILED` và cập nhật có điều kiện toàn bộ `Payment` liên quan `PENDING → PAID` (`paidAt = now`, `collectedBy = 'VNPAY'`) trong cùng transaction (nếu bất kỳ `Payment` nào `affectedRows == 0` → rollback toàn bộ). `SellerOrder` giữ nguyên `PENDING` để Seller thực hiện bước `confirmSellerOrder` bình thường, **không** tự bỏ qua bước xác nhận của Seller.
       2. **`REFUNDED_TO_CUSTOMER` (Đã hoàn tiền thủ công cho khách)**:
          - Chỉ xác nhận sau khi Admin đã thực sự hoàn tiền trên VNPay Merchant Portal; bắt buộc nhập `reconciled_refund_amount > 0`, `reconciliation_reference` và `reconciliation_note`.
          - Không cập nhật `Payment` thành `PAID` và không tiếp tục xử lý đơn đã hoàn tiền.
          - **Xử lý khi đã hoàn tiền trên VNPay Merchant Portal nhưng hệ thống gặp lỗi giữa chừng (DB/mạng lỗi trước khi commit `RECONCILED`)**: Vì transaction DB đã rollback nên `PaymentTransaction` vẫn nằm ở `RECONCILIATION_REQUIRED`; Admin chỉ cần thực hiện lại thao tác `reconcile` với cùng `outcome = REFUNDED_TO_CUSTOMER` và cùng `reconciliation_reference` để ghi nhận kết quả, **không** thao tác hoàn tiền lại trên VNPay Merchant Portal.
       3. **`DUPLICATE_OR_INVALID` (Giao dịch trùng / không hợp lệ / không phát sinh thu tiền)**:
          - Bắt buộc ghi nhận `reconciliation_note` và bằng chứng; không cập nhật `Payment` thành `PAID` và không thay đổi snapshot tài chính.
     - Chặn chuyển `RECONCILIATION_REQUIRED → RECONCILED` nếu thiếu `reconciliation_outcome` hợp lệ hoặc thiếu trường bắt buộc tương ứng.
8. **Scheduled Job hết hạn (Idempotent, khóa `Order → PaymentTransaction` & Rollback an toàn)**:
   - Chạy định kỳ (VD: mỗi 1–2 phút), lấy danh sách `orderId` ứng viên (read-only) rồi xử lý **từng `Order` trong một `TransactionTemplate` độc lập** để lỗi ở một đơn không ảnh hưởng đơn khác:
     - **Bước 1**: Khóa `Order` trước (`SELECT id FROM orders WHERE id = :orderId FOR UPDATE`).
     - **Bước 2**: Đóng các `PaymentTransaction` quá hạn của `Order` đó bằng conditional update: `UPDATE payment_transactions SET status = 'EXPIRED' WHERE order_id = :orderId AND status = 'PENDING' AND expires_at <= :now`.
     - **Bước 3 (Kiểm tra toàn bộ giao dịch & điều kiện hủy)**: Chỉ cho phép hủy khi `Order` đã quá `order_payment_deadline`, **không** có `Payment` nào của `Order` ở trạng thái `PAID`, **và toàn bộ `PaymentTransaction` của `Order` đều không rơi vào bất kỳ trường hợp chặn nào dưới đây** (nếu một `Order` có nhiều `PaymentTransaction`, chỉ cần **1** giao dịch thuộc nhóm chặn thì vẫn không được hủy):
       - **Chặn hủy** nếu tồn tại giao dịch có:
         - `status == 'PENDING'` (còn hạn `expires_at > now`).
         - `status == 'SUCCEEDED'`.
         - `status == 'RECONCILIATION_REQUIRED'` (chờ Admin xử lý).
         - `status == 'RECONCILED'` với `reconciliation_outcome == 'SETTLED_MANUALLY'` (đã xác nhận thanh toán thủ công, đơn tiếp tục quy trình Seller).
       - **Cho phép hủy** khi mọi giao dịch của `Order` đều chỉ ở các trạng thái `FAILED`, `EXPIRED`, `CANCELLED`, hoặc `RECONCILED` với `reconciliation_outcome IN ('REFUNDED_TO_CUSTOMER', 'DUPLICATE_OR_INVALID')`.
     - **Bước 4 (Hủy có điều kiện & giải phóng tài nguyên)**: Chuyển từng `SellerOrder` còn `PENDING` bằng conditional update (`WHERE id = :id AND status = 'PENDING'`) sang `CANCELLED` (lý do `"Payment expired"` hoặc `"Payment closed after reconciliation"`). Chỉ khi `affectedRows == 1`, Job mới hoàn kho (`incrementStock` theo `variantId` tăng dần), chuyển `Payment` (`PENDING → CANCELLED`), giải phóng `VoucherUsage` (`APPLIED → RELEASED`, giảm `used_count`) và đồng bộ `recalculateParentOrderStatus(orderId)`, giữ nguyên snapshot tài chính. Nếu có lỗi, toàn bộ transaction của `Order` đó rollback sạch sẽ để lần quét sau chạy lại an toàn mà không hoàn kho/voucher 2 lần.
9. **Return & Refund sau khi thanh toán VNPay**: `ReturnService.confirmRefundByAdmin` giữ nguyên quy trình thủ công qua Admin & VNPay Merchant Portal (`PaymentStatus.PAID → REFUNDED`), không tích hợp Refund API trong MVP.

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
- **Order & SellerOrder**: Snapshot tài chính giữ nguyên. **Seller chỉ được `confirmSellerOrder` đối với đơn `VNPAY` khi `Payment.paymentStatus == PAID`** (`COD` giữ nguyên quy trình hiện tại). Customer/Seller không được hủy `SellerOrder` trong lúc có `PaymentTransaction` `PENDING`.
- **Return & Refund**: Tương thích sẵn vì `PaymentStatus.PAID → REFUNDED` đã có trong `ReturnService` (hoàn tiền thủ công qua Admin & VNPay Merchant Portal).

---

## 12. Các quyết định đã chốt & Điểm cấu hình còn lại

### 12.1. Quyết định nghiệp vụ đã LOCKED (Task 16.1.1 → ADR-027)
1. **Điều kiện Seller xác nhận đơn VNPay**: Seller chỉ được xác nhận xử lý đơn `VNPAY` khi `Payment.paymentStatus == PAID`. `COD` giữ nguyên quy trình hiện tại.
2. **Chặn hủy khi đang có giao dịch `PENDING`**: Không cho Customer/Seller hủy `SellerOrder` khi đang có `PaymentTransaction` `PENDING`. Chỉ cho hủy khi giao dịch đã kết thúc an toàn (`FAILED`/`EXPIRED`/`CANCELLED`).
3. **Hoàn tiền VNPay trong MVP**: Admin xác nhận hoàn tiền thủ công qua VNPay Merchant Portal (`PAID → REFUNDED`), chưa tích hợp VNPay Refund API.
4. **Scheduled Job hết hạn**: Tự động đóng giao dịch `PENDING → EXPIRED` và hủy đơn `VNPAY` quá hạn chưa thanh toán, giải phóng tồn kho & voucher đúng nghiệp vụ hiện tại.
5. **IPN đến muộn / lệch đối soát**: Ghi nhận bằng chứng và chuyển `RECONCILIATION_REQUIRED` để Admin đối soát thủ công; tuyệt đối không tự bỏ qua hay đánh dấu `PAID` sai lệch.

### 12.2. Tham số vận hành mặc định (có thể điều chỉnh qua biến môi trường khi triển khai Task 16.2)
- Thời hạn mỗi giao dịch VNPay (`vnp_ExpireDate`): `15 phút` (`app.vnpay.transaction-expire-minutes=15`).
- Thời hạn thanh toán toàn đơn VNPay trước khi Scheduled Job tự hủy: `30 phút` (`app.vnpay.order-expire-minutes=30`), múi giờ `Asia/Ho_Chi_Minh`.

---

## 13. Lộ trình triển khai đề xuất

- **Task 16.1**: Phân tích & thiết kế tích hợp VNPay *(Đã hoàn thành trong tài liệu này)*.
- **Task 16.2**: Database & Backend VNPay (`V5__add_vnpay_payment_transactions.sql`, `PaymentMethod.VNPAY`, `PaymentTransaction` + `PaymentTransactionItem`, `VnPaySigner` HMAC-SHA512, `VnPayService`, `VnPayController`, cập nhật `CheckoutService` & `OrderService`, Integration Tests đầy đủ cho IPN idempotency, sai chữ ký, sai số tiền, retry, hủy một phần).
- **Task 16.3**: Frontend thanh toán VNPay (chọn `COD` / `VNPay` ở `CheckoutPage`, trang `/payment/vnpay-return`, nút **Thanh toán lại** trên `OrderDetailPage` & `OrdersPage`, hiển thị badge `VNPAY`).
- **Task 16.4**: Kiểm thử E2E Sandbox (ngrok/VNPay Sandbox hoặc giả lập IPN), tinh chỉnh UX polling trạng thái và nghiệm thu toàn luồng.

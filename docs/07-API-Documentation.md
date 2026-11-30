# 7. Thiết kế API – Hợp đồng triển khai MVP

> Các endpoint dưới đây là thiết kế API ban đầu, không có nghĩa tất cả đã được triển khai. Khi code phải đặc tả DTO, response, mã lỗi, phân trang và quyền truy cập. Không tự tạo endpoint trái với nghiệp vụ hoặc schema.

## 7.1. Quy ước chung
- Base path: `/api/v1`.
- JSON request/response.
- Bearer JWT cho endpoint yêu cầu đăng nhập.
- Controller nhận/trả DTO; không expose JPA Entity.
- Backend tự xác định user hiện tại từ Security Context; không nhận `userId` để quyết định quyền.
- Seller endpoint luôn giới hạn theo Store của Seller hiện tại.
- Customer endpoint luôn giới hạn theo dữ liệu của Customer hiện tại.
- Client không được gửi giá cuối cùng, shipping total hoặc trạng thái nhạy cảm để Backend tin trực tiếp.

## 7.2. Authentication và User

| Method | Endpoint | Chức năng |
|---|---|---|
| POST | `/auth/register` | Đăng ký Customer |
| POST | `/auth/login` | Đăng nhập |
| POST | `/auth/logout` | Đăng xuất/thu hồi token nếu cơ chế triển khai hỗ trợ |
| GET | `/users/me` | Lấy hồ sơ người dùng hiện tại |
| PUT | `/users/me` | Cập nhật hồ sơ hiện tại |

## 7.3. Address

| Method | Endpoint | Chức năng |
|---|---|---|
| GET | `/addresses` | Danh sách địa chỉ của Customer hiện tại (mặc định lên đầu) |
| POST | `/addresses` | Tạo địa chỉ mới (tự bỏ mặc định cũ nếu đặt mặc định) |
| PUT | `/addresses/{id}` | Cập nhật địa chỉ thuộc Customer hiện tại |
| PUT | `/addresses/{id}/default` | Đặt địa chỉ thuộc Customer hiện tại làm mặc định |
| DELETE | `/addresses/{id}` | Xóa địa chỉ thuộc Customer hiện tại (tự chuyển mặc định nếu xóa địa chỉ mặc định) |

Tất cả endpoint `/api/v1/addresses/**` chỉ cho phép vai trò `CUSTOMER`; `userId` lấy từ Security Context. Checkout phải copy snapshot địa chỉ vào Order; không chỉ lưu một tham chiếu Address.

## 7.4. Seller Application và Store

| Method | Endpoint | Chức năng |
|---|---|---|
| POST | `/seller-applications` | Gửi hồ sơ mở Store |
| GET | `/seller-applications/me` | Xem hồ sơ của mình |
| GET | `/admin/seller-applications` | Admin xem hồ sơ |
| PUT | `/admin/seller-applications/{id}/approve` | Duyệt |
| PUT | `/admin/seller-applications/{id}/reject` | Từ chối |
| GET | `/stores/{id}` | Xem Store công khai |
| GET | `/seller/stores/me` | Seller xem Store của mình |
| PUT | `/seller/stores/me` | Seller cập nhật Store của mình |

## 7.5. Category, Product và Variant

| Method | Endpoint | Chức năng |
|---|---|---|
| GET | `/categories` | Danh sách danh mục |
| POST | `/admin/categories` | Admin tạo danh mục |
| PUT | `/admin/categories/{id}` | Admin cập nhật danh mục |
| DELETE | `/admin/categories/{id}` | Admin xóa/ẩn danh mục theo quy tắc |
| GET | `/products` | Danh sách sản phẩm |
| GET | `/products/{id}` | Chi tiết sản phẩm và variants |
| GET | `/products/search` | Tìm kiếm/lọc/sắp xếp/phân trang |
| POST | `/seller/products` | Seller tạo Product và Variant |
| PUT | `/seller/products/{id}` | Seller cập nhật Product thuộc Store mình |
| DELETE | `/seller/products/{id}` | Seller xóa mềm/ẩn Product theo DDL |
| POST | `/seller/products/{productId}/variants` | Tạo Variant |
| PUT | `/seller/variants/{variantId}` | Cập nhật Variant thuộc Store mình |
| DELETE | `/seller/variants/{variantId}` | Ngừng hoạt động Variant theo quy tắc |

MVP dùng flat variants. Chưa cần endpoint quản lý attribute động trừ khi phạm vi được thay đổi. Giá lọc/sắp xếp sản phẩm phải tính từ giá các Variant theo query; không giả định có `products.min_price`.

## 7.6. Cart và Checkout

| Method | Endpoint | Chức năng |
|---|---|---|
| GET | `/cart` | Xem giỏ hiện tại |
| POST | `/cart/items` | Thêm Variant vào giỏ |
| PUT | `/cart/items/{id}` | Cập nhật số lượng |
| DELETE | `/cart/items/{id}` | Xóa một Cart Item |
| POST | `/orders` | Checkout các `cartItemIds` đã chọn (`paymentMethod`: `COD` mặc định hoặc `VNPAY`) |
| POST | `/payments/vnpay/create` | Customer khởi tạo giao dịch VNPay (`PaymentTransaction` + `paymentUrl` ký `HMAC-SHA512`) cho `Order` `VNPAY` |
| POST | `/payments/vnpay/retry` | Customer thanh toán lại VNPay (`txnRef` mới, đóng `PENDING` cũ nếu có, tính lại allocation theo `SellerOrder` chưa hủy) |
| GET | `/payments/vnpay/ipn` | Public webhook VNPay server-to-server: xác minh `vnp_SecureHash`, `vnp_TmnCode`, `vnp_CurrCode`, `vnp_TxnRef`, `vnp_Amount` và allocation; trả `{ "RspCode", "Message" }` |
| GET | `/payments/vnpay/return-verify` | Customer xác minh chữ ký Return URL và **chỉ đọc** trạng thái giao dịch từ DB (không cập nhật `PAID`) |
| GET | `/orders/my` | Lịch sử Order của Customer (mỗi `SellerOrder` kèm `shipment` tóm tắt nếu có) |
| GET | `/orders/{id}` | Chi tiết Order của chính Customer (mỗi `SellerOrder` kèm `shipment` tóm tắt nếu có) |
| PUT | `/seller-orders/{id}/cancel` | Customer hủy Seller Order nếu PENDING và thuộc mình |
| GET | `/seller/orders` | Seller xem Seller Order của Store mình |
| GET | `/seller/orders/{id}` | Seller xem chi tiết đơn của Store mình |
| PUT | `/seller/orders/{id}/confirm` | Seller xác nhận đơn |
| PUT | `/seller/orders/{id}/processing` | Seller bắt đầu chuẩn bị hàng |
| PUT | `/seller/orders/{id}/ship` | Seller đánh dấu gửi hàng, tạo/cập nhật Shipment |
| PUT | `/seller/orders/{id}/cancel` | Seller hủy đơn PENDING/CONFIRMED của Store mình |

`POST /orders` chỉ nhận lựa chọn Cart Item và thông tin checkout cần thiết. Backend tự tính giá, nhóm Store, tạo Order cha/con, Payment COD, trừ kho và xóa đúng Cart Item đã chọn trong transaction.

`PUT /seller-orders/{id}/cancel` (Customer) và `PUT /seller/orders/{id}/cancel` (Seller) nhận body tùy chọn `{ "reason": "..." }` (tối đa 1000 ký tự), thực hiện cập nhật có điều kiện sang `CANCELLED`, hoàn kho tăng dần theo `variantId`, hủy Payment COD đang `PENDING` và đồng bộ `orders.order_status` trong một transaction.

### VNPay IPN & Return Verify (Task 16.2.2a)
- `GET /api/v1/payments/vnpay/ipn` (Public, không cần JWT):
  - Xác minh `vnp_SecureHash` (`HMAC-SHA512` constant-time qua `VnPaySigner`), `vnp_TmnCode`, `vnp_CurrCode` (nếu có), `vnp_TxnRef`, `vnp_Amount == transaction.amount * 100`.
  - Khóa theo thứ tự `Order (FOR UPDATE) → PaymentTransaction (FOR UPDATE)` để đảm bảo idempotency và tránh deadlock/stale snapshot trên MariaDB `REPEATABLE READ`.
  - Giao dịch thành công (`vnp_ResponseCode=00` và `vnp_TransactionStatus=00`): kiểm tra toàn bộ `payment_transaction_items` (không trùng, đúng `Order`/`SellerOrder`/`Payment`, `SellerOrder` chưa `CANCELLED`, `Payment` là `VNPAY` + `PENDING`, khớp số tiền và tổng phân bổ). Hợp lệ -> `PaymentTransaction = SUCCEEDED`, cập nhật có điều kiện toàn bộ `Payment` sang `PAID` (`collectedBy = VNPAY`, `paidAt`), giữ `SellerOrder = PENDING`. Nếu trễ hạn (`EXPIRED`/`CANCELLED`/`expiresAt <= now`), mâu thuẫn (`FAILED` trước đó) hoặc allocation không hợp lệ -> chuyển `RECONCILIATION_REQUIRED` kèm bằng chứng, **không** đánh dấu `PAID`.
  - Giao dịch thất bại (`!= 00`): `PENDING → FAILED`, giữ `Payment` và `SellerOrder` ở `PENDING`.
  - Giao dịch đã ở trạng thái kết thúc/đã xác nhận (`SUCCEEDED`/`RECONCILIATION_REQUIRED`/`RECONCILED`, hoặc `FAILED` nhận lặp thất bại) -> trả `{ "RspCode": "02", "Message": "Order already confirmed" }`.
- `GET /api/v1/payments/vnpay/return-verify` (`ROLE_CUSTOMER`):
  - Xác minh `vnp_SecureHash`, `vnp_TmnCode`, `vnp_CurrCode` (nếu có), `vnp_TxnRef`, `vnp_Amount` và quyền sở hữu (`transaction.user_id == currentUserId`).
  - **Chỉ đọc** (`@Transactional(readOnly = true)`): trả trạng thái hiện tại trong DB (`transactionStatus`, `orderStatus`, `paymentConfirmed`, `pendingConfirmation`, `gatewayResponseCode`, `paidAt`, `expiresAt`), tuyệt đối không dựa vào `vnp_ResponseCode` từ trình duyệt để chuyển `Payment` sang `PAID`.
- `POST /api/v1/payments/vnpay/retry` (`ROLE_CUSTOMER`, body `{ "orderId": ... }`, trả `VnPayCreatePaymentResponse`):
  - Khóa `Order` (`SELECT ... FOR UPDATE`), kiểm tra quyền sở hữu, `Order != CANCELLED`, chưa quá `order_payment_deadline`, và không có giao dịch `SUCCEEDED`, `RECONCILIATION_REQUIRED` hoặc `RECONCILED/SETTLED_MANUALLY`.
  - Nếu tồn tại giao dịch `PENDING` cũ: khóa và đóng có điều kiện sang `CANCELLED` (nếu `expiresAt > now`) hoặc `EXPIRED` (nếu `expiresAt <= now`).
  - Tính lại allocation từ các `SellerOrder` chưa `CANCELLED` có `Payment` `VNPAY` + `PENDING`, tạo `PaymentTransaction` + `PaymentTransactionItem` mới với `txnRef` mới mà không sửa snapshot cũ.

## 7.7. Shipment và COD

| Method | Endpoint | Chức năng |
|---|---|---|
| GET | `/shipping-providers` | Seller/Admin lấy danh sách đơn vị vận chuyển `ACTIVE` (`id`, `name`, `code`, `website`) |
| GET | `/seller/orders/{id}/shipment` | Seller xem thông tin vận chuyển đơn thuộc Store mình |
| GET | `/admin/shipments/pending-delivery` | Admin xem danh sách Shipment chưa `DELIVERED` của đơn `SHIPPED` (phân trang, tìm theo `keyword`, mới nhất trước) |
| PUT | `/admin/shipments/{id}/delivered` | Admin/operator xác nhận giao thành công trong MVP |
| GET | `/admin/payments/pending` | Admin xem danh sách COD `PENDING` của đơn `DELIVERED` (phân trang, tìm theo `keyword`, mới nhất trước) |
| PUT | `/admin/payments/{id}/mark-paid` | Admin xác nhận đã thu tiền COD (`PENDING → PAID`) |
| GET | `/admin/payments/reconciliation` | Admin xem danh sách giao dịch VNPay cần đối soát (`status` mặc định `RECONCILIATION_REQUIRED`, lọc theo `status`, `orderId`, `keyword`, phân trang) |
| GET | `/admin/payments/transactions/{id}` | Admin xem chi tiết `PaymentTransaction`, bằng chứng VNPay và danh sách `allocations` (`SellerOrder` + `Payment`) |
| PUT | `/admin/payments/transactions/{id}/reconcile` | Admin đối soát giao dịch `RECONCILIATION_REQUIRED → RECONCILED` (`SETTLED_MANUALLY`, `REFUNDED_TO_CUSTOMER`, `DUPLICATE_OR_INVALID`) |
| POST | `/seller-orders/{sellerOrderId}/returns` | Customer tạo yêu cầu đổi trả/hoàn tiền cho đơn `DELIVERED` (trong 15 ngày) |
| GET | `/returns/my` | Customer xem danh sách yêu cầu đổi trả của mình |
| GET | `/returns/{id}` | Customer xem chi tiết yêu cầu đổi trả của mình |
| PUT | `/returns/{id}/cancel` | Customer hủy yêu cầu khi `REQUESTED` hoặc `APPROVED` |
| PUT | `/returns/{id}/dispute` | Customer khiếu nại lên Admin trong 48 giờ từ lúc `REJECTED` |
| GET | `/seller/returns` | Seller xem danh sách yêu cầu đổi trả của Store mình |
| GET | `/seller/returns/{id}` | Seller xem chi tiết yêu cầu đổi trả của Store mình (ẩn/che thông tin ngân hàng) |
| PUT | `/seller/returns/{id}/approve` | Seller chấp nhận yêu cầu đổi trả (`REQUESTED → APPROVED`) |
| PUT | `/seller/returns/{id}/reject` | Seller từ chối yêu cầu đổi trả (`REQUESTED → REJECTED`, bắt buộc lý do) |
| PUT | `/seller/returns/{id}/ship-return` | Seller cập nhật vận đơn chiều về (`APPROVED → RETURN_SHIPPED`) |
| PUT | `/seller/returns/{id}/receive` | Seller xác nhận nhận hàng hoàn (`RETURN_SHIPPED → RETURN_RECEIVED`, `restock` true/false) |
| GET | `/admin/returns` | Admin xem tất cả yêu cầu đổi trả (lọc `status`, `keyword`) |
| GET | `/admin/returns/{id}` | Admin xem chi tiết yêu cầu đổi trả |
| PUT | `/admin/returns/{id}/resolve-dispute` | Admin xử lý tranh chấp (`DISPUTED → APPROVED/REJECTED`, có thể duyệt hoàn phí ship) |
| PUT | `/admin/returns/{id}/receive` | Admin xác nhận nhận hàng hoàn thay Seller trong trường hợp tranh chấp |
| PUT | `/admin/returns/{id}/refund` | Admin xác nhận đã hoàn tiền (`RETURN_RECEIVED → REFUNDED`, yêu cầu Payment `PAID`) |

`PUT /admin/payments/{id}/mark-paid` (chỉ `ADMIN`): nhận body tùy chọn `{ "note": "..." }` (tối đa 1000 ký tự; không nhận `paidAt`, `collectedBy`, `status` từ Client). Yêu cầu Payment ở trạng thái `PENDING` và `SellerOrder` tương ứng đã ở trạng thái `DELIVERED`. Hệ thống cập nhật có điều kiện sang `PAID`, tự gán `paidAt`, `collectedBy` (`fullName` của Admin hiện tại) và `note`, trả về `PaymentResponse` (`id`, `sellerOrderId`, `paymentMethod`, `amount`, `paymentStatus`, `paidAt`, `collectedBy`, `note`, `createdAt`, `updatedAt`).

Các endpoint trên đã/đang triển khai theo schema v2.1 và workflow hiện tại. Không tạo luồng refund tự động nếu chưa đặc tả.

## 7.8. Chat

| Method | Endpoint | Chức năng |
|---|---|---|
| GET | `/conversations` | Danh sách conversation của user (`CUSTOMER`/`SELLER`), phân trang, mới nhất trước |
| POST | `/conversations` | Customer tạo hoặc mở lại conversation theo `storeId` (Store `ACTIVE`) |
| GET | `/conversations/{id}/messages` | Lịch sử tin nhắn phân trang nếu là thành viên (`CUSTOMER` hoặc chủ `Store`) |
| POST | `/conversations/{id}/messages` | Gửi tin nhắn văn bản (`TEXT`, `content` không rỗng, tối đa 5000 ký tự) nếu là thành viên |

WebSocket/STOMP, gửi file/ảnh đính kèm và trạng thái đã đọc chỉ là mở rộng sau MVP.

## 7.9. AI

| Method | Endpoint | Chức năng |
|---|---|---|
| POST | `/ai/chat` | Trợ lý mua sắm dựa trên catalog (`CUSTOMER`, body `{ "message": "..." }` tối đa 500 ký tự) |
| POST | `/ai/search` | Tìm sản phẩm bằng ngôn ngữ tự nhiên (`CUSTOMER`, body `{ "query": "..." }` tối đa 500 ký tự) |

Cả hai endpoint chỉ cho phép `CUSTOMER` (chưa đăng nhập trả `401`, `SELLER`/`ADMIN` trả `403`). Luồng xử lý:
1. Kiểm tra đầu vào & chặn các yêu cầu ngoài phạm vi (đặt/hủy đơn, sửa giá/tồn kho, xem lịch sử cá nhân → `outOfScope = true`, `products = []`).
2. Gemini (`gemini-3.8-flash` qua `GEMINI_API_KEY`) trích xuất filter có cấu trúc; Backend chuẩn hóa filter và truy vấn `ProductService` lấy tối đa 8 sản phẩm `ACTIVE` còn hàng (`totalStock > 0`).
3. Với `/ai/chat`, Gemini tư vấn/so sánh dựa trên đúng dữ liệu catalog do Backend cung cấp và Backend đối chiếu lại `recommendedProductIds` với DB (loại bỏ mọi ID không hợp lệ/tự bịa).
4. Khi Gemini timeout, vượt quota (`429`) hoặc lỗi provider, Backend tự động fallback về tìm kiếm catalog trực tiếp (`fallbackUsed = true`, `fallbackReason`).
5. Response trả về `AiAssistantResponse` (`reply`, `products` là `ProductSummaryResponse` xác thực từ DB, `appliedFilters`, `fallbackUsed`, `fallbackReason`, `outOfScope`).

## 7.10. Response và lỗi
Response thành công đề xuất:
```json
{
  "success": true,
  "message": "Request successful",
  "data": {}
}
```
Response lỗi nên có mã lỗi nghiệp vụ ổn định, message an toàn và validation details phù hợp. Không trả stack trace, SQL, token hoặc bí mật cho Client.

## 7.11. Các phần cần đặc tả trước khi hoàn thiện endpoint
- DTO request/response cụ thể và quy tắc validation.
- Mã lỗi nghiệp vụ cho hết hàng, sản phẩm ngừng bán, không đủ quyền, trạng thái không hợp lệ.
- Phân trang, sort whitelist và filter.
- Cách tính/hiển thị phí vận chuyển và discount.
- Actor được quyền xác nhận COD PAID.
- Quy tắc Product moderation/approval nếu Admin kiểm duyệt trước khi sản phẩm hiển thị.

## 7.12. Voucher Management & Public Lookup API (Task 13.2)

- **Admin API (`/api/v1/admin/vouchers`, yêu cầu role `ADMIN`)**:
  - `GET /api/v1/admin/vouchers`: Danh sách voucher `PLATFORM`/`SHIPPING` có phân trang và filter (`scopeType`, `status`, `keyword`). Từ chối `scopeType=STORE`.
  - `GET /api/v1/admin/vouchers/{id}`: Chi tiết voucher (`PLATFORM`/`SHIPPING`).
  - `POST /api/v1/admin/vouchers`: Tạo voucher `PLATFORM` hoặc `SHIPPING`.
  - `PUT /api/v1/admin/vouchers/{id}`: Cập nhật voucher.
  - `PATCH /api/v1/admin/vouchers/{id}/status`: Bật/tắt trạng thái (`ACTIVE`/`INACTIVE`).
- **Seller API (`/api/v1/seller/vouchers`, yêu cầu role `SELLER`)**:
  - `GET /api/v1/seller/vouchers`: Danh sách voucher `STORE` thuộc Store của Seller hiện tại.
  - `GET /api/v1/seller/vouchers/{id}`: Chi tiết voucher thuộc Store của Seller.
  - `POST /api/v1/seller/vouchers`: Tạo Shop Voucher (`scopeType=STORE`, `storeId` lấy từ Seller đã xác thực).
  - `PUT /api/v1/seller/vouchers/{id}`: Cập nhật Shop Voucher thuộc Store của Seller.
  - `PATCH /api/v1/seller/vouchers/{id}/status`: Bật/tắt trạng thái Shop Voucher.
- **Customer Public API (`/api/v1/vouchers`, công khai)**:
  - `GET /api/v1/vouchers`: Danh sách voucher đang khả dụng (`ACTIVE`, trong thời gian hiệu lực, còn lượt sử dụng; hỗ trợ filter `scopeType`, `storeId`).
  - `GET /api/v1/vouchers/{code}`: Tra cứu voucher công khai theo mã code (ẩn thông tin quản trị như `usedCount`, `usageLimit`, `createdByUserId`).

## 7.13. Checkout Preview & Checkout có Voucher (Task 13.3)

- `POST /api/v1/orders/checkout-preview` và `POST /api/v1/orders` bổ sung 2 trường optional (tương thích ngược khi không truyền):
  - `platformVoucherCode?: string`
  - `storeVouchers?: [{ storeId: number, voucherCode: string }]`
- `CheckoutPreviewResponse` trả thêm `appliedPlatformVoucher` và trên từng `stores[]` trả thêm `storeDiscountAmount`, `platformDiscountAmount`, `appliedStoreVoucher` (cùng `discountAmount = storeDiscountAmount + platformDiscountAmount`).
- `OrderResponse` trả thêm `appliedVouchers` (danh sách `AppliedVoucherResponse` gồm `voucherCode`, `voucherName`, `scopeType`, `storeId`, `discountAmount`) — được trả nhất quán cả ở Checkout, `GET /api/v1/orders/my` và `GET /api/v1/orders/{id}` từ snapshot `voucher_usages` trạng thái `APPLIED` (không tính lại từ cấu hình Voucher và không trả các bản ghi `RELEASED`).
- `SHIPPING` Voucher hiện trả `400 UNSUPPORTED_VOUCHER_SCOPE` khi truyền vào Checkout/Preview.

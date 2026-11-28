# 9. Kế hoạch kiểm thử

## 9.1. Mục tiêu
- Kiểm tra chức năng theo yêu cầu.
- Phát hiện lỗi nghiệp vụ và phân quyền.
- Đảm bảo dữ liệu nhất quán khi xử lý đơn.
- Kiểm tra tích hợp ReactJS, Spring Boot và MySQL.

## 9.2. Phạm vi

| Module | Nội dung |
|---|---|
| Authentication | Đăng ký, email trùng, đăng nhập sai, token hết hạn |
| Seller | Gửi hồ sơ, duyệt/từ chối, quyền Seller |
| Product | CRUD, giá không hợp lệ, tồn kho, phân trang |
| Cart | Thêm/sửa/xóa, sản phẩm ngừng bán |
| Order | Đặt hàng, thiếu kho, chia đơn, hủy đơn |
| Authorization | Truy cập đúng phạm vi Customer/Seller/Admin |
| Chat | Gửi tin, lịch sử, chặn người ngoài conversation |
| AI | Câu hỏi, không có kết quả, lỗi AI API |
| Review | Chỉ người mua hợp lệ được đánh giá |
| Shipping | Provider, mã vận đơn, trạng thái |
| Promotion | Hạn dùng, điều kiện, giới hạn lượt |

## 9.3. Cấp độ kiểm thử
- Unit Test: JUnit/Mockito cho Service.
- Integration Test: Repository, Database và API.
- API Test: Postman/Thunder Client.
- UI Test thủ công trên trình duyệt.
- Security Test cơ bản cho phân quyền và truy cập trái phép.

## 9.4. Tình huống quan trọng

### Đặt hàng
- Giỏ rỗng.
- Sản phẩm ngừng bán.
- Tồn kho không đủ.
- Giỏ có sản phẩm nhiều cửa hàng.
- Lỗi giữa quá trình tạo đơn phải rollback.
- Hai yêu cầu đồng thời mua sản phẩm cuối cùng.

### Phân quyền
- Customer gọi API Seller.
- Seller truy cập sản phẩm/đơn của cửa hàng khác.
- Người ngoài conversation đọc lịch sử chat.
- Token không hợp lệ hoặc hết hạn.

### AI
- Có sản phẩm phù hợp.
- Không tìm thấy sản phẩm.
- AI API không khả dụng.
- Đầu vào yêu cầu AI thao tác ngoài phạm vi.

## 9.5. Ghi nhận test case
Mỗi test case gồm: ID, module, tiền điều kiện, dữ liệu đầu vào, bước thực hiện, kết quả mong đợi, kết quả thực tế, Pass/Fail và ghi chú/bằng chứng.

---

## Cập nhật kết quả kiểm thử database – 25/11/2026

Đã import schema 24 bảng và seed data vào database `smartshop`. phpMyAdmin đã hiển thị quan hệ một Order tổng với hai Seller Order:
- `SS-20261125-0001-A`: 418.000đ.
- `SS-20261125-0001-B`: 470.000đ.
- Order tổng: 888.000đ.

Cần xác nhận tiếp bằng truy vấn SQL:
- Hai Payment có `payment_method = 'COD'`, trạng thái ban đầu `PENDING`.
- Tồn kho sau checkout theo Variant.
- Các kiểm thử seed này chỉ xác nhận dữ liệu mẫu; chưa thay thế unit/integration test cho logic transaction và xử lý đồng thời trong Spring Boot.


---

## Cập nhật kiểm thử Shipment Management (Task 07.5) – 28/11/2026

Đã bổ sung `ShipmentIntegrationTest` và chạy toàn bộ bộ kiểm thử Backend (`.\mvnw.cmd test`): **56/56 PASS** (0 failures, 0 errors, 0 skipped).
- **TC-SHIP-01**: Seller chuyển đơn `PROCESSING` → `SHIPPED`, tạo `Shipment` (`IN_TRANSIT`) kèm `providerId`, `trackingCode`, `note` và đồng bộ Order cha.
- **TC-SHIP-02**: Seller xem thông tin Shipment qua `GET /api/v1/seller/orders/{id}/shipment`.
- **TC-SHIP-03**: Admin xác nhận giao thành công qua `PUT /api/v1/admin/shipments/{id}/delivered`, cập nhật đồng bộ `Shipment` (`DELIVERED`), `SellerOrder` (`DELIVERED`) và Order cha (`DELIVERED`).
- **TC-SHIP-04**: Chặn gửi hàng cho đơn `CANCELLED` / `PENDING`, chặn thao tác lặp `ship` / `delivered` (`409`), rollback khi `providerId` không hợp lệ (`404`), và chặn truy cập trái phép (`403` / `401`).

---

## Cập nhật kiểm thử Order Cancellation & Stock Restoration (Task 07.7) – 28/11/2026

Đã bổ sung `OrderCancellationIntegrationTest` và chạy toàn bộ bộ kiểm thử Backend (`.\mvnw.cmd test`): **59/59 PASS** (0 failures, 0 errors, 0 skipped).
- **TC-CANCEL-01**: Customer hủy Seller Order `PENDING` thành công, hoàn đúng tồn kho, Payment chuyển `CANCELLED`, giữ nguyên snapshot tiền và đồng bộ Order cha sang `CANCELLED`.
- **TC-CANCEL-02**: Seller hủy Seller Order `PENDING`/`CONFIRMED` thuộc Store mình, không ảnh hưởng Seller Order/tồn kho của Store khác, đồng bộ Order cha khi hủy một phần.
- **TC-CANCEL-03**: Chặn hủy sai quyền (`403`), sai trạng thái (`409`), thao tác hủy lặp (`409`, không hoàn kho 2 lần) và đơn có Payment `PAID` (`409 PAYMENT_ALREADY_PAID`, giữ nguyên trạng thái & tồn kho).

---

## Cập nhật kiểm thử COD Payment Confirmation (Task 07.9) – 28/11/2026

Đã bổ sung `CodPaymentIntegrationTest` và chạy toàn bộ bộ kiểm thử Backend (`.\mvnw.cmd test`): **62/62 PASS** (0 failures, 0 errors, 0 skipped).
- **TC-COD-01**: Admin xác nhận đã thu tiền COD qua `PUT /api/v1/admin/payments/{id}/mark-paid` khi `SellerOrder` = `DELIVERED` và `Payment` = `PENDING`; kiểm tra `paymentStatus = PAID`, `paidAt != null`, `collectedBy = fullName Admin`, `note` được lưu đúng và thao tác lặp bị chặn (`409`).
- **TC-COD-02**: Chặn xác nhận khi `SellerOrder` chưa `DELIVERED` (`SHIPPED`/`PROCESSING` → `409`), chặn khi Payment ở trạng thái `PAID` / `CANCELLED` / `FAILED` (`409`), và trả `404` khi Payment không tồn tại.
- **TC-COD-03**: Kiểm tra phân quyền chỉ `ADMIN` được phép (`401` khi chưa đăng nhập, `403` cho `CUSTOMER` và `SELLER`).

---

## Cập nhật kiểm thử Admin Pending Lists (28/11/2026)

- **TC-ADM-LIST-01 (`GET /api/v1/admin/shipments/pending-delivery`)**: Admin lấy danh sách Shipment chưa `DELIVERED` của đơn `SHIPPED`, sắp xếp mới nhất trước, hỗ trợ tìm kiếm `keyword` theo `sellerOrderCode`, loại trừ đơn đã `DELIVERED`, và chặn `CUSTOMER` / `SELLER` (`403`) / chưa đăng nhập (`401`).
- **TC-ADM-LIST-02 (`GET /api/v1/admin/payments/pending`)**: Admin lấy danh sách COD `PENDING` của đơn `DELIVERED`, sắp xếp mới nhất trước, hỗ trợ tìm kiếm `keyword` theo `sellerOrderCode`, loại trừ Payment `PAID` và đơn chưa `DELIVERED`, và chặn `CUSTOMER` / `SELLER` (`403`) / chưa đăng nhập (`401`).

---

## Cập nhật kiểm thử Address Management (Task 08.1) – 28/11/2026

Đã bổ sung `AddressIntegrationTest`:
- **TC-ADDR-01**: `CUSTOMER` thực hiện đầy đủ CRUD (`GET`, `POST`, `PUT`, `DELETE`), đặt/chuyển địa chỉ mặc định (`PUT /api/v1/addresses/{id}/default`) và tự động chuyển mặc định sang địa chỉ còn lại khi xóa địa chỉ mặc định.
- **TC-ADDR-02**: Cô lập dữ liệu giữa các Customer (`403 ACCESS_DENIED` khi truy cập địa chỉ của người khác), trả `404 ADDRESS_NOT_FOUND` khi ID không tồn tại và `400` khi dữ liệu không hợp lệ.
- **TC-ADDR-03**: Phân quyền chỉ `CUSTOMER` (`403` cho `SELLER` / `ADMIN`, `401` khi chưa đăng nhập).
- **TC-ADDR-04**: Kiểm chứng transaction/rollback khi `setDefaultAddress` lỗi giữa chừng — địa chỉ mặc định cũ vẫn được giữ nguyên.

---

## Cập nhật kiểm thử Chat MVP (Task 09) – 29/11/2026

Đã bổ sung `ChatIntegrationTest`:
- **TC-CHAT-01**: `CUSTOMER` tạo Conversation với Store `ACTIVE`, mở lại trả đúng Conversation cũ không tạo bản ghi trùng (`uk_conversation_customer_store`), gửi và đọc tin nhắn theo thứ tự thời gian.
- **TC-CHAT-02**: `SELLER` sở hữu Store xem được danh sách Conversation (kèm `lastMessageContent`) và trả lời tin nhắn.
- **TC-CHAT-03**: Chặn Customer khác, Seller Store khác (`403 ACCESS_DENIED`), `ADMIN` (`403`) và người chưa đăng nhập (`401`).
- **TC-CHAT-04**: Chặn nội dung rỗng / vượt 5000 ký tự (`400`), Store không tồn tại hoặc không `ACTIVE` (`404 STORE_NOT_FOUND`), và Conversation không tồn tại (`404 CONVERSATION_NOT_FOUND`).

---

## Cập nhật kiểm thử AI Shopping Assistant (Task 10.2) – 29/11/2026

Đã bổ sung `GeminiRestClientTest` (Unit Test với `MockRestServiceServer`) và `AiAssistantIntegrationTest` (Integration Test với `MockMvc` + `@MockitoBean GeminiClient`):
- **TC-AI-01 (`POST /api/v1/ai/search`)**: `CUSTOMER` tìm kiếm bằng ngôn ngữ tự nhiên trả về sản phẩm `ACTIVE` còn hàng từ DB, loại trừ sản phẩm hết hàng và sản phẩm `DRAFT`.
- **TC-AI-02 (`POST /api/v1/ai/chat`)**: Tư vấn và so sánh sản phẩm dựa trên dữ liệu DB; kiểm chứng loại bỏ ID sản phẩm do AI tự bịa (ví dụ `9999999L`) và chỉ trả `ProductSummaryResponse` xác thực từ DB.
- **TC-AI-03 (Không có sản phẩm phù hợp)**: Trả về `products = []` và thông báo phù hợp, không gọi bước tư vấn để bịa sản phẩm.
- **TC-AI-04 (Phân quyền & Validation)**: Chặn chưa đăng nhập (`401 UNAUTHORIZED`), chặn `SELLER` / `ADMIN` (`403 ACCESS_DENIED`), chặn câu hỏi rỗng hoặc vượt 500 ký tự (`400 VALIDATION_ERROR`).
- **TC-AI-05 (Ngoài phạm vi & Mutation)**: Chặn các yêu cầu đặt hàng, sửa giá/tồn kho, xem lịch sử cá nhân hoặc chủ đề ngoài mua sắm (`outOfScope = true`, `products = []`).
- **TC-AI-06 (Timeout / Quota / Lỗi API)**: Kiểm chứng `GeminiRestClient` map đúng `AI_TIMEOUT`, `AI_QUOTA_EXCEEDED` (429), `AI_PROVIDER_ERROR` (5xx), `AI_API_KEY_MISSING`, `AI_INVALID_RESPONSE`; và `AiAssistantService` fallback sang tìm kiếm catalog trực tiếp (`fallbackUsed = true`).

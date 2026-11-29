# Hợp AI -- Kế hoạch nâng cấp và quy trình phát triển

**Dự án:** SmartShop\
**Phiên bản:** 1.0\
**Ngày cập nhật:** 29/11/2026\
**Trạng thái:** Đã thống nhất định hướng

## 1. Định hướng sản phẩm

Hợp AI là trợ lý AI riêng của hệ sinh thái SmartShop. Đây không chỉ là
chatbot bán hàng hoặc công cụ tìm kiếm sản phẩm, mà là một người bạn AI
có thể trò chuyện tự nhiên về nhiều chủ đề và hỗ trợ mua sắm khi người
dùng có nhu cầu.

  -----------------------------------------------------------------------
  Thuộc tính                          Định hướng
  ----------------------------------- -----------------------------------
  Tên                                 Hợp AI

  Thương hiệu                         SmartShop AI

  Tính cách                           Thân thiện, gần gũi, hài hước vừa
                                      phải, biết lắng nghe

  Xưng hô                             Linh hoạt theo cách trò chuyện của
                                      người dùng

  Phạm vi                             Đa chủ đề: học tập, công nghệ, cuộc
                                      sống, giải trí, kiến thức và mua
                                      sắm

  Ghi nhớ                             Trong phiên trò chuyện hiện tại
                                      (session-based)

  AI Provider                         Gemini API

  Dữ liệu sản phẩm                    Catalog SmartShop

  Quyền hạn                           Tư vấn; không tự ý giao dịch hoặc
                                      thay đổi dữ liệu
  -----------------------------------------------------------------------

### Nguyên tắc trải nghiệm

-   Không ép người dùng phải hỏi về sản phẩm.
-   Không tự động quảng cáo sản phẩm trong mọi câu trả lời.
-   Trò chuyện tự nhiên, có ngữ cảnh, tránh câu trả lời rập khuôn.
-   Biết hỏi lại khi chưa đủ thông tin.
-   Trung thực về bản chất và giới hạn của AI.
-   Khi tư vấn sản phẩm, chỉ sử dụng dữ liệu có căn cứ từ catalog
    SmartShop; không bịa giá, tồn kho hoặc thông số.

## 2. Kiến trúc mục tiêu

Giữ nguyên kiến trúc Modular Monolith và công nghệ hiện tại. Chưa bổ
sung Vector Database hoặc RAG phức tạp trong giai đoạn MVP.

### Luồng xử lý đề xuất

1.  Customer gửi tin nhắn và lịch sử hội thoại trong phiên hiện tại.
2.  Backend tiếp nhận yêu cầu tại AI conversation endpoint.
3.  Conversation Orchestrator phân tích ý định, ngữ cảnh và quyết định
    hướng xử lý.
4.  Với hội thoại thông thường, Gemini tạo phản hồi trực tiếp.
5.  Với yêu cầu mua sắm, Backend truy vấn catalog thông qua các service
    hiện có.
6.  Backend xác minh dữ liệu sản phẩm và cung cấp ngữ cảnh đáng tin cậy
    cho Gemini.
7.  Hợp AI trả lời tự nhiên; đính kèm sản phẩm thực tế khi phù hợp.

### Sơ đồ khái quát

``` text
Customer
   |
   v
Hợp AI – AI Conversation API
   |
   v
Conversation Orchestrator
   |
   +------------------------------+
   |                              |
   v                              v
General Conversation       Shopping Assistant
   |                              |
   v                              v
Gemini Response             SmartShop Catalog
   |                         (Backend Services)
   |                              |
   +---------------+--------------+
                   |
                   v
       Natural Language Response
       + Product Cards (when relevant)
                   |
                   v
                Customer
```

### Nguyên tắc kỹ thuật

-   Backend là nơi điều phối và thực thi truy vấn catalog.
-   Gemini không được tự quyết định hoặc tự tạo dữ liệu giá, tồn kho,
    trạng thái sản phẩm.
-   API key chỉ được lưu và sử dụng ở Backend.
-   Giới hạn độ dài lịch sử hội thoại và số token gửi tới Gemini.
-   Duy trì xử lý lỗi rõ ràng: authentication, quota, model, timeout,
    network và provider errors.
-   Không để fallback che giấu nguyên nhân lỗi thực tế.
-   Ưu tiên tái sử dụng ProductService và các thành phần hiện có; tránh
    tạo kiến trúc trùng lặp.

## 3. Lộ trình triển khai

Triển khai lần lượt từng Task. Không giao toàn bộ lộ trình cho Agent
thực hiện cùng lúc.

### Giai đoạn 0 -- Ổn định nền tảng

#### Task 10.3.3 -- Xác nhận Gemini hoạt động thực tế

**Mục tiêu** - Xác nhận Spring Boot sử dụng đúng model Gemini đã cấu
hình. - Kiểm thử chat và search với Gemini API thực tế. - Phân biệt rõ
lỗi quota, authentication, model, timeout, network và provider. - Kiểm
tra fallback và log lỗi.

**Tiêu chí hoàn thành** - Có request thực tế được Gemini xử lý thành
công. - Response phản ánh đúng trạng thái fallback. - Log đủ thông tin
để chẩn đoán lỗi nhưng không làm lộ API key hoặc dữ liệu nhạy cảm. - Ghi
rõ các trường hợp đã kiểm thử và chưa kiểm thử.

### Giai đoạn 1 -- Xây dựng tính cách Hợp AI

#### Task 10.4.1 -- AI Persona & General Conversation

**Mục tiêu** - Xây dựng System Prompt riêng cho Hợp AI. - Cho phép trò
chuyện đa chủ đề, không giới hạn ở mua sắm. - Thiết lập phong cách thân
thiện, gần gũi và xưng hô linh hoạt. - Loại bỏ các câu trả lời cố định
không cần thiết trong luồng hội thoại thông thường.

**Tiêu chí hoàn thành** - Người dùng có thể trò chuyện về chủ đề ngoài
mua sắm. - Câu trả lời tự nhiên, phù hợp ngữ cảnh và tính cách đã thống
nhất. - Không tự động chuyển mọi câu hỏi thành tìm kiếm sản phẩm. -
Không tuyên bố có trải nghiệm hoặc cảm xúc con người như sự thật.

### Giai đoạn 2 -- Hội thoại nhiều lượt

#### Task 10.4.2 -- Session Conversation Context

**Mục tiêu** - Gửi lịch sử hội thoại cần thiết lên Backend. - Cho phép
Gemini hiểu các lượt trao đổi trước đó. - Hỗ trợ câu hỏi nối tiếp như
"còn loại nào tốt hơn không?". - Khi tạo cuộc trò chuyện mới, ngữ cảnh
phiên cũ không được sử dụng.

**Định hướng MVP** - Chưa cần lưu hội thoại vào Database. - Frontend giữ
lịch sử phiên và gửi phần lịch sử phù hợp theo request. - Backend kiểm
tra, giới hạn số lượt và độ dài nội dung. - Validate cấu trúc và kích
thước dữ liệu lịch sử do client gửi.

**Tiêu chí hoàn thành** - AI hiểu được tham chiếu tới nội dung đã nói
trong phiên. - Cuộc trò chuyện mới bắt đầu với ngữ cảnh sạch. - Có giới
hạn lịch sử và xử lý input không hợp lệ.

### Giai đoạn 3 -- AI Shopping thông minh

#### Task 10.4.3 -- Intelligent Shopping Assistant

**Mục tiêu** - Nhận diện nhu cầu mua sắm tự nhiên. - Phân tích ngân
sách, thương hiệu, mục đích sử dụng và ưu tiên. - Truy vấn catalog qua
Backend. - Giải thích vì sao sản phẩm phù hợp. - So sánh sản phẩm dựa
trên dữ liệu thực tế. - Hỏi lại khi thông tin chưa đủ.

**Tiêu chí hoàn thành** - Kết quả đáp ứng các điều kiện người dùng nêu
ra. - Giá, tồn kho và thông tin sản phẩm được lấy từ dữ liệu
SmartShop. - AI giải thích được căn cứ đề xuất. - Không có sản phẩm phù
hợp thì nói rõ, không tự bịa kết quả.

### Giai đoạn 4 -- Hoàn thiện trải nghiệm

#### Task 10.4.4 -- Conversational UI

**Mục tiêu** - Hiển thị hội thoại tự nhiên, dễ đọc. - Hỗ trợ Markdown,
danh sách và bảng so sánh khi phù hợp. - Hiển thị thẻ sản phẩm trong nội
dung phản hồi. - Có gợi ý câu hỏi tiếp theo. - Hoàn thiện trạng thái
loading, lỗi, retry và responsive.

**Tiêu chí hoàn thành** - Giao diện hỗ trợ tốt hội thoại dài. - Thẻ sản
phẩm mở đúng trang chi tiết. - Trạng thái lỗi và đang xử lý rõ ràng. -
Trải nghiệm tốt trên desktop, tablet và mobile.

### Giai đoạn 5 -- Kiểm thử và hoàn thiện

#### Task 10.4.5 -- AI Quality & Safety

**Mục tiêu** - Kiểm thử câu hỏi đa chủ đề. - Kiểm thử hội thoại nhiều
lượt và hội thoại dài. - Kiểm tra độ chính xác thông tin sản phẩm. -
Kiểm soát độ dài lịch sử, token và timeout. - Kiểm soát lỗi API và chi
phí sử dụng. - Đảm bảo AI không truy cập dữ liệu cá nhân hoặc dữ liệu
nội bộ trái phép.

**Tiêu chí hoàn thành** - Có bộ kịch bản kiểm thử rõ ràng. - Không bịa
thông tin giá, tồn kho hoặc thuộc tính sản phẩm. - Không để lỗi provider
bị biến thành câu trả lời thành công giả. - Tài liệu phản ánh đúng phạm
vi đã triển khai và kiểm thử.

## 4. Định hướng API

Đề xuất chuẩn hóa trải nghiệm hội thoại quanh endpoint:

``` http
POST /api/v1/ai/chat
```

Ví dụ request mục tiêu:

``` json
{
  "message": "Tôi muốn mua điện thoại chơi game",
  "history": [
    {
      "role": "user",
      "content": "Tôi có ngân sách 20 triệu"
    },
    {
      "role": "assistant",
      "content": "Bạn ưu tiên hiệu năng hay camera hơn?"
    }
  ]
}
```

Đây là contract định hướng, chưa phải API contract đã triển khai. Khi
bắt đầu Task 10.4.2, cần đối chiếu DTO, Controller và quy ước response
hiện tại trước khi thay đổi.

Endpoint `POST /api/v1/ai/search` có thể tiếp tục được duy trì để phục
vụ luồng tìm kiếm nhanh nếu còn cần thiết. Tuy nhiên, trải nghiệm hội
thoại chính của Hợp AI sẽ tập trung vào `/api/v1/ai/chat`.

## 5. Các quyết định kỹ thuật đã thống nhất

  -----------------------------------------------------------------------
  Hạng mục                            Quyết định
  ----------------------------------- -----------------------------------
  Backend                             Giữ Spring Boot hiện tại

  Frontend                            Giữ React hiện tại

  AI Provider                         Gemini

  Kiến trúc                           Modular Monolith hiện tại

  Database                            Không thay đổi ở MVP nếu không có
                                      yêu cầu thực tế

  Vector Database                     Chưa sử dụng

  RAG                                 Chưa triển khai trong MVP

  Conversation Storage                Session-based, chưa lưu Database

  Context                             Gửi lịch sử hội thoại có giới hạn

  Catalog                             Tái sử dụng service Backend hiện có

  API Key                             Chỉ lưu ở Backend

  Quyền giao dịch                     AI không tự đặt hàng, thanh toán
                                      hoặc thay đổi dữ liệu
  -----------------------------------------------------------------------

## 6. Quy trình phát triển và nghiệm thu

Mỗi Task được triển khai theo quy trình cố định:

1.  **Phân tích:** ChatGPT kiểm tra yêu cầu, kiến trúc và phạm vi; chuẩn
    bị prompt cụ thể cho Antigravity.
2.  **Triển khai:** Antigravity thực hiện đúng phạm vi Task, cập nhật
    tài liệu và chạy các kiểm tra phù hợp.
3.  **Kiểm thử thực tế:** Người dùng chạy ứng dụng, kiểm tra chức năng
    và cung cấp log hoặc ảnh khi có lỗi.
4.  **Push GitHub:** Người dùng commit và push thay đổi lên repository
    SmartShop.
5.  **Review source:** ChatGPT đọc code thực tế trên GitHub, đối chiếu
    API, nghiệp vụ, kiến trúc và bảo mật.
6.  **Nghiệm thu:** Chỉ chuyển Task tiếp theo khi các tiêu chí hoàn
    thành đã được đáp ứng.

### Nguyên tắc làm việc

-   Không sửa code khi chưa xác định nguyên nhân vấn đề.
-   Không chỉ dựa vào báo cáo của Agent; phải kiểm tra source thực tế.
-   Không over-engineering hoặc thêm công nghệ không cần thiết.
-   Không phá vỡ kiến trúc và nghiệp vụ SmartShop đã thống nhất.
-   Cập nhật tài liệu và Progress Log theo kết quả thực tế.
-   Phân biệt rõ: đã triển khai, đã chạy kiểm thử, đã kiểm thử thực tế
    và chưa xác minh.
-   Không tuyên bố kiểm thử thành công nếu chưa có bằng chứng tương ứng.

## 7. Trạng thái và bước tiếp theo

  Thứ tự   Task                                          Trạng thái
  -------- --------------------------------------------- ------------
  1        10.3.3 -- Xác nhận Gemini hoạt động thực tế   Tiếp theo
  2        10.4.1 -- AI Persona & General Conversation   Chờ
  3        10.4.2 -- Session Conversation Context        Chờ
  4        10.4.3 -- Intelligent Shopping Assistant      Chờ
  5        10.4.4 -- Conversational UI                   Chờ
  6        10.4.5 -- AI Quality & Safety                 Chờ

**Bước triển khai tiếp theo:** Task 10.3.3 -- xác nhận model Gemini,
request thực tế, log provider và cơ chế fallback. Sau khi nền tảng ổn
định, bắt đầu xây dựng Persona và khả năng trò chuyện đa chủ đề cho Hợp
AI.

## 8. Tầm nhìn sản phẩm

Hợp AI không chỉ là một ô chat được tích hợp vào SmartShop.

Hợp AI là trợ lý AI có bản sắc riêng: có thể trò chuyện tự nhiên, hiểu
ngữ cảnh, hỗ trợ kiến thức và đồng hành cùng người dùng trong nhiều chủ
đề. Khi người dùng cần mua sắm, Hợp AI tận dụng dữ liệu catalog
SmartShop để đưa ra tư vấn có căn cứ.

**SmartShop là nơi mua sắm. Hợp AI là người bạn đồng hành của khách hàng
trong hệ sinh thái ấy.**

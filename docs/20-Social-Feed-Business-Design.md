# SOCIAL – THIẾT KẾ NGHIỆP VỤ BẢNG TIN SMARTSHOP

**Phiên bản:** 1.1 – Business Design (LOCKED Decisions Synced)  
**Module:** Social Feed / Social Commerce  
**Nền tảng:** SmartShop – Java 21, Spring Boot, ReactJS, MariaDB  
**Trạng thái:** Đã đồng bộ các quyết định nghiệp vụ LOCKED (04/12/2026)

---

## 1. Mục tiêu và phạm vi

### 1.1. Mục tiêu

Xây dựng chức năng Bảng tin (Social Feed) tích hợp trực tiếp vào hệ thống thương mại điện tử SmartShop.

Bảng tin cho phép người dùng, cửa hàng và quản trị viên đăng tải nội dung, chia sẻ hình ảnh/video, tương tác và giới thiệu sản phẩm.

Mục tiêu không phải xây dựng một mạng xã hội độc lập như Facebook mà là tạo ra môi trường chia sẻ trải nghiệm mua sắm, hỗ trợ khám phá sản phẩm và tăng tương tác giữa khách hàng với cửa hàng.

### 1.2. Giá trị nghiệp vụ

- Tăng khả năng tiếp cận sản phẩm thông qua nội dung do người dùng tạo.
- Tạo môi trường để khách hàng chia sẻ trải nghiệm mua sắm.
- Cho phép cửa hàng quảng bá sản phẩm thông qua bài đăng.
- Tăng tương tác giữa USER và STORE.
- Kết nối hoạt động mạng xã hội với hành vi khám phá và mua hàng.

### 1.3. Quyết định nghiệp vụ đã chốt

| Nội dung | Quyết định LOCKED |
|---|---|
| Người được đăng bài | USER (bao gồm tài khoản có quyền Seller) và ADMIN |
| Danh tính trong Social Feed | Chỉ dùng danh tính cá nhân `USER`; không có danh tính `STORE` hay chuyển đổi danh tính |
| Quyền xem bài viết | Công khai (PUBLIC) — Guest được xem |
| Cách sắp xếp bảng tin | Hỗ trợ 2 chế độ: Mới nhất (`LATEST`) và Xếp hạng kết hợp độ mới & tương tác (`RANKED`) |
| Ảnh và video | Tối đa 5 file/bài viết (tối đa 5 ảnh và 1 video, được kết hợp); ảnh ≤ 5 MB, video ≤ 50 MB, không giới hạn thời lượng |
| Tương tác | Like và 6 biểu cảm cảm xúc (`LIKE`, `LOVE`, `HAHA`, `WOW`, `SAD`, `ANGRY`); 1 user = 1 reaction/bài |
| Bình luận | Có; hỗ trợ trả lời không giới hạn cấp độ (nested comment tree) |
| Xóa bình luận | Xóa/ẩn bình luận cha sẽ ẩn/xóa toàn bộ chuỗi phản hồi hậu duệ bên dưới |
| Sản phẩm | Gắn tối đa 5 sản phẩm SmartShop công khai vào bài viết |
| Chia sẻ | Chia sẻ nội bộ (copy link công khai); mỗi lần chia sẻ hợp lệ đều tăng `share_count` |
| Kiểm duyệt | Hiển thị ngay sau khi đăng (Post-moderation); báo cáo vi phạm + ADMIN ẩn/khôi phục + audit log |
| Xóa bài viết | Soft delete bài và xóa media ngay cả khi đang có báo cáo chờ xử lý; giữ lại dữ liệu báo cáo/audit |
| Thông báo tương tác | Hoãn khỏi MVP |

---

## 2. Đối tượng sử dụng và phân quyền

### 2.1. USER (bao gồm Seller)

Người dùng đã đăng ký và đăng nhập SmartShop (bao gồm cả tài khoản có quyền Seller). Trong Social Feed, Seller đăng bài và tương tác hoàn toàn bằng tài khoản cá nhân `USER` của mình; không có danh tính `STORE` riêng và không có cơ chế chuyển đổi danh tính.

Quyền:
- Xem bảng tin.
- Tạo bài viết.
- Chỉnh sửa và xóa bài viết của mình.
- Đăng tối đa 5 tệp media (tối đa 5 ảnh và 1 video).
- Thả biểu cảm vào bài viết.
- Bình luận và trả lời bình luận (nhiều cấp).
- Gắn tối đa 5 sản phẩm công khai vào bài viết.
- Chia sẻ bài viết.
- Báo cáo nội dung vi phạm.

### 2.2. ADMIN

Quản trị viên hệ thống.

Quyền:
- Xem bảng tin.
- Đăng bài thông báo chính thức bằng tài khoản của mình.
- Chỉnh sửa và xóa bài viết do mình tạo.
- Kiểm duyệt bài viết và bình luận.
- Xử lý báo cáo nội dung.
- Ẩn hoặc khôi phục nội dung theo chính sách quản trị.
- Theo dõi các hoạt động vi phạm.

Quyền quản trị không đồng nghĩa với việc được phép mạo danh người dùng khác.

### 2.3. GUEST

Khách chưa đăng nhập.

Quyền:
- Xem các bài viết công khai.
- Xem hình ảnh và video được phép truy cập công khai.
- Xem sản phẩm được gắn trong bài viết.
- Truy cập trang chi tiết sản phẩm.

Không được:
- Đăng bài.
- Thả cảm xúc.
- Bình luận.
- Chia sẻ bằng chức năng tài khoản.
- Báo cáo nội dung bằng tài khoản.

Khi Guest thực hiện hành động cần xác thực, hệ thống yêu cầu đăng nhập.

---

## 3. Chức năng nghiệp vụ

### 3.1. Quản lý bài viết – Post Management

Người dùng hợp lệ có thể tạo bài viết với các thành phần:

- Nội dung văn bản.
- Danh sách hình ảnh.
- Video đính kèm.
- Danh sách sản phẩm được gắn.
- Thời gian tạo.
- Danh tính người đăng.

Một bài viết có thể chỉ chứa văn bản, chỉ chứa media hoặc kết hợp cả hai.

Quy tắc:
1. Người dùng chỉ được chỉnh sửa hoặc xóa bài viết do chính mình sở hữu (`author_user_id`).
2. ADMIN không chỉnh sửa/xóa bài viết của người dùng khác qua luồng tác giả; ADMIN chỉ thực hiện các thao tác kiểm duyệt (ẩn/khôi phục) theo quyền quản trị.
3. Bài viết bị xóa (soft delete) không còn xuất hiện trong bảng tin công khai và tách/xóa media liên kết ngay cả khi bài viết đang có báo cáo chờ xử lý (dữ liệu báo cáo và lịch sử kiểm duyệt vẫn được lưu để kiểm toán).
4. Backend phải xác minh quyền sở hữu trước mọi thao tác ghi.

### 3.2. Hình ảnh và video – Post Media

Sử dụng hệ thống Media hiện có của SmartShop thay vì tạo hệ thống upload riêng.

Nghiệp vụ:
- Upload một hoặc nhiều ảnh.
- Upload video.
- Xem trước media trước khi đăng.
- Sắp xếp thứ tự hiển thị.
- Gỡ media khỏi bài viết.
- Hiển thị media trong bài đăng.

Yêu cầu:
- Kiểm tra định dạng, MIME thực tế và dung lượng.
- Không lưu dữ liệu nhị phân của ảnh/video trực tiếp trong bảng Post.
- Không công khai media chưa được gắn vào bài viết.
- Khi xóa bài viết hoặc gỡ media, xử lý liên kết và dọn file theo cơ chế quản lý Media hiện tại.
- Không cho phép truy cập media riêng tư thông qua việc đoán URL.

Giới hạn media đã chốt:
- Tối đa **5 tệp/bài viết**; tối đa **5 ảnh** và **1 video**; được kết hợp ảnh và video miễn tổng số tệp không vượt quá 5.
- Kiểm tra định dạng, MIME thực tế (magic header) và giới hạn dung lượng hiện có của Media Service (**5 MB/ảnh**, **50 MB/video**).
- **Không giới hạn thời lượng video** trong MVP.

### 3.3. Bảng tin – Feed

Bảng tin hiển thị các bài viết công khai của USER, STORE và ADMIN.

Hai nhóm nội dung chính:

- Bài viết mới: ưu tiên thời gian đăng gần đây.
- Bài viết nổi bật: có mức độ tương tác tốt và vẫn còn phù hợp về thời gian.

Phương án hiển thị:
- Kết hợp độ mới và mức độ tương tác.
- Không để một bài viết cũ chỉ vì nhiều lượt thích luôn chiếm vị trí đầu.
- Không để các bài viết mới hoàn toàn lấn át nội dung có giá trị.
- Hỗ trợ phân trang hoặc tải thêm dữ liệu.
- Không trả về bài viết đã xóa, bị ẩn hoặc không đủ điều kiện công khai.

Thuật toán xếp hạng chi tiết sẽ được đặc tả trong Technical Design.

### 3.4. Cảm xúc – Reaction

Người dùng đã đăng nhập có thể tương tác với bài viết bằng các biểu tượng:

- LIKE 👍
- LOVE ❤️
- HAHA 😂
- WOW 😮
- SAD 😢
- ANGRY 😡

Quy tắc:
1. Một người dùng chỉ có một reaction hiện tại trên một bài viết.
2. Người dùng có thể đổi reaction.
3. Người dùng có thể gỡ reaction.
4. Không cho phép Guest tạo reaction.
5. Reaction của chính người dùng phải được nhận diện khi tải bài viết.
6. Tổng số reaction được tính theo dữ liệu thực tế.

### 3.5. Bình luận – Comment

Người dùng đã đăng nhập có thể bình luận dưới bài viết.

Chức năng:
- Tạo bình luận.
- Chỉnh sửa bình luận của mình.
- Xóa bình luận của mình.
- Trả lời bình luận.
- Hiển thị danh sách bình luận.
- Hiển thị số lượng bình luận.

Quy tắc:
1. Người dùng chỉ được sửa hoặc xóa bình luận do mình tạo, trừ quyền kiểm duyệt (ẩn/khôi phục) của ADMIN.
2. Bình luận phải thuộc một bài viết hợp lệ (`PUBLISHED`).
3. Không cho phép bình luận vào bài viết đã bị xóa hoặc ẩn.
4. Bình luận và phản hồi phải được kiểm tra quyền truy cập ở Backend.
5. Nội dung bình luận phải được validate về độ dài và dữ liệu đầu vào.
6. **Cấu trúc bình luận (LOCKED)**: Hỗ trợ trả lời **không giới hạn cấp độ** (nested comment tree).
7. **Xóa bình luận (LOCKED)**: Khi xóa hoặc ẩn một bình luận cha, toàn bộ chuỗi phản hồi hậu duệ bên dưới cũng bị ẩn/xóa nhất quán và cập nhật lại `comment_count`.

### 3.6. Gắn sản phẩm – Product Tagging

Cho phép USER (bao gồm Seller) hoặc ADMIN gắn tối đa **5 sản phẩm** SmartShop vào một bài viết.

Ví dụ:

Một khách hàng đăng ảnh chiếc áo đã mua và gắn sản phẩm tương ứng. Người xem có thể mở thẻ sản phẩm để xem chi tiết.

Quy tắc:
1. Sản phẩm được gắn phải tồn tại trong SmartShop.
2. Backend phải xác minh sản phẩm đủ điều kiện xuất hiện trong Public Catalog.
3. Một bài viết gắn tối đa **5 sản phẩm**.
4. Mọi người dùng hợp lệ (USER, ADMIN) đều có thể gắn sản phẩm công khai từ Catalog.
5. Không tin `productId` do Frontend gửi lên mà không kiểm tra.
6. Nếu sản phẩm ngừng kinh doanh, bị ẩn hoặc không còn đủ điều kiện công khai, thẻ sản phẩm phải được xử lý phù hợp khi hiển thị (không hiển thị giá bán cũ như giá hiện hành).
7. Việc gắn sản phẩm không làm thay đổi giá, tồn kho hoặc dữ liệu đơn hàng.

Giá và trạng thái sản phẩm phải được lấy từ dữ liệu hiện tại của Catalog, không lưu bản sao giá để hiển thị như giá bán hiện hành.

### 3.7. Chia sẻ bài viết – Share

Người dùng đã đăng nhập có thể chia sẻ bài viết.

Quyết định LOCKED:
- Chia sẻ bài viết nội bộ trong SmartShop (tạo/copy liên kết truy cập bài viết công khai).
- **Mỗi lần chia sẻ hợp lệ đều tăng `share_count`**, kể cả cùng một USER chia sẻ nhiều lần (cần áp dụng biện pháp chống spam/rate limit ở tầng kỹ thuật).
- Không triển khai chia sẻ lên mạng xã hội bên ngoài hoặc repost thành bài viết mới trong MVP.

### 3.8. Báo cáo và kiểm duyệt – Moderation

Người dùng có thể báo cáo bài viết hoặc bình luận không phù hợp.

Các lý do báo cáo đề xuất:
- Nội dung spam.
- Quảng cáo sai sự thật.
- Nội dung lừa đảo.
- Nội dung phản cảm.
- Vi phạm quyền sở hữu trí tuệ.
- Nội dung khác.

ADMIN có thể:
- Xem báo cáo.
- Xem nội dung liên quan.
- Đánh dấu đã xử lý.
- Ẩn bài viết hoặc bình luận.
- Khôi phục nội dung nếu quyết định trước đó không còn phù hợp.

Mỗi hành động kiểm duyệt cần ghi nhận người thực hiện, thời gian và lý do để phục vụ kiểm tra sau này.

---

## 4. Quy tắc nghiệp vụ tổng hợp

| Mã | Quy tắc |
|---|---|
| SOCIAL-BR-01 | USER (bao gồm Seller) và ADMIN được phép đăng bài bằng tài khoản cá nhân; không có danh tính STORE riêng |
| SOCIAL-BR-02 | Bài viết trong Bảng tin có quyền xem công khai |
| SOCIAL-BR-03 | Guest chỉ có quyền xem, không được tương tác |
| SOCIAL-BR-04 | Chỉ chủ sở hữu được sửa/xóa nội dung của mình |
| SOCIAL-BR-05 | Tối đa 5 sản phẩm gắn trên 1 bài viết |
| SOCIAL-BR-06 | Sản phẩm gắn vào bài viết phải đủ điều kiện công khai |
| SOCIAL-BR-07 | Một user chỉ có một reaction hiện tại trên một bài viết |
| SOCIAL-BR-08 | Không cho phép bình luận vào bài viết đã bị ẩn hoặc xóa |
| SOCIAL-BR-09 | Media phải được quản lý qua Media Service hiện có |
| SOCIAL-BR-10 | Backend là nơi quyết định quyền hạn và tính hợp lệ của dữ liệu |
| SOCIAL-BR-11 | Nội dung bị ẩn hoặc xóa không được xuất hiện trong Feed công khai |
| SOCIAL-BR-12 | Feed kết hợp độ mới và mức độ tương tác |
| SOCIAL-BR-13 | Thao tác kiểm duyệt của ADMIN phải được ghi nhận |
| SOCIAL-BR-14 | Không được để dữ liệu tương tác tồn tại như dữ liệu hợp lệ sau khi nội dung cha bị xóa mà không có chính sách xử lý rõ ràng |

---

## 5. Luồng nghiệp vụ chính

### 5.1. Luồng đăng bài

1. USER (bao gồm Seller) hoặc ADMIN đăng nhập.
2. Mở chức năng Bảng tin.
3. Chọn tạo bài viết.
4. Nhập nội dung.
5. Chọn hình ảnh/video nếu có.
6. Chọn sản phẩm muốn gắn nếu cần.
7. Frontend upload media qua Media Service.
8. Frontend gửi yêu cầu tạo bài viết kèm danh sách media và product ID.
9. Backend xác thực người đăng.
10. Backend kiểm tra media, sản phẩm và quyền sở hữu.
11. Backend tạo bài viết và liên kết dữ liệu.
12. Trả kết quả tạo bài viết thành công.
13. Bài viết xuất hiện trong Feed nếu trạng thái đủ điều kiện công khai.

### 5.2. Luồng xem bảng tin

1. Guest hoặc người dùng truy cập Bảng tin.
2. Frontend yêu cầu danh sách bài viết.
3. Backend lấy bài viết công khai đủ điều kiện.
4. Backend tính toán hoặc áp dụng thứ tự Feed.
5. Backend trả dữ liệu phân trang.
6. Frontend hiển thị nội dung, media, sản phẩm và số liệu tương tác.
7. Người dùng có thể mở chi tiết bài viết hoặc sản phẩm được gắn.

### 5.3. Luồng thả cảm xúc

1. Người dùng đăng nhập.
2. Chọn biểu tượng cảm xúc.
3. Frontend gửi reaction lên Backend.
4. Backend xác minh người dùng và trạng thái bài viết.
5. Backend tạo mới, thay đổi hoặc xóa reaction theo yêu cầu.
6. Frontend cập nhật số lượng reaction và trạng thái tương tác.

### 5.4. Luồng bình luận

1. Người dùng đăng nhập.
2. Mở bài viết hợp lệ.
3. Nhập nội dung bình luận.
4. Backend xác minh quyền và trạng thái bài viết.
5. Backend lưu bình luận.
6. Frontend hiển thị bình luận mới.

### 5.5. Luồng gắn sản phẩm

1. Người đăng tìm kiếm sản phẩm.
2. Frontend hiển thị danh sách sản phẩm phù hợp.
3. Người đăng chọn sản phẩm.
4. Backend xác minh sản phẩm tồn tại và đủ điều kiện công khai.
5. Backend lưu liên kết bài viết – sản phẩm (tối đa 5 sản phẩm).
6. Frontend hiển thị thẻ sản phẩm.

---

## 6. Phạm vi triển khai đề xuất

### Giai đoạn SOCIAL-00 – Phân tích và thiết kế kỹ thuật

- Kiểm tra source code và module Media hiện có.
- Kiểm tra quyền USER/STORE/ADMIN.
- Xác định mô hình dữ liệu.
- Thiết kế API Contract.
- Thiết kế trạng thái bài viết và kiểm duyệt.
- Chốt giới hạn media và thuật toán Feed.

### Giai đoạn SOCIAL-01 – Post Core

- Tạo bài viết.
- Chỉnh sửa bài viết.
- Xóa bài viết.
- Lấy danh sách bài viết.
- Chi tiết bài viết.
- Phân trang Feed.

### Giai đoạn SOCIAL-02 – Media Integration

- Tích hợp upload ảnh/video.
- Attach/detach media.
- Hiển thị media.
- Xử lý media orphan và cleanup.

### Giai đoạn SOCIAL-03 – Reaction & Comment

- Like và biểu cảm.
- Gỡ hoặc thay đổi reaction.
- Bình luận.
- Trả lời bình luận.
- Chỉnh sửa và xóa bình luận.

### Giai đoạn SOCIAL-04 – Product Tagging

- Tìm kiếm sản phẩm để gắn.
- Gắn/gỡ sản phẩm.
- Hiển thị thẻ sản phẩm.
- Điều hướng sang trang chi tiết sản phẩm.

### Giai đoạn SOCIAL-05 – Share & Moderation

- Chia sẻ nội bộ.
- Báo cáo nội dung.
- ADMIN kiểm duyệt.
- Ghi nhận lịch sử kiểm duyệt.

### Giai đoạn SOCIAL-06 – Hoàn thiện

- Kiểm thử bảo mật.
- Kiểm thử phân quyền.
- Kiểm thử hiệu năng Feed.
- Kiểm thử media và transaction.
- Responsive UI.
- Kiểm thử tích hợp toàn bộ module.

---

## 7. Yêu cầu phi chức năng

### Bảo mật
- Xác thực JWT theo cơ chế hiện có.
- Kiểm tra ownership ở Backend.
- Chống IDOR khi truy cập bài viết, bình luận và media.
- Validate dữ liệu đầu vào.
- Kiểm tra MIME thực tế và nội dung file upload.
- Không công khai storage key hoặc thông tin nhạy cảm.

### Hiệu năng
- Feed phải phân trang.
- Tránh N+1 khi lấy tác giả, media, sản phẩm và số liệu tương tác.
- Không tải toàn bộ bình luận khi mở Feed.
- Có thể tải bình luận theo từng bài viết.
- Có thể tối ưu truy vấn Feed bằng index phù hợp sau khi xác định mô hình dữ liệu.

### Toàn vẹn dữ liệu
- Các thao tác ghi phải có transaction phù hợp.
- Reaction phải có ràng buộc chống trùng theo user và post.
- Không cho phép media được gắn vào nhiều mục tiêu trái quy tắc Media Service.
- Không để thao tác xóa nội dung làm mất dữ liệu kiểm toán cần thiết.

### Trải nghiệm người dùng
- Giao diện responsive.
- Có trạng thái loading, empty, error và success.
- Có xác nhận trước khi xóa nội dung.
- Có preview ảnh/video trước khi đăng.
- Tải thêm bài viết khi cuộn hoặc thông qua phân trang.

---

## 8. Trạng thái các quyết định nghiệp vụ (Đã chốt LOCKED)

Toàn bộ các điểm mở trước đây đã được chủ dự án phê duyệt ngày 04/12/2026:

1. **Danh tính**: Chỉ dùng `USER` (Seller dùng tài khoản `USER` của mình); `ADMIN` giữ quyền đăng bài và kiểm duyệt.
2. **Feed**: Giữ hai chế độ xem: Mới nhất (`LATEST`) và Xếp hạng tương tác (`RANKED`).
3. **Media**: Tối đa 5 file/bài (tối đa 5 ảnh và 1 video, được kết hợp); ảnh ≤ 5 MB, video ≤ 50 MB; **không giới hạn thời lượng video**.
4. **Bình luận**: Hỗ trợ nested comment tree **không giới hạn cấp độ**; xóa/ẩn bình luận cha sẽ ẩn/xóa toàn bộ chuỗi hậu duệ bên dưới.
5. **Sản phẩm**: Tối đa **5 sản phẩm/bài**.
6. **Chia sẻ**: Mỗi lần chia sẻ hợp lệ đều tăng `share_count` (kể cả cùng 1 USER nhiều lần).
7. **Kiểm duyệt**: Bài viết hiển thị ngay (Post-moderation); hỗ trợ báo cáo + ADMIN ẩn/khôi phục + audit log.
8. **Xóa bài viết**: Soft delete bài và xóa media ngay cả khi đang có báo cáo chờ xử lý; giữ dữ liệu báo cáo/audit.
9. **Thông báo**: Hoãn khỏi MVP.

---

## 9. Tiêu chí nghiệm thu nghiệp vụ

Module chỉ được xem là đạt yêu cầu khi:

- USER (bao gồm Seller) và ADMIN có thể đăng bài đúng quyền bằng tài khoản cá nhân.
- Guest xem được bài viết công khai nhưng không thể tương tác.
- Bài viết hỗ trợ văn bản, hình ảnh và video theo giới hạn đã chốt.
- Người dùng chỉ chỉnh sửa/xóa được nội dung mình sở hữu.
- Reaction hoạt động đúng, không phát sinh reaction trùng.
- Bình luận và trả lời bình luận hoạt động đúng quyền.
- Sản phẩm được gắn đúng điều kiện và điều hướng được đến trang sản phẩm.
- Feed trả dữ liệu phân trang và có thứ tự kết hợp độ mới với mức độ tương tác.
- Nội dung bị ẩn hoặc xóa không xuất hiện trong Feed công khai.
- ADMIN có thể kiểm duyệt và có lịch sử xử lý.
- Không phát hiện lỗi phân quyền, truy cập trái phép media hoặc lỗi toàn vẹn dữ liệu trong các kịch bản kiểm thử.

---

**Kết luận:** Social Feed là một module Social Commerce của SmartShop, tích hợp nội dung do người dùng tạo với hệ thống Catalog và Media hiện có. Việc triển khai phải tuân thủ Modular Monolith, Layered Architecture, JWT/RBAC, Flyway và quy trình kiểm thử hiện hành của dự án.
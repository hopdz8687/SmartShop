# SmartShop -- Kế hoạch triển khai Media Management & Review

> **Tài liệu điều phối chung** giữa Chủ dự án, ChatGPT và Google
> Antigravity Agent.\
> **Trạng thái:** Đã chốt yêu cầu nghiệp vụ và định hướng kiến trúc;
> chưa đồng nghĩa với việc đã triển khai code.\
> **Ngày cập nhật:** 01/12/2026

------------------------------------------------------------------------

## 1. Mục tiêu

Triển khai hai nhóm chức năng lớn cho SmartShop:

1.  **Media Management:** nền tảng upload, lưu trữ và quản lý ảnh/video
    dùng chung toàn hệ thống.
2.  **Review:** đánh giá sản phẩm (Product Review) và đánh giá cửa hàng
    (Store Review), có ảnh/video, bộ tiêu chí riêng và cho phép chỉnh
    sửa.

Hai nhóm chức năng cần được thiết kế để có thể tái sử dụng và mở rộng,
hạn chế triển khai upload riêng lẻ ở từng module.

## 2. Quyết định đã thống nhất

### 2.1. Media Management

  -----------------------------------------------------------------------
  Hạng mục                            Quyết định
  ----------------------------------- -----------------------------------
  Nhà cung cấp lưu trữ                Cloudflare R2

  Cách người dùng tải file            Chọn ảnh/video trực tiếp từ thiết
                                      bị; không yêu cầu nhập URL

  Luồng upload ban đầu                React gửi `multipart/form-data` đến
                                      Spring Boot; Backend xác thực và
                                      lưu lên R2

  Database                            Không lưu nội dung nhị phân của
                                      file; chỉ lưu metadata và định
                                      danh/đường dẫn lưu trữ

  Quản lý file                        Xây dựng Media module dùng chung,
                                      không tạo upload service riêng cho
                                      từng nghiệp vụ

  Định dạng media                     Hỗ trợ ảnh và video

  Xóa file                            Khi media không còn được nghiệp vụ
                                      nào tham chiếu, phải xóa file vật
                                      lý trên R2 và metadata tương ứng

  File upload dang dở                 Có cơ chế dọn file đã upload nhưng
                                      không được gắn vào nghiệp vụ sau
                                      một khoảng thời gian

  Khả năng mở rộng                    Tách abstraction `StorageProvider`
                                      để có thể thay nhà cung cấp lưu trữ
                                      mà không viết lại nghiệp vụ
  -----------------------------------------------------------------------

**Nguyên tắc xóa an toàn**

-   Không xóa file R2 nếu file vẫn còn được tham chiếu bởi nghiệp vụ
    khác.
-   Khi người dùng bỏ media khỏi một đánh giá, chỉ xóa liên kết trước;
    chỉ xóa file vật lý nếu không còn tham chiếu nào.
-   Không thực hiện xóa R2 trước rồi mới xóa dữ liệu DB theo cách có thể
    làm mất dấu file khi DB transaction thất bại.
-   Thiết kế cơ chế retry/cleanup (ví dụ transactional outbox hoặc bảng
    hàng đợi xóa media) vì DB và R2 không dùng chung transaction.
-   Kiểm tra quyền sở hữu/quyền thao tác ở Backend trước khi upload,
    gắn, thay thế hoặc xóa media.

**Chính sách truy cập Media (Đã được chủ dự án xác nhận)**

-   **Public (mặc định cho media phục vụ hiển thị công khai):** Product
    images, Store logo/cover, User avatar, Product Review media, Store
    Review media. Public media được phân phối qua custom domain/CDN.
-   **Private (cho media nhạy cảm):** Return request evidence, Chat
    attachments (nếu có yêu cầu riêng tư) và các tài liệu nhạy cảm trong
    tương lai. Private media bắt buộc kiểm tra quyền truy cập ở Backend,
    có thể dùng signed URL có thời hạn.
-   **Quyền quyết định visibility:** Backend quyết định quyền truy cập
    (`PUBLIC` / `PRIVATE`) dựa trên nghiệp vụ. Frontend không được tự
    quyết định hoặc thay đổi visibility.
-   **Cấu trúc bucket Cloudflare R2:** Chưa quyết định dùng một bucket
    hay hai bucket; `MEDIA-01` sẽ phân tích và đề xuất phương án tối ưu.

### 2.2. Product Review -- Đánh giá sản phẩm

-   Customer chỉ được đánh giá sản phẩm đã mua hợp lệ.
-   Điều kiện: OrderItem thuộc đơn hàng đã giao thành công (`DELIVERED`
    theo trạng thái nghiệp vụ hiện có).
-   Mỗi OrderItem chỉ có một Product Review.
-   Review gồm số sao từ 1--5 và nội dung nhận xét.
-   Hỗ trợ tải ảnh và video trực tiếp từ thiết bị thông qua Media
    module.
-   Customer được chỉnh sửa đánh giá đã gửi; chỉnh sửa cập nhật bản ghi
    hiện có, không tạo review mới.
-   Backend xác minh quyền sở hữu OrderItem và điều kiện giao hàng;
    không tin dữ liệu do Frontend tự gửi.

### 2.3. Store Review -- Đánh giá Shop

-   Customer chỉ được đánh giá Shop đã mua hàng hợp lệ.
-   Điều kiện: SellerOrder thuộc Shop đó đã giao thành công (`DELIVERED`
    theo trạng thái nghiệp vụ hiện có).
-   Mỗi SellerOrder chỉ có một Store Review.
-   Review gồm số sao từ 1--5 và nội dung nhận xét.
-   Hỗ trợ tải ảnh và video trực tiếp từ thiết bị thông qua Media
    module.
-   Customer được chỉnh sửa đánh giá đã gửi; chỉnh sửa cập nhật bản ghi
    hiện có, không tạo review mới.
-   Backend xác minh quyền sở hữu SellerOrder và Shop tương ứng.

### 2.4. Bộ tiêu chí đánh giá

Bộ tiêu chí Product và Store phải tách riêng. Đây là các tiêu chí khởi
đầu đã thống nhất, cần được cụ thể hóa trong thiết kế trước khi code:

**Product Review** - Chất lượng sản phẩm. - Đúng mô tả. - Đóng gói sản
phẩm. - Giá trị so với giá tiền.

**Store Review** - Tư vấn và hỗ trợ khách hàng. - Thái độ phục vụ. - Tốc
độ xử lý đơn hàng. - Đóng gói và chuẩn bị hàng.

Cần xác định rõ cách chấm điểm từng tiêu chí (ví dụ 1--5 sao cho từng
tiêu chí), tiêu chí bắt buộc/tùy chọn và cách tính điểm tổng trước khi
triển khai.

### 2.5. Bộ lọc và hiển thị Review

Giao diện danh sách đánh giá cần hỗ trợ:

-   Tất cả đánh giá.
-   Có hình ảnh.
-   Có video.
-   Có cả hình ảnh và video.
-   Lọc theo số sao 1--5.
-   Sắp xếp mới nhất.
-   Lọc đánh giá có nội dung nhận xét.

Các bộ lọc phải dựa trên dữ liệu thực tế từ Backend, có phân trang;
không tải toàn bộ review về Frontend rồi lọc cục bộ khi dữ liệu lớn.

------------------------------------------------------------------------

## 3. Kiến trúc định hướng

### 3.1. Luồng upload ban đầu

1.  Người dùng chọn file trên React.
2.  Frontend gửi file bằng `multipart/form-data` đến Media API của
    Spring Boot.
3.  Backend xác thực người dùng, kiểm tra quyền, MIME type/chữ ký file,
    dung lượng, số lượng và quy tắc media.
4.  Backend tạo storage key ngẫu nhiên và lưu file lên Cloudflare R2.
5.  Backend lưu metadata vào database.
6.  Backend trả về media ID và thông tin cần thiết để Frontend hiển
    thị/xem trước.
7.  Khi gửi hoặc cập nhật Review, Backend xác minh media thuộc người
    dùng hiện tại và được phép gắn vào nghiệp vụ đó.

**Lưu ý (Đã xác nhận):** Backend quyết định visibility (`PUBLIC` cho
hiển thị công khai phân phối qua custom domain/CDN; `PRIVATE` cho media
nhạy cảm kiểm tra quyền và dùng signed URL có thời hạn). Frontend không
được tự quyết định hoặc thay đổi visibility. Không đưa R2 secret/access
key ra Frontend hoặc repository.

### 3.2. Abstraction lưu trữ

Thiết kế một abstraction tương tự `StorageProvider` để Media module
không phụ thuộc trực tiếp vào SDK/chi tiết Cloudflare R2. Cần cân nhắc
các thao tác tối thiểu: upload, delete, lấy object key và tạo URL truy
cập phân biệt theo visibility (`PUBLIC` qua custom domain/CDN vs
`PRIVATE` qua signed URL có thời hạn). Việc dùng 1 bucket hay 2 bucket sẽ
do `MEDIA-01` phân tích và đề xuất.

### 3.3. Quản lý quan hệ media

-   Database lưu metadata và storage key; URL có thể lưu hoặc tạo theo
    cấu hình truy cập, cần thống nhất trong thiết kế.
-   Liên kết media với nghiệp vụ qua bảng quan hệ phù hợp, ví dụ
    `review_media`; không nhét danh sách URL vào một cột chuỗi.
-   Phải có cơ chế xác định file còn được tham chiếu hay không trước khi
    xóa vật lý.
-   Xử lý file mồ côi và retry khi thao tác R2 thất bại.

------------------------------------------------------------------------

## 4. Kế hoạch triển khai đề xuất

Thứ tự dưới đây là kế hoạch, chưa phải xác nhận rằng các task đã hoàn
thành.

  -------------------------------------------------------------------------------
  Task                    Phạm vi                       Kết quả mong đợi
  ----------------------- ----------------------------- -------------------------
  MEDIA-00                Audit hiện trạng upload, cấu  Báo cáo hiện trạng; không
                          hình, database và hạ tầng     sửa code

  MEDIA-01                Chốt thiết kế Media, R2       Thiết kế được chủ dự án
                          access, public/private URL,   duyệt
                          giới hạn file và schema       

  MEDIA-02                Backend Media module và       API
                          StorageProvider cho R2        upload/delete/metadata,
                                                        kiểm tra bảo mật

  MEDIA-03                Cơ chế liên kết media, xóa an Không xóa nhầm; có thể
                          toàn, retry và dọn file mồ    phục hồi thao tác lỗi
                          côi                           

  MEDIA-04                Frontend upload component     Chọn file, xem trước,
                          dùng chung                    tiến trình upload, lỗi và
                                                        xóa

  RV-00                   Audit hiện trạng Review và    Báo cáo hiện trạng; không
                          các quan hệ                   sửa code
                          Order/OrderItem/SellerOrder   

  RV-01                   Thiết kế schema, API và quy   Thiết kế được duyệt trước
                          tắc Product/Store Review      khi code

  RV-02                   Backend Product Review        Tạo, xem, sửa, xác thực
                                                        quyền và media

  RV-03                   Frontend Product Review       Form và danh sách đánh
                                                        giá sản phẩm

  RV-04                   Backend Store Review          Tạo, xem, sửa, xác thực
                                                        quyền và media

  RV-05                   Frontend Store Review         Form và danh sách đánh
                                                        giá Shop

  RV-06                   Bộ lọc, thống kê và hoàn      Bộ lọc ảnh/video/sao,
                          thiện trải nghiệm             phân trang, điểm trung
                                                        bình

  RV-07                   Kiểm thử tích hợp và bảo mật  Unit/integration/API test
                                                        và checklist UI thủ công
  -------------------------------------------------------------------------------

Có thể điều chỉnh thứ tự sau MEDIA-00 và RV-00 nếu audit phát hiện hệ
thống đã có thành phần tái sử dụng được.

------------------------------------------------------------------------

## 5. Tiêu chí nghiệm thu tổng quát

### Media

-   Người dùng chọn ảnh/video trực tiếp từ thiết bị; không phải nhập
    URL.
-   Backend từ chối file sai định dạng, giả MIME, vượt dung lượng/số
    lượng hoặc không có quyền.
-   File thực tế được lưu trên Cloudflare R2; database chỉ lưu
    metadata/storage key và thông tin liên kết.
-   Không lộ secret R2 ở Frontend, log hoặc Git.
-   Media có thể được tái sử dụng bởi nhiều module theo chính sách được
    thiết kế.
-   Xóa liên kết không làm mất file đang được tham chiếu ở nơi khác.
-   File không còn tham chiếu được xóa khỏi R2; lỗi xóa có retry.
-   File upload dang dở được dọn theo chính sách hết hạn.

### Review

-   Chỉ khách hàng đủ điều kiện mới tạo được đánh giá.
-   Không thể đánh giá OrderItem/SellerOrder của người khác.
-   Không thể tạo review trùng cho cùng OrderItem hoặc SellerOrder.
-   Customer sửa được review của chính mình; không tạo review mới.
-   Review hỗ trợ sao, nhận xét, ảnh và video.
-   Product và Store sử dụng bộ tiêu chí riêng.
-   Danh sách hỗ trợ lọc và phân trang đúng từ Backend.
-   Điểm trung bình và số lượt đánh giá chính xác sau tạo/sửa/xóa (nếu
    có chức năng xóa).
-   Không thể gắn media của người khác hoặc media chưa được cấp quyền
    vào review.

------------------------------------------------------------------------

## 6. Quy tắc phối hợp giữa Chủ dự án, ChatGPT và Antigravity Agent

1.  Tài liệu này là nguồn yêu cầu nghiệp vụ chung. Khi có quyết định
    mới, cập nhật tài liệu trước hoặc ngay sau khi chủ dự án xác nhận.
2.  Antigravity Agent phải đọc tài liệu này trước mỗi task liên quan.
3.  Mỗi task chỉ triển khai đúng phạm vi được giao; không tự mở rộng
    scope.
4.  Task audit là READ ONLY: không sửa, tạo hoặc xóa file.
5.  Trước khi thay đổi database, phải mô tả migration và được duyệt;
    không sửa các Flyway migration đã áp dụng.
6.  Không tự ý thêm dependency, đổi kiến trúc hoặc thay đổi module không
    liên quan.
7.  Sau mỗi task, Agent báo cáo file thay đổi, API/schema thay đổi, test
    đã chạy và kết quả thực tế.
8.  Không tuyên bố test thành công nếu chưa chạy; phân biệt rõ test tự
    động, kiểm thử thủ công và phần chưa kiểm thử.
9.  Không tự commit/push nếu chưa được chủ dự án yêu cầu.
10. Chủ dự án tự kiểm tra giao diện trên trình duyệt và cung cấp
    ảnh/chẩn đoán khi cần; Agent không tự nhận đã xác minh UI runtime
    nếu chưa thực hiện được.
11. Khi phát hiện mâu thuẫn giữa source code và tài liệu, Agent phải báo
    cáo, không tự suy diễn hoặc tự đổi quy tắc nghiệp vụ.

------------------------------------------------------------------------

## 7. Nhật ký quyết định và tiến độ

  -----------------------------------------------------------------------
  Ngày                    Quyết định / cập nhật   Trạng thái
  ----------------------- ----------------------- -----------------------
  01/12/2026              Chốt Product Review và  Đã chốt
                          Store Review; cho phép  
                          chỉnh sửa; hỗ trợ ảnh   
                          và video                

  01/12/2026              Chốt bộ tiêu chí đánh   Đã chốt
                          giá riêng cho Product   
                          và Store                

  01/12/2026              Chốt Cloudflare R2 làm  Đã chốt
                          định hướng lưu trữ      
                          media                   

  01/12/2026              Chốt upload file trực   Đã chốt
                          tiếp từ thiết bị qua    
                          giao diện; không yêu    
                          cầu nhập URL            

  01/12/2026              Chốt database không lưu Đã chốt
                          nội dung file; lưu      
                          metadata và storage     
                          key/đường dẫn           

  01/12/2026              Chốt xóa file trên R2   Đã chốt
                          khi không còn được      
                          nghiệp vụ nào tham      
                          chiếu; có retry/cleanup 

  01/12/2026              Chốt chính sách truy    Đã chốt (Chủ dự án xác nhận)
                          cập Media: Public (qua  
                          custom domain/CDN) cho  
                          Product/Store/Avatar/   
                          Review; Private (kiểm   
                          tra quyền/signed URL)   
                          cho Return evidence/    
                          Chat nhạy cảm; Backend  
                          quyết định visibility;  
                          1 hay 2 bucket để       
                          MEDIA-01 đề xuất        

  01/12/2026              MEDIA-00 và RV-00       MEDIA-00 đã audit; RV-00 chưa thực hiện

  01/12/2026              MEDIA-01                Đã chốt thiết kế Media/R2 (2 bucket
                                                  Public/Private, StorageProvider, lease/fencing,
                                                  RETAINED snapshot, SQL V6)

  01/12/2026              MEDIA-02 (DB Migration  Hoàn thành `V6__add_media_management.sql`
                          V6)                     (`media_files`, `media_links`,
                                                  `media_delete_outbox`), migrate và kiểm tra
                                                  thành công trên `smartshop_test`

  02/12/2026              RV-00 & RV-01 (Design)  Đã audit RV-00; đã cập nhật `docs/13-Review-Design.md`
                                                  theo quyết định chốt của Project Owner (Hard Delete
                                                  cả `HIDDEN` + tạo lại Review + giữ moderation logs;
                                                  `REFUNDED` khóa tạo/sửa nhưng cho xóa; Seller Reply
                                                  tạo/sửa không giới hạn khi `VISIBLE` và được xóa
                                                  kể cả khi `HIDDEN`); **RV-01 – DESIGN UPDATED,
                                                  READY FOR FINAL OWNER REVIEW**
  -----------------------------------------------------------------------

### Cập nhật tiến độ

-   [x] MEDIA-00 -- Audit hiện trạng.
-   [x] MEDIA-01 -- Chốt thiết kế Media/R2.
-   [ ] MEDIA-02 -- Backend Media. *(Đã hoàn thành DB Migration V6 ngày 01/12/2026: `backend/src/main/resources/db/migration/V6__add_media_management.sql` — 3 bảng `media_files`, `media_links`, `media_delete_outbox`; `BackendApplicationTests` & Flyway v6 PASS trên `smartshop_test`; chưa đụng `smartshop_dev`. Còn lại: Java entities/repositories/services/controllers & R2 StorageProvider).*
-   [ ] MEDIA-03 -- Xóa an toàn và cleanup.
-   [ ] MEDIA-04 -- Frontend upload dùng chung.
-   [x] RV-00 -- Audit Review.
-   [x] RV-01 -- Lập thiết kế Review (`docs/13-Review-Design.md` – chờ duyệt trước khi code RV-02).
-   [ ] RV-02 -- Backend Product Review.
-   [ ] RV-03 -- Frontend Product Review.
-   [ ] RV-04 -- Backend Store Review.
-   [ ] RV-05 -- Frontend Store Review.
-   [ ] RV-06 -- Bộ lọc và thống kê.
-   [ ] RV-07 -- Kiểm thử tổng thể.

------------------------------------------------------------------------

## 8. Những điểm cần chốt chi tiết sau audit

Các điểm sau chưa được quyết định đầy đủ, không được Agent tự giả định:

-   Số lượng R2 bucket (1 bucket tách prefix hay 2 bucket tách Public /
    Private) — giao `MEDIA-01` phân tích và đề xuất (chính sách Public qua
    custom domain/CDN và Private qua kiểm tra quyền/signed URL đã được chủ
    dự án xác nhận).
-   Giới hạn số ảnh, số video, dung lượng từng file và thời lượng video.
-   Định dạng ảnh/video được chấp nhận.
-   Video có cần tạo thumbnail/transcoding hay không.
-   Thời hạn dọn file upload chưa gắn vào nghiệp vụ.
-   Cách xử lý xóa review và chính sách lưu lịch sử.
-   Tiêu chí đánh giá là bắt buộc hay tùy chọn; cách tính điểm tổng.
-   Có cho phép Seller phản hồi review trong giai đoạn này hay để task
    sau.
-   Chính sách kiểm duyệt, báo cáo và ẩn đánh giá không phù hợp.

**Nguyên tắc cuối cùng:** Ưu tiên an toàn dữ liệu, xác thực quyền ở
Backend, tái sử dụng Media module và triển khai từng task nhỏ có kiểm
chứng.

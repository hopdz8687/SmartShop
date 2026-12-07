Hãy refactor lại giao diện (UI/UX) trang **Đơn mua của tôi (`/orders`)** bám sát bố cục, spacing, phân cấp chữ và responsive trong file mẫu `@docs/maugiaodien/SmartShopOrdersSample1.jsx` (Mẫu 1: Shopee-Style Tối Giản theo tông xanh dương – trắng của SmartShop).

### 1. Khảo sát & Ràng buộc bắt buộc (Giữ nguyên 100% logic thật)
- Đọc kỹ file trang `/orders`, các component con liên quan (thẻ đơn, tab trạng thái, modal hủy đơn, skeleton tải trang) và `AppShell.jsx` để lấy đúng chiều cao Navbar thực tế (dùng cho `sticky top-...`) và cách bật chế độ tràn viền Mobile (`bleedMobile`).
- **Chỉ lấy UI/UX từ file mẫu, giữ nguyên 100% logic thật của dự án:**
  - Giữ toàn bộ API call, state, phân trang / tải thêm (nếu có), đồng bộ URL `?statusGroup=...`, đúng 7 tab trạng thái hiện tại (`Tất cả`, `Chờ xác nhận`, `Chờ lấy hàng`, `Đang giao`, `Đã giao`, `Đã hủy`, `Trả hàng/Hoàn tiền`) kèm số đếm từng tab.
  - Giữ nguyên luồng sao chép mã vận đơn (`GHN...`), mở rộng/thu gọn `Xem thêm N sản phẩm`, modal/luồng `Hủy đơn` và điều hướng sang trang `Xem chi tiết` đơn hàng.
- **Tuyệt đối không dùng dữ liệu mock, không tạo API giả và không thêm nút ảo:**
  - Với các nút hành động theo ngữ cảnh Shopee (`Mua lại`, `Đánh giá`, `Liên hệ Shop`, `Thanh toán ngay`), **chỉ hiển thị những nút đã có API / handler / route thật trong dự án** (ví dụ: chỉ hiện `Thanh toán ngay` nếu đã có luồng thanh toán lại VNPay, chỉ hiện `Liên hệ Shop` nếu có hàm mở chat shop, chỉ hiện `Mua lại` / `Đánh giá` nếu đã có luồng thật). Nếu chưa có thì giữ đúng các nút thật đang chạy (`Hủy đơn`, `Xem chi tiết`, `Xem chi tiết đơn hủy`).
- Ưu tiên dùng lại component `shadcn/ui` sẵn có (`Button`, `Input`, `Dialog`...) nếu phù hợp nhưng vẫn giữ đúng hình thức hiển thị gọn nhẹ như file mẫu. Không import trực tiếp `SmartShopOrdersSample1.jsx` vào mã nguồn chạy thật.

### 2. Chi tiết nâng cấp cần bám sát từng phần

#### A. Đầu trang 1 dòng, Thanh 7 Tab ghim cố định & Ô Tìm kiếm
- **Thu gọn đầu trang:** Xóa 2 dòng mô tả phụ và xóa viên thuốc thừa `Tổng cộng X đơn shop` (vì tab `Tất cả` đã hiển thị tổng số đơn). Chỉ giữ 1 dòng tiêu đề gọn `Đơn mua của tôi` cùng icon nhỏ.
- **Thanh 7 tab trạng thái (`sticky top-14 z-20`, khớp chiều cao Navbar thực tế):**
  - Nền trắng sạch, đường gạch chân xanh dương (`h-0.5 bg-blue-600`) dưới tab đang chọn, số đếm dạng pill mảnh.
  - Trên Mobile (`< md`): cuộn ngang mượt 1 dòng (`overflow-x-auto flex-nowrap`, ẩn scrollbar), tràn sát hai mép màn hình.
- **Ô tìm kiếm đơn hàng ngay dưới thanh tab:**
  - 1 dòng gọn (`h-10 rounded-xl`), icon kính lúp bên trái, nút `X` xóa nhanh bên phải, placeholder `"Tìm theo tên shop, mã đơn hoặc tên sản phẩm..."`.
  - Nếu backend đã hỗ trợ query tìm kiếm thì nối vào API; nếu chưa thì lọc trực tiếp trên danh sách đơn đang tải theo tên shop, mã đơn shop (`SO-...`), mã đơn tổng (`ORD-...`), mã vận đơn và tên sản phẩm.

#### B. Bố cục Responsive (Desktop căn giữa / Mobile Full-Bleed tràn viền)
- **Desktop (`md:` trở lên):** Căn giữa gọn `max-w-[880px] mx-auto px-4 pt-4`, mỗi đơn là một card `rounded-2xl border border-slate-200 bg-white shadow-xs`, khoảng cách giữa các đơn `space-y-3.5`.
- **Mobile (`< md`):** Dùng chế độ tràn viền 100% (`bleedMobile` trong `AppShell`, thẻ đơn `rounded-none border-x-0 border-y border-slate-200/80 bg-white`), phân tách giữa các thẻ đơn bằng nền `bg-slate-100 space-y-2` đồng bộ với trang `/feed` và app Shopee.

#### C. Thẻ đơn hàng 3 tầng sạch sẽ (Xóa hết khung lồng & thông tin bị lặp)
- **Tầng 1 — Đầu thẻ đúng 1 dòng duy nhất (`border-b border-slate-100`):**
  - **Trái:** Icon `Store` + Tên shop in đậm (`text-sm font-semibold text-slate-900 truncate`) + pill nhỏ gọn `Cùng đơn N shop` (chỉ hiện khi đơn thuộc nhóm nhiều shop).
  - **Phải:** Trạng thái hiển thị bằng **chữ màu sắc nét, không đóng khung badge cồng kềnh**:
    - `Chờ xác nhận`: `text-amber-600`
    - `Đang xử lý` / `Chờ lấy hàng` / `Đang giao hàng`: `text-blue-600`
    - `Đã giao` / `Hoàn thành`: `text-emerald-600`
    - `Đã hủy` / `Đã hoàn tiền`: `text-rose-600`
  - **Bỏ hoàn toàn dòng thứ 2 ở đầu thẻ:** Gỡ mã `SO-...`, `ORD-...` và dòng `Ngày đặt:` khỏi đầu thẻ (các mã chi tiết vẫn giữ đầy đủ trong trang Chi tiết đơn hàng).

- **Tầng 2 — Danh sách sản phẩm chuẩn Shopee (Sửa lỗi lặp giá tiền):**
  - Cả vùng sản phẩm bấm vào đi thẳng tới trang Chi tiết đơn hàng (`cursor-pointer`).
  - Mỗi sản phẩm gồm ảnh vuông `h-16 w-16 sm:h-[72px] sm:w-[72px] rounded-lg border border-slate-100 bg-slate-50 object-cover shrink-0` bên trái; cột phải (`flex-1 min-w-0`) chia 3 dòng rõ ràng:
    1. Tên sản phẩm (`text-sm font-medium text-slate-900 line-clamp-1`).
    2. `Phân loại: {variant}` (`text-xs text-slate-500 truncate`) nằm bên trái và số lượng `x{quantity}` (`text-xs font-medium text-slate-600 shrink-0`) nằm sát mép phải.
    3. Giá tiền căn sát mép phải (`text-sm font-semibold text-slate-900 tabular-nums`) — **xóa phần lặp giá bên dưới dòng phân loại** (chỉ hiện thêm đơn giá nhỏ `{unitPrice} / sp` nếu `quantity > 1`).
  - Nút `Xem thêm N sản phẩm` / `Thu gọn` căn giữa mỏng nhẹ với đường kẻ mảnh phía trên.

- **Xóa hộp viền phụ lồng bên trong thẻ:**
  - **Xóa bỏ hoàn toàn khung bo viền lồng ở giữa thẻ** đang hiển thị `COD • Đã hủy`, `Chưa bàn giao ĐVVC`, `Đã hủy trước khi bàn giao ĐVVC` (không để chữ "Đã hủy" lặp 3 lần trong 1 thẻ).
  - Chỉ hiển thị **1 dải mảnh không viền lồng (`bg-slate-50/80 border-t border-slate-100 px-3.5 md:px-5 py-2 text-xs`)** khi có thông tin vận hành thực sự cần xem ngay:
    - Khi đơn đang giao và có mã vận đơn: icon xe tải + tên ĐVVC (`Giao Hàng Nhanh`) + mã vận đơn font mono + nút sao chép gọn (có trạng thái `Đã chép`).
    - Khi đơn `VNPAY` chưa thanh toán (và chưa hủy): nhắc gọn trạng thái chờ hoàn tất thanh toán VNPay.
  - Ẩn hẳn dải này trên các đơn `Đã hủy`, `Chờ xác nhận` (COD), `Chờ lấy hàng` (COD) khi chưa có mã vận đơn.

- **Tầng 3 — Chân thẻ 2 dòng căn phải chuẩn Shopee:**
  - **Dòng 1:** Bên trái ghi gọn phương thức thanh toán + ngày đặt ngắn (`text-xs text-slate-400`, vd: `COD · 7/12/26`). Bên phải căn thẳng cột giá sản phẩm: `Tổng số tiền ({totalQuantity} sản phẩm):` (hoặc `Số tiền hoàn:` cho đơn hoàn tiền) + số tiền in đậm màu xanh SmartShop (`text-base font-bold text-blue-600 tabular-nums`).
  - **Dòng 2:** Hàng nút bấm căn sát phải (`mt-3 flex flex-wrap items-center justify-end gap-2`), chiều cao đồng nhất `h-9 rounded-lg px-3.5 text-xs sm:text-sm font-medium`:
    - Nút phụ (`Xem chi tiết` / `Xem chi tiết đơn hủy` / `Liên hệ Shop`): nền trắng viền `border-slate-300 text-slate-700 hover:bg-slate-50`.
    - Nút `Hủy đơn`: viền đỏ nhạt `border-rose-200 text-rose-600 hover:bg-rose-50`.
    - Nút hành động chính (nếu có luồng thật như `Thanh toán ngay`, `Mua lại`): `bg-blue-600 text-white hover:bg-blue-700`.

- **Đồng bộ Skeleton & Empty State:**
  - Nếu trang có skeleton loading, chỉnh nhẹ cho khớp cấu trúc 3 tầng và độ rộng `max-w-[880px]` để chuyển trạng thái tải không bị giật khung.
  - Empty state sạch sẽ khi tab trống hoặc tìm không ra kết quả, kèm nút bấm nhanh `Xem tất cả đơn hàng`.

### 3. Checklist kiểm tra trước khi hoàn thành
1. **Desktop:** Đầu trang 1 dòng gọn, 7 tab ghim sát Navbar, ô tìm kiếm 1 dòng; đầu thẻ đơn đúng 1 dòng không dính mã `SO-`/`ORD-`; không lặp giá sản phẩm; không còn hộp viền lồng lặp chữ "Đã hủy"; tổng tiền và nút bấm căn phải thẳng trục.
2. **Mobile (`375px–390px`):** Thanh 7 tab vuốt ngang mượt không vỡ chữ; thẻ đơn tràn viền Full-Bleed ngăn cách bằng nền xám `space-y-2`; các nút ở chân thẻ tự xuống hàng gọn gàng nếu màn quá hẹp.
3. Chạy `lint` và `build` đảm bảo **0 lỗi**, không để lại import thừa và không import file `SmartShopOrdersSample1.jsx`.
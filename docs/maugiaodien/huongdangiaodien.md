Hãy refactor lại giao diện (UI/UX) trang **Quản lý đơn hàng cửa hàng (`/seller/orders`)** bám sát bố cục, spacing, phân cấp chữ và responsive trong file mẫu `@docs/maugiaodien/SmartShopSellerOrdersSample1.jsx` (Mẫu 1: Shopee Seller Tối Giản), đồng bộ 100% phong cách với trang `/orders` của dự án SmartShop.

### 1. Khảo sát & Ràng buộc phạm vi (BẮT BUỘC TUÂN THỦ)
- **KHÔNG chỉnh sửa** bất kỳ file nào của trang người mua (`/orders`, `/returns`). Chỉ đọc trang `/orders` và `AppShell.jsx` để đồng bộ chiều cao Navbar (`sticky top-...`), độ rộng `max-w-[880px]` và chế độ tràn viền Mobile (`bleedMobile`).
- **Kiểm tra dữ liệu thật của API `/seller/orders` trước khi sửa:**
  - Đọc file API frontend và DTO backend tương ứng của `/seller/orders` để xác định rõ:
    1. API có hỗ trợ lọc theo nhóm trạng thái (`statusGroup`) hay trả toàn bộ danh sách để lọc client-side?
    2. API đã trả về mảng sản phẩm (`items`: ảnh, tên, phân loại, số lượng, giá) hay mới chỉ trả về tổng số lượng sản phẩm (`itemCount` / `totalQuantity`)?
    3. Dự án đã có sẵn trang xử lý trả hàng phía Seller (ví dụ `/seller/returns`) và các API thao tác nhanh (`Xác nhận đơn`, `Bàn giao ĐVVC`, `Hủy / Từ chối đơn`) hay chưa?
- **Giữ nguyên 100% logic thật, không bịa dữ liệu mock hay nút ảo:**
  - Chỉ hiển thị các nút thao tác (`Xác nhận đơn`, `Bàn giao ĐVVC`, `Từ chối đơn`) khi dự án đã có API / handler / modal thật cho thao tác đó; nếu các thao tác này đang nằm trong trang chi tiết `/seller/orders/:id` thì giữ nút `Xem chi tiết` gọn sạch và báo rõ trong phần tổng kết.
  - Nếu API danh sách `/seller/orders` chưa trả về mảng `items`, dùng đúng giao diện fallback sạch sẽ trong file mẫu (`{totalQuantity} sản phẩm trong đơn` + `Xem danh sách SP`) và ghi chú rõ trong báo cáo hoàn thành để quyết định có mở thêm `items` ở Backend hay không.
- Không import trực tiếp `SmartShopSellerOrdersSample1.jsx` vào mã nguồn chạy thật.

### 2. Yêu cầu thiết kế & nâng cấp chi tiết

#### A. Đầu trang 1 dòng, Thanh Tab trạng thái dính (`sticky`) & Ô Tìm kiếm
- **Thu gọn đầu trang:** Xóa dòng mô tả 2 dòng và xóa viên thuốc thừa `Tổng cộng X đơn hàng` (vì tab `Tất cả` đã hiển thị số đếm). Chỉ giữ 1 dòng tiêu đề gọn `Quản lý đơn hàng cửa hàng` cùng icon nhỏ trong nền `bg-blue-50 text-blue-600`.
- **Thanh Tab trạng thái (`sticky top-14 z-20 border-b border-slate-200 bg-white`):**
  - Đồng bộ bộ tab trạng thái với `/orders`: `Tất cả`, `Chờ xác nhận`, `Chờ lấy hàng`, `Đang giao`, `Đã giao`, `Đã hủy` — kèm tab `Trả hàng/Hoàn tiền` (nếu dự án đã có route `/seller/returns` thì điều hướng sang đúng route đó, nếu chưa thì lọc theo trạng thái trả hàng hoặc ẩn tab trống tùy dữ liệu thật).
  - Đồng bộ URL query `?statusGroup=...` (nếu phù hợp với router hiện tại), hiển thị pill số đếm trên từng tab và đường gạch chân xanh dương `h-0.5 bg-blue-600` dưới tab đang chọn.
  - Trên Mobile (`< md`): cuộn ngang mượt 1 hàng (`overflow-x-auto flex-nowrap`, ẩn scrollbar).
- **Ô tìm kiếm 1 dòng ngay dưới thanh tab:**
  - Style giống hệt `/orders` (`h-10 rounded-xl`), icon kính lúp bên trái, nút `X` xóa nhanh bên phải.
  - Placeholder: `"Tìm theo tên khách, SĐT, mã đơn SO-/ORD- hoặc tên sản phẩm..."`.
  - Lọc theo tên khách hàng, số điện thoại, mã đơn cửa hàng `SO-...`, mã đơn tổng `ORD-...`, mã vận đơn, địa chỉ và tên sản phẩm (nếu có `items`).

#### B. Bố cục Responsive (Desktop căn giữa / Mobile Full-Bleed tràn viền)
- **Desktop (`md:` trở lên):** Khung căn giữa `mx-auto max-w-[880px] px-4 pt-4`, mỗi đơn là 1 card `rounded-2xl border border-slate-200 bg-white shadow-xs`, khoảng cách `space-y-3.5`.
- **Mobile (`< md`):** Bật `bleedMobile` trên `<AppShell>`, thẻ đơn tràn viền 100% (`rounded-none border-x-0 border-y border-slate-200/80 bg-white`), phân tách giữa các đơn bằng nền `bg-slate-100 space-y-2`.

#### C. Thẻ đơn hàng Người bán 3 tầng sạch sẽ (Bỏ khung lồng & thông tin rối)
- **Tầng 1 — Đầu thẻ đúng 1 dòng (`border-b border-slate-100 px-3.5 py-3 md:px-5`):**
  - **Trái:** Mã đơn cửa hàng `SO-...` (font mono xanh dương `text-blue-600 font-semibold`) kèm nút `Copy` nhỏ gọn (hiện tick xanh khi đã chép) + dấu chấm ngăn + icon `User` + Tên khách hàng & SĐT (`tabular-nums`).
  - **Phải:** Trạng thái đơn hàng hiển thị bằng **chữ màu sắc nét, bỏ badge đóng khung nặng**:
    - `Chờ xác nhận`: `text-amber-600`
    - `Chờ lấy hàng` / `Đang xử lý` / `Đang giao hàng`: `text-blue-600`
    - `Đã giao hàng` / `Hoàn thành`: `text-emerald-600`
    - `Đã hủy`: `text-rose-600`
    - `Trả hàng/Hoàn tiền`: `text-orange-600`

- **Tầng 2 — Thân thẻ (Bấm vào đi thẳng tới `/seller/orders/:id`):**
  - **Nếu API đã có danh sách sản phẩm (`items`):** Hiển thị giống hệt tầng sản phẩm bên `/orders`: ảnh vuông `h-16 w-16 sm:h-[72px] sm:w-[72px] rounded-lg border bg-slate-50 object-cover`, tên sản phẩm `line-clamp-1`, dòng phụ `Phân loại: ...` (trái) & `x{qty}` (phải), giá tiền căn sát mép phải (không lặp giá). Hỗ trợ nút `Xem thêm N sản phẩm` / `Thu gọn` khi có hơn 2 món.
  - **Nếu API chưa có `items`:** Hiển thị 1 dòng tóm tắt sạch sẽ gồm icon `Package` + `{totalQuantity} sản phẩm trong đơn` + mã đơn tổng `ORD-...` mờ gọn.
  - **Dòng địa chỉ giao hàng:** Đặt 1 dòng mảnh gọn ngay phía dưới (`border-t border-slate-100 py-2 text-xs text-slate-500 flex items-center gap-1.5`) với icon `MapPin` và địa chỉ `truncate`.
  - **Dải vận đơn mỏng (không khung viền lồng):** Chỉ hiển thị khi đơn đang giao (`SHIPPED`) và có mã vận đơn (`bg-slate-50/80 border-t border-slate-100 px-3.5 md:px-5 py-2 text-xs`), gồm icon `Truck`, tên ĐVVC, mã vận đơn font mono và nút `Copy`.

- **Tầng 3 — Chân thẻ 2 dòng (`border-t border-slate-100 px-3.5 py-3 md:px-5`):**
  - **Dòng 1:**
    - **Trái (`text-xs`):** Đối soát thanh toán rõ ràng gồm phương thức (`COD` / `VNPAY`) + trạng thái thanh toán tô màu nhẹ (`Đã thanh toán` xanh lá, `Chưa thanh toán` / `Chờ thanh toán` cam, `Đã hủy` xám nhạt) + thời gian đặt ngắn gọn (vd `17:10 7/12/26`).
    - **Phải (căn thẳng trục giá):** `Tổng thu ({totalQuantity} sản phẩm):` + số tiền in đậm màu xanh SmartShop (`text-base font-bold text-blue-600 tabular-nums`).
  - **Dòng 2 (Hàng nút căn phải `mt-3 flex flex-wrap items-center justify-end gap-2`):**
    - Chiều cao đồng nhất `h-9 rounded-lg px-3.5 text-xs sm:text-sm font-medium`:
      - Nút thao tác chính (chỉ render nếu có API/luồng thật): `Xác nhận đơn`, `Bàn giao ĐVVC` (`bg-blue-600 text-white hover:bg-blue-700`).
      - Nút từ chối/hủy (chỉ render nếu có API/luồng thật): `border-rose-200 text-rose-600 hover:bg-rose-50`.
      - Nút `Xem chi tiết` (bỏ mũi tên `->` thừa): `border-slate-300 bg-white text-slate-700 hover:bg-slate-50`.

- **Đồng bộ Skeleton & Empty State:**
  - Cập nhật Skeleton loading khớp độ rộng `max-w-[880px]` và cấu trúc 3 tầng.
  - Empty state sạch gọn với icon `PackageOpen` và nút `Xem tất cả đơn hàng` khi lọc hoặc tìm kiếm không có kết quả.

### 3. Checklist kiểm tra trước khi hoàn thành
1. Xác nhận `git diff` **không chỉnh sửa** các file của `/orders` hay `/returns` phía người mua.
2. **Desktop:** Khớp 100% độ rộng và cảm giác thị giác với `/orders`; đầu trang 1 dòng, thanh tab ghim sát Navbar có số đếm, ô tìm kiếm 1 dòng, thẻ 3 tầng gọn sạch.
3. **Mobile (`375px–390px`):** Thanh tab cuộn ngang mượt; thẻ đơn tràn viền Full-Bleed ngăn cách bằng `bg-slate-100 space-y-2`; đầu thẻ không vỡ chữ khi tên khách + SĐT dài.
4. Chạy `lint` và `build` đảm bảo **0 lỗi**, không để import thừa và không import `SmartShopSellerOrdersSample1.jsx`.
5. Ghi chú rõ trong báo cáo: API `/seller/orders` hiện tại đã có mảng `items` và các API thao tác nhanh tại danh sách hay chưa.
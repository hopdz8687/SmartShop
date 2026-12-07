Hãy refactor lại giao diện (UI/UX) cho **Bảng tin SmartShop** (gồm cả trang danh sách bài viết và trang chi tiết bài viết / bình luận) bám sát bố cục, spacing và responsive trong file mẫu `@docs/maugiaodien/SmartShopFeedSample3.jsx` (Mẫu 3: Mobile-First Full-Bleed + Clean Desktop).

### 1. Nguyên tắc bắt buộc (Không phá vỡ logic cũ)
- **Chỉ lấy UI/UX từ file mẫu, giữ nguyên 100% logic thật của dự án:**
  - Giữ toàn bộ API call, state, phân trang/tải thêm, điều hướng, auth, modal đăng/sửa/xóa bài viết, gắn thẻ sản phẩm, thả đa cảm xúc cho bài viết & bình luận, bình luận lồng nhau, upload ảnh/video trong bình luận, chia sẻ và chuyển tới trang chi tiết sản phẩm hiện có.
  - Không dùng dữ liệu mock hay tạo API giả; không import trực tiếp file mẫu vào mã nguồn chạy thật.
- Ưu tiên dùng lại component `shadcn/ui` có sẵn trong dự án (`DropdownMenu`, `Popover`, `Dialog`, `Button`, `Avatar`...) thay cho markup thô nhưng vẫn giữ đúng hình thức hiển thị và khoảng cách của file mẫu.

### 2. Chi tiết nâng cấp cần bám sát

#### A. Bố cục tổng thể (Desktop 2 cột gọn & Mobile Full-Bleed tràn viền)
- **Desktop (`md:` / `lg:` trở lên):** Căn giữa gọn `max-w-[980px] mx-auto px-4 py-5` với 2 cột `lg:grid-cols-[minmax(0,1fr)_280px] gap-5 items-start`:
  - Cột trái (chính): Quick Composer → Thanh tab lọc pill (`Nổi bật`, `Mới nhất`, `Bài viết của tôi`) → Danh sách thẻ bài viết (`rounded-2xl border bg-white`).
  - Cột phải (`sticky top-20`): Hộp `Cộng đồng SmartShop` cố định khi cuộn để không bị khoảng trống dài bên phải.
- **Mobile (`< md`):** Chuyển sang chế độ **Full-Bleed tràn viền 100%** — bỏ padding ngang và bo góc card bao quanh từng bài viết (`rounded-none border-x-0 md:rounded-2xl md:border`), phân tách giữa Quick Composer, thanh tab và các bài viết bằng nền ngăn cách `bg-slate-100 space-y-2`.

#### B. Quick Composer đầu trang & Thanh Tab lọc
- Thay khung tiêu đề `Bảng tin SmartShop` 2 dòng cồng kềnh bằng **Quick Composer** gồm avatar user + nút bấm `"Chia sẻ đánh giá hoặc sản phẩm hay..."` + hàng nút nhanh (`Ảnh`, `Gắn sản phẩm`, `Đăng bài`) gọi thẳng modal tạo bài viết hiện có.
- Thanh tab lọc dạng pill cuộn ngang 1 dòng mượt (`Nổi bật` | `Mới nhất` | `Bài viết của tôi`, gắn đúng logic lọc/điều hướng hiện tại).

#### C. Lưới ảnh chuẩn `object-cover` (Xóa triệt để viền trắng & lỗi overlay `+1`)
- Đổi toàn bộ ảnh trong lưới nhiều ảnh (2, 3, 4+ ảnh) từ `object-contain` sang `w-full h-full object-cover` đặt trong các ô tỷ lệ cố định (`aspect-square` với 2 ảnh & 4+ ảnh; ảnh 1 `col-span-2 aspect-[16/10]` + 2 ô `aspect-square` với 3 ảnh).
- Ô ảnh thứ 4 khi còn ảnh dư phủ lớp tối `bg-black/55` kín khít trọn ô ảnh kèm số `+N` căn giữa sắc nét.
- Trên Mobile cho lưới ảnh tràn sát 2 mép màn hình; trên Desktop bo góc `md:mx-4 md:rounded-xl`. Giữ/thêm Lightbox bấm vào xem ảnh gốc toàn màn hình.

#### D. Thẻ sản phẩm gắn kèm trượt ngang 1 hàng (Không bị lẻ dòng 2)
- Chuyển khu vực `Sản phẩm được gắn thẻ (N)` thành 1 hàng ngang cuộn mượt (`flex flex-nowrap gap-2.5 overflow-x-auto pb-1`, ẩn scrollbar) với các thẻ `shrink-0 w-[236px] sm:w-[260px]` gồm ảnh vuông nền sáng, tên `truncate`, giá xanh nổi bật và icon mũi tên `ChevronRight` báo bấm xem được.

#### E. Dòng cảm xúc gọn & Thanh hành động 3 cột (Fix dứt điểm lỗi chồng icon trên Mobile)
- **Dòng thống kê cảm xúc:** Gỡ phần liệt kê dài lặp trong ngoặc đơn `(👍 1 · ❤️ 1 · 😂 1)`. Chỉ hiển thị cụm icon cảm xúc chồng nhẹ + `{total} cảm xúc` (giữ tooltip/modal xem chi tiết nếu dự án đang có).
- **Thanh hành động (`Thích` / `Bình luận` / `Chia sẻ`):** Chia đều bằng `grid grid-cols-3 gap-1 border-t pt-1.5`.
  - **Sửa triệt để lỗi icon mặt cười `+` đè lên nút `Bình luận` trên Mobile:** Xóa nút icon mặt cười tách rời chen giữa hai cột; chỉ dùng 1 nút `Thích` duy nhất (hover trên Desktop hoặc nhấn giữ/mở popover cảm xúc nổi lên trên `bottom-full`) để không bao giờ đè sang nút `Bình luận`.

#### F. Trang Chi tiết bài viết & Bình luận siêu gọn
- **Dọn sạch thanh thao tác bị rớt 2 dòng dưới mỗi bình luận:**
  - Chuyển `Sửa` và `Xóa` vào menu `⋯` (`DropdownMenu`) đặt ngang hàng bên cạnh bong bóng bình luận (hiện nhẹ khi hover trên Desktop `md:opacity-0 md:group-hover:opacity-100`, luôn gọn trên Mobile).
  - Bỏ nút icon mặt cười `+` dư thừa; gắn badge tổng cảm xúc (vd `😮 1`) nổi nhỏ ở góc dưới phải bong bóng bình luận.
  - Phía dưới mỗi bình luận chỉ giữ **đúng 1 dòng thao tác duy nhất**: `Thích` (có chọn cảm xúc) · `Trả lời`.
  - Ảnh/video đính kèm trong bình luận giới hạn `max-h-40 w-auto max-w-[220px] rounded-xl object-cover cursor-zoom-in`.
- **Thanh viết bình luận 1 hàng gọn & cố định đáy (`sticky`/`fixed bottom-0`):**
  - Sửa lỗi `textarea` quá cao (bỏ góc kéo bằng `resize-none`, dùng `rows={1}` + auto-resize `max-h-[108px]`) và sửa lỗi nút `Gửi bình luận` bị rớt dòng lệch trái trên Mobile.
  - Gom đúng 1 hàng ngang `flex items-end gap-2`: `[Nút Ảnh/Video] [Textarea flex-1] [Nút Gửi]`.
  - Chỉ hiển thị bộ đếm `{count}/2000` khi người dùng bắt đầu nhập (`count > 0`).
  - Ghim thanh nhập bình luận cố định ở đáy màn hình trên Mobile (`fixed inset-x-0 bottom-0 z-30` kèm `pb-20` cho container trang) và `md:sticky md:bottom-0` trên Desktop để đọc bình luận sâu vẫn gõ trả lời ngay.

### 3. Checklist kiểm tra trước khi báo hoàn thành
1. Mobile (`375px–390px`): bài viết tràn viền mượt, không chồng icon ở nút Bình luận, lưới ảnh 2×2 kín ô không viền trắng, thao tác dưới bình luận nằm đúng 1 dòng, ô viết bình luận gọn 1 hàng bám đáy.
2. Desktop: bố cục 2 cột căn giữa cân đối, cột phải `Cộng đồng SmartShop` bám dính `sticky`, sản phẩm gắn thẻ trượt ngang không lẻ dòng.
3. Chạy `lint` và `build` đảm bảo 0 lỗi.
export const AI_MAX_MESSAGE_LENGTH = 500

export const AI_CAPABILITIES = [
  {
    id: 'natural-search',
    icon: 'search',
    title: 'Tìm kiếm tự nhiên',
    description: 'Hiểu nhu cầu, danh mục và khoảng giá từ câu hỏi thường ngày.',
  },
  {
    id: 'budget-advice',
    icon: 'wallet',
    title: 'Tư vấn theo ngân sách',
    description: 'Gợi ý lựa chọn tối ưu trong tầm giá bạn mong muốn.',
  },
  {
    id: 'compare',
    icon: 'scale',
    title: 'So sánh sản phẩm',
    description: 'Đối chiếu ưu điểm, mức giá và gian hàng ngay trong hội thoại.',
  },
]

export const AI_SUGGESTED_PROMPTS = [
  {
    id: 'budget-headphones',
    category: 'Tìm kiếm',
    mode: 'search',
    icon: 'search',
    title: 'Tai nghe dưới 500.000đ',
    prompt: 'Tìm giúp tôi tai nghe bluetooth dưới 500.000đ đang còn hàng',
  },
  {
    id: 'compare-options',
    category: 'So sánh',
    mode: 'chat',
    icon: 'scale',
    title: 'So sánh lựa chọn bán chạy',
    prompt: 'So sánh giúp tôi các mẫu áo thun cotton phổ biến và giá tốt nhất',
  },
  {
    id: 'gift-suggestion',
    category: 'Tư vấn',
    mode: 'chat',
    icon: 'sparkles',
    title: 'Gợi ý quà tặng công nghệ',
    prompt: 'Tư vấn phụ kiện công nghệ làm quà tặng trong khoảng 300k đến 700k',
  },
  {
    id: 'quick-search',
    category: 'Tìm nhanh',
    mode: 'search',
    icon: 'wallet',
    title: 'Sản phẩm mới về hôm nay',
    prompt: 'Tìm các sản phẩm nổi bật mới mở bán trên SmartShop',
  },
]

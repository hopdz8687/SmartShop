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
    category: 'Ngân sách',
    icon: 'wallet',
    title: 'Tai nghe dưới 500.000đ',
    prompt: 'Tìm giúp tôi tai nghe bluetooth dưới 500.000đ đang còn hàng',
  },
  {
    id: 'compare-options',
    category: 'So sánh',
    icon: 'scale',
    title: 'So sánh lựa chọn bán chạy',
    prompt: 'So sánh giúp tôi các mẫu áo thun cotton phổ biến và giá tốt nhất',
  },
  {
    id: 'gift-suggestion',
    category: 'Tư vấn',
    icon: 'sparkles',
    title: 'Gợi ý quà tặng công nghệ',
    prompt: 'Tư vấn phụ kiện công nghệ làm quà tặng trong khoảng 300k đến 700k',
  },
  {
    id: 'quick-search',
    category: 'Tìm nhanh',
    icon: 'search',
    title: 'Sản phẩm mới về hôm nay',
    prompt: 'Gợi ý cho tôi các sản phẩm nổi bật mới mở bán trên SmartShop',
  },
]

/**
 * Local UI-only preview responder for Task 10.3.1.
 * Will be replaced by real /api/v1/ai/chat integration in Task 10.3.2.
 */
export function buildPreviewAssistantReply(userText) {
  const normalized = userText.trim().toLowerCase()

  if (normalized.includes('không có') || normalized.includes('empty')) {
    return {
      reply:
        'Chế độ xem trước UI: chưa có sản phẩm mẫu phù hợp với từ khóa này. Khi kết nối Backend ở bước tiếp theo, hệ thống sẽ hiển thị kết quả thật từ catalog SmartShop.',
      products: [],
      isPreview: true,
    }
  }

  return {
    reply:
      'Đây là giao diện phản hồi xem trước cho câu hỏi của bạn. Ở Task 10.3.2, khu vực bên dưới sẽ hiển thị các Product Card thực tế do Backend xác thực từ catalog SmartShop.',
    products: [
      {
        id: 'preview-1',
        categoryName: 'Gợi ý phù hợp',
        brand: 'SmartShop Preview',
        name: 'Khung hiển thị Product Card #1 (sẵn sàng kết nối API)',
        minPrice: 249000,
        maxPrice: 299000,
        storeName: 'Gian hàng đối tác SmartShop',
        primaryImageUrl: null,
        isPreviewPlaceholder: true,
      },
      {
        id: 'preview-2',
        categoryName: 'So sánh giá tốt',
        brand: 'SmartShop Preview',
        name: 'Khung hiển thị Product Card #2 (sẵn sàng kết nối API)',
        minPrice: 390000,
        maxPrice: 390000,
        storeName: 'Cửa hàng chính hãng',
        primaryImageUrl: null,
        isPreviewPlaceholder: true,
      },
    ],
    isPreview: true,
  }
}

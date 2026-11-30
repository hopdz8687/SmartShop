export const AI_MAX_MESSAGE_LENGTH = 500

export const AI_CAPABILITIES = [
  {
    id: 'general-chat',
    icon: 'sparkles',
    title: 'Trò chuyện đa chủ đề',
    description: 'Tâm sự đời thường, hỏi đáp học tập, lập trình và công nghệ tự nhiên.',
  },
  {
    id: 'natural-search',
    icon: 'search',
    title: 'Tìm kiếm & Tư vấn',
    description: 'Hiểu nhu cầu và ngân sách để gợi ý sản phẩm đang mở bán trên SmartShop.',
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
    category: 'Mua sắm',
    icon: 'search',
    title: 'Tai nghe dưới 500.000đ',
    prompt: 'Tìm giúp tôi tai nghe bluetooth dưới 500.000đ đang còn hàng',
  },
  {
    id: 'compare-options',
    category: 'So sánh',
    icon: 'scale',
    title: 'So sánh sản phẩm',
    prompt: 'So sánh giúp tôi iQOO Z9 Turbo và Samsung S24 Ultra',
  },
  {
    id: 'tech-learning',
    category: 'Học tập',
    icon: 'sparkles',
    title: 'Giải thích kiến thức IT',
    prompt: 'Mình đang học Java, giải thích OOP giúp mình dễ hiểu nhé',
  },
  {
    id: 'friendly-greeting',
    category: 'Trò chuyện',
    icon: 'wallet',
    title: 'Làm quen với Hợp AI',
    prompt: 'Xin chào Hợp AI, hôm nay bạn thế nào?',
  },
]

import { AI_MAX_MESSAGE_LENGTH } from '@/features/ai/data/aiSuggestions'

function shortenProductName(name, maxLength = 28) {
  if (!name || typeof name !== 'string') return ''
  const normalized = name.trim().replace(/\s+/g, ' ')
  if (normalized.length <= maxLength) return normalized
  return `${normalized.slice(0, maxLength - 1).trimEnd()}…`
}

function normalizeText(value) {
  return typeof value === 'string' ? value.trim().toLowerCase() : ''
}

function hasAnyKeyword(text, keywords) {
  if (!text) return false
  return keywords.some((keyword) => text.includes(keyword))
}

function pickUniqueSuggestions(candidates, recentUserPrompts, limit = 3) {
  const seen = new Set(recentUserPrompts.map((item) => normalizeText(item)))
  const result = []

  for (const item of candidates) {
    const trimmed = typeof item === 'string' ? item.trim() : ''
    if (!trimmed || trimmed.length > AI_MAX_MESSAGE_LENGTH) continue
    const normalized = normalizeText(trimmed)
    if (seen.has(normalized)) continue
    seen.add(normalized)
    result.push(trimmed)
    if (result.length >= limit) break
  }

  return result
}

/**
 * Generates 2-3 context-aware follow-up prompts for the latest AI response.
 * Returns [] for errors, fallbacks, out-of-scope replies, or invalid messages.
 */
export function buildFollowUpSuggestions(
  assistantMessage,
  previousUserMessage = null,
  allMessages = [],
) {
  if (!assistantMessage || assistantMessage.role !== 'assistant') {
    return []
  }

  if (
    assistantMessage.outOfScope ||
    assistantMessage.fallbackUsed ||
    assistantMessage.isError ||
    !assistantMessage.content?.trim()
  ) {
    return []
  }

  const recentUserPrompts = Array.isArray(allMessages)
    ? allMessages
        .filter((msg) => msg?.role === 'user' && msg?.content?.trim())
        .slice(-6)
        .map((msg) => msg.content)
    : []

  const products = Array.isArray(assistantMessage.products)
    ? assistantMessage.products
    : []
  const isShopping = Boolean(assistantMessage.isShopping)

  if (isShopping) {
    if (products.length >= 2) {
      const first = shortenProductName(products[0]?.name)
      const second = shortenProductName(products[1]?.name)
      const comparePrompt =
        first && second
          ? `So sánh ${first} và ${second} giúp mình`
          : 'So sánh chi tiết 2 sản phẩm đầu giúp mình'

      const candidates = [
        comparePrompt,
        'Mẫu nào đáng mua nhất theo mức giá và đánh giá?',
        assistantMessage.appliedFilters?.maxPrice != null
          ? 'Nới rộng tầm giá thêm một chút có mẫu nào tốt hơn?'
          : 'Còn sản phẩm nào rẻ hơn hoặc cấu hình tốt hơn không?',
      ]
      return pickUniqueSuggestions(candidates, recentUserPrompts, 3)
    }

    if (products.length === 1) {
      const first = shortenProductName(products[0]?.name)
      const detailPrompt = first
        ? `${first} có ưu và nhược điểm gì nổi bật?`
        : 'Sản phẩm này có ưu và nhược điểm gì nổi bật?'

      return pickUniqueSuggestions(
        [
          detailPrompt,
          'Còn lựa chọn nào khác tương tự đang còn hàng không?',
          'Tư vấn giúp mình tiêu chí chọn mua phù hợp nhu cầu',
        ],
        recentUserPrompts,
        3,
      )
    }

    return pickUniqueSuggestions(
      [
        'Gợi ý giúp mình từ khóa hoặc tầm giá phù hợp hơn',
        'Có sản phẩm tương tự nào đang mở bán trên SmartShop không?',
        'Tư vấn giúp mình các tiêu chí chọn mua sản phẩm này',
      ],
      recentUserPrompts,
      3,
    )
  }

  const combinedText = normalizeText(
    `${previousUserMessage?.content || ''} ${assistantMessage.content || ''}`,
  )

  const isCodeOrTech =
    combinedText.includes('```') ||
    hasAnyKeyword(combinedText, [
      'java',
      'spring',
      'react',
      'javascript',
      'python',
      'sql',
      'code',
      'api',
      'bug',
      'lỗi',
      'thuật toán',
      'oop',
      'database',
      'lập trình',
    ])

  if (isCodeOrTech) {
    return pickUniqueSuggestions(
      [
        'Giải thích chi tiết hơn kèm ví dụ thực tế nhé',
        'Có lỗi phổ biến hoặc lưu ý nào cần tránh không?',
        'Gợi ý cho mình cách tối ưu hoặc best practices',
      ],
      recentUserPrompts,
      3,
    )
  }

  const isComparisonOrChoice = hasAnyKeyword(combinedText, [
    'so sánh',
    'ưu điểm',
    'nhược điểm',
    'nên chọn',
    'khác nhau',
    'đối chiếu',
  ])

  if (isComparisonOrChoice) {
    return pickUniqueSuggestions(
      [
        'Tóm tắt ngắn gọn giúp mình nên chọn phương án nào?',
        'Cho mình thêm ví dụ cụ thể để dễ hình dung hơn',
        'Còn lưu ý quan trọng nào khác trước khi quyết định?',
      ],
      recentUserPrompts,
      3,
    )
  }

  const isCasualGreeting = hasAnyKeyword(
    normalizeText(previousUserMessage?.content || ''),
    ['xin chào', 'chào', 'hello', 'hi ', 'thế nào', 'khỏe không', 'yêu', 'cảm ơn'],
  )

  if (isCasualGreeting) {
    return pickUniqueSuggestions(
      [
        'Gợi ý giúp mình vài sản phẩm nổi bật hôm nay',
        'Bạn có thể hỗ trợ mình những việc gì?',
        'Tìm giúp mình phụ kiện công nghệ giá tốt',
      ],
      recentUserPrompts,
      3,
    )
  }

  return pickUniqueSuggestions(
    [
      'Giải thích đơn giản hơn với ví dụ dễ hiểu nhé',
      'Tóm tắt 3 ý chính quan trọng nhất giúp mình',
      'Mình muốn tìm hiểu sâu hơn về chủ đề này',
    ],
    recentUserPrompts,
    3,
  )
}

import { useState } from 'react'
import { motion, useReducedMotion } from 'framer-motion'
import {
  CornerDownRight,
  PackageSearch,
  SlidersHorizontal,
  Sparkles,
  User,
} from 'lucide-react'
import { AiMarkdownContent } from '@/features/ai/components/AiMarkdownContent'
import { AiProductCard } from '@/features/ai/components/AiProductCard'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'

function formatTime(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return new Intl.DateTimeFormat('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

export function AiMessageBubble({
  message,
  userAvatarUrl = null,
  userName = '',
  followUpSuggestions = [],
  onSelectSuggestion,
  suggestionsDisabled = false,
}) {
  const prefersReducedMotion = useReducedMotion()
  const [avatarFailed, setAvatarFailed] = useState(false)
  const isUser = message.role === 'user'
  const products = Array.isArray(message.products) ? message.products : null
  const filters = message.appliedFilters
  const isShopping = Boolean(message.isShopping)

  const filterChips = []
  if (isShopping) {
    if (filters?.keyword) {
      filterChips.push(`Từ khóa: ${filters.keyword}`)
    }
    if (filters?.categoryName) {
      filterChips.push(`Danh mục: ${filters.categoryName}`)
    }
    if (filters?.minPrice != null) {
      filterChips.push(`Từ ${formatCurrency(filters.minPrice)}`)
    }
    if (filters?.maxPrice != null) {
      filterChips.push(`Đến ${formatCurrency(filters.maxPrice)}`)
    }
  }

  if (isUser) {
    return (
      <motion.div
        initial={prefersReducedMotion ? false : { opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.2, ease: 'easeOut' }}
        className="flex justify-end gap-2.5"
      >
        <div className="flex max-w-[85%] flex-col items-end gap-1 sm:max-w-[75%]">
          <div className="rounded-2xl rounded-br-sm bg-blue-600 px-4 py-2.5 text-sm leading-relaxed whitespace-pre-wrap break-words text-white shadow-xs">
            {message.content}
          </div>
          <span className="px-1 text-[11px] text-muted-foreground tabular-nums">
            {formatTime(message.createdAt)}
          </span>
        </div>
        {userAvatarUrl && !avatarFailed ? (
          <img
            src={userAvatarUrl}
            alt={userName || 'Bạn'}
            onError={() => setAvatarFailed(true)}
            className="mt-0.5 size-8 shrink-0 rounded-full object-cover ring-1 ring-border"
          />
        ) : (
          <span
            aria-hidden="true"
            className="mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full bg-secondary text-primary ring-1 ring-primary/15"
          >
            <User className="size-4" />
          </span>
        )}
      </motion.div>
    )
  }

  return (
    <motion.div
      initial={prefersReducedMotion ? false : { opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.22, ease: 'easeOut' }}
      className="flex items-start gap-2.5 sm:gap-3"
    >
      <span
        aria-hidden="true"
        className="mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full bg-primary text-primary-foreground shadow-xs"
      >
        <Sparkles className="size-4" />
      </span>

      <div className="min-w-0 flex-1 space-y-3">
        <div className="py-0.5">
          <div className="mb-1.5 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <span className="text-xs font-semibold text-foreground">Hợp AI</span>
              {message.mode === 'search' && (
                <span className="rounded-full bg-blue-50 px-2 py-0.5 text-[10px] font-semibold text-blue-600">
                  Tìm kiếm nhanh
                </span>
              )}
              {message.outOfScope && (
                <span className="rounded-full bg-amber-50 px-2 py-0.5 text-[10px] font-semibold text-amber-700 ring-1 ring-amber-200">
                  Ngoài phạm vi
                </span>
              )}
              {message.fallbackUsed && (
                <span className="rounded-full bg-muted px-2 py-0.5 text-[10px] font-medium text-muted-foreground">
                  {isShopping ? 'Tìm kiếm trực tiếp' : 'AI tạm gián đoạn'}
                </span>
              )}
            </div>
            <span className="text-[11px] text-muted-foreground tabular-nums">
              {formatTime(message.createdAt)}
            </span>
          </div>

          <AiMarkdownContent content={message.content} />

          {filterChips.length > 0 && (
            <div className="mt-3 flex flex-wrap items-center gap-1.5">
              <span className="inline-flex items-center gap-1 text-[11px] font-medium text-muted-foreground">
                <SlidersHorizontal className="size-3" aria-hidden="true" />
                Bộ lọc đã áp dụng:
              </span>
              {filterChips.map((chip) => (
                <span
                  key={chip}
                  className="rounded-md bg-muted px-2 py-0.5 text-[11px] font-medium text-foreground"
                >
                  {chip}
                </span>
              ))}
            </div>
          )}

          {isShopping && products && products.length > 0 && (
            <div className="mt-4 space-y-2.5 border-t border-border/60 pt-3.5">
              <div className="flex items-center justify-between gap-2">
                <p className="text-xs font-semibold text-muted-foreground">
                  Sản phẩm gợi ý ({products.length})
                </p>
              </div>
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {products.map((product) => (
                  <AiProductCard key={product.id} product={product} />
                ))}
              </div>
            </div>
          )}

          {isShopping && products && products.length === 0 && !message.outOfScope && (
            <div className="mt-3.5 flex items-center gap-2.5 rounded-xl border border-dashed border-border bg-muted/35 px-3.5 py-2.5 text-xs text-muted-foreground">
              <PackageSearch className="size-4 shrink-0 text-primary" aria-hidden="true" />
              <span>
                Không có sản phẩm phù hợp để hiển thị. Bạn có thể thử mô tả từ khóa hoặc khoảng giá khác.
              </span>
            </div>
          )}
        </div>

        {Array.isArray(followUpSuggestions) &&
          followUpSuggestions.length > 0 &&
          onSelectSuggestion && (
            <div
              aria-label="Gợi ý câu hỏi tiếp theo"
              className="flex flex-wrap items-center gap-2 pt-0.5"
            >
              {followUpSuggestions.map((suggestion) => (
                <button
                  key={suggestion}
                  type="button"
                  disabled={suggestionsDisabled}
                  onClick={() => onSelectSuggestion(suggestion)}
                  className="inline-flex min-h-[34px] max-w-full cursor-pointer items-center gap-1.5 rounded-full border border-border/80 bg-background px-3 py-1.5 text-left text-xs font-medium text-foreground shadow-2xs transition-colors hover:border-primary/40 hover:bg-secondary/70 hover:text-primary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:cursor-not-allowed disabled:opacity-50"
                >
                  <CornerDownRight
                    className="size-3.5 shrink-0 text-primary"
                    aria-hidden="true"
                  />
                  <span className="break-words">{suggestion}</span>
                </button>
              ))}
            </div>
          )}
      </div>
    </motion.div>
  )
}

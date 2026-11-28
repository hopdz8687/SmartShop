import { motion, useReducedMotion } from 'framer-motion'
import { ArrowRight, Info, Scale, Search, Sparkles, Wallet } from 'lucide-react'
import { AI_CAPABILITIES, AI_SUGGESTED_PROMPTS } from '@/features/ai/data/aiSuggestions'

const ICON_MAP = {
  search: Search,
  wallet: Wallet,
  scale: Scale,
  sparkles: Sparkles,
}

export function AiWelcomeScreen({ userName, onSelectPrompt, disabled }) {
  const prefersReducedMotion = useReducedMotion()
  const greetingName = userName?.trim() ? `, ${userName.trim()}` : ''

  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-6 py-4 sm:py-8">
      <motion.section
        initial={prefersReducedMotion ? false : { opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.28, ease: 'easeOut' }}
        className="relative overflow-hidden rounded-2xl border border-primary/15 bg-gradient-to-br from-secondary/80 via-card to-card p-5 shadow-xs sm:p-7"
      >
        <div
          aria-hidden="true"
          className="pointer-events-none absolute -top-12 -right-12 size-40 rounded-full bg-primary/10 blur-2xl"
        />

        <div className="relative flex flex-col gap-4">
          <div className="inline-flex w-fit items-center gap-2 rounded-full border border-primary/20 bg-card px-3 py-1 text-xs font-semibold text-primary shadow-2xs">
            <Sparkles className="size-3.5" aria-hidden="true" />
            Trợ lý mua sắm SmartShop
          </div>

          <div className="space-y-2">
            <h2 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
              Xin chào{greetingName}, bạn đang tìm sản phẩm nào hôm nay?
            </h2>
            <p className="max-w-2xl text-sm leading-relaxed text-muted-foreground">
              Mô tả nhu cầu, khoảng giá hoặc sản phẩm bạn muốn so sánh. Trợ lý AI sẽ tổng hợp gợi ý dựa trên catalog sản phẩm đang mở bán và còn hàng trên SmartShop.
            </p>
          </div>

          <div className="grid gap-2.5 pt-1 sm:grid-cols-3">
            {AI_CAPABILITIES.map((item) => {
              const Icon = ICON_MAP[item.icon] || Sparkles
              return (
                <div
                  key={item.id}
                  className="flex items-start gap-2.5 rounded-xl border border-border/70 bg-card/85 p-3"
                >
                  <span className="flex size-8 shrink-0 items-center justify-center rounded-lg bg-secondary text-primary">
                    <Icon className="size-4" aria-hidden="true" />
                  </span>
                  <div className="min-w-0">
                    <p className="text-xs font-semibold text-foreground">{item.title}</p>
                    <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">
                      {item.description}
                    </p>
                  </div>
                </div>
              )
            })}
          </div>
        </div>
      </motion.section>

      <section aria-labelledby="ai-suggestions-heading" className="space-y-3">
        <div className="flex items-center justify-between gap-2 px-0.5">
          <h3
            id="ai-suggestions-heading"
            className="text-xs font-semibold tracking-wider text-muted-foreground uppercase"
          >
            Câu hỏi gợi ý
          </h3>
          <span className="text-xs text-muted-foreground">Chọn nhanh để bắt đầu</span>
        </div>

        <div className="grid gap-3 sm:grid-cols-2">
          {AI_SUGGESTED_PROMPTS.map((item, idx) => {
            const Icon = ICON_MAP[item.icon] || Sparkles
            return (
              <motion.button
                key={item.id}
                type="button"
                disabled={disabled}
                onClick={() => onSelectPrompt(item.prompt, item.mode)}
                initial={prefersReducedMotion ? false : { opacity: 0, y: 8 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{ duration: 0.24, delay: prefersReducedMotion ? 0 : idx * 0.04 }}
                className="group flex min-h-[76px] w-full cursor-pointer items-start justify-between gap-3 rounded-xl border border-border/80 bg-card p-4 text-left shadow-2xs transition-all duration-200 hover:-translate-y-0.5 hover:border-primary/40 hover:bg-secondary/35 hover:shadow-sm focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50 disabled:cursor-not-allowed disabled:opacity-50"
              >
                <div className="flex min-w-0 items-start gap-3">
                  <span className="mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-lg bg-secondary text-primary transition-colors group-hover:bg-primary group-hover:text-primary-foreground">
                    <Icon className="size-4" aria-hidden="true" />
                  </span>
                  <div className="min-w-0 space-y-1">
                    <div className="flex items-center gap-2">
                      <span className="text-xs font-semibold text-primary">
                        {item.category}
                      </span>
                      <span className="text-xs font-medium text-foreground">
                        {item.title}
                      </span>
                    </div>
                    <p className="line-clamp-2 text-xs leading-relaxed text-muted-foreground">
                      “{item.prompt}”
                    </p>
                  </div>
                </div>
                <ArrowRight
                  className="mt-1 size-4 shrink-0 text-muted-foreground transition-transform duration-200 group-hover:translate-x-0.5 group-hover:text-primary"
                  aria-hidden="true"
                />
              </motion.button>
            )
          })}
        </div>
      </section>

      <div className="flex items-start gap-2 rounded-xl border border-border/70 bg-muted/45 px-3.5 py-2.5 text-xs text-muted-foreground">
        <Info className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
        <p className="leading-relaxed">
          Lưu ý: Trợ lý AI chỉ tư vấn và so sánh sản phẩm công khai trên SmartShop; không tự động đặt hàng, thay đổi giá hoặc truy cập đơn hàng cá nhân.
        </p>
      </div>
    </div>
  )
}

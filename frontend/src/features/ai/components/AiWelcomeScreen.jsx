import { motion, useReducedMotion } from 'framer-motion'
import { Scale, Search, Sparkles, Wallet } from 'lucide-react'
import { AI_SUGGESTED_PROMPTS } from '@/features/ai/data/aiSuggestions'

const ICON_MAP = {
  search: Search,
  wallet: Wallet,
  scale: Scale,
  sparkles: Sparkles,
}

export function AiWelcomeScreen({ userName, onSelectPrompt, disabled }) {
  const prefersReducedMotion = useReducedMotion()
  const trimmedName = userName?.trim()

  return (
    <div className="mx-auto flex min-h-full w-full max-w-3xl flex-col justify-center px-2 py-4 sm:px-0 sm:py-8">
      <motion.div
        initial={prefersReducedMotion ? false : { opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.25, ease: 'easeOut' }}
        className="space-y-2 text-center sm:text-left"
      >
        <h2 className="text-xl font-semibold tracking-tight leading-snug text-foreground sm:text-3xl">
          {trimmedName ? (
            <>
              Xin chào,{' '}
              <span className="bg-gradient-to-r from-blue-600 to-indigo-600 bg-clip-text text-transparent">
                {trimmedName}
              </span>
            </>
          ) : (
            'Xin chào!'
          )}
        </h2>
        <p className="text-sm text-muted-foreground sm:text-base">
          Hôm nay Hợp AI có thể giúp gì cho bạn?
        </p>
      </motion.div>

      <div
        role="region"
        aria-label="Câu hỏi gợi ý"
        className="mt-6 grid grid-cols-1 gap-2.5 sm:mt-8 sm:grid-cols-3"
      >
        {AI_SUGGESTED_PROMPTS.map((item, idx) => {
          const Icon = ICON_MAP[item.icon] || Sparkles
          return (
            <motion.button
              key={item.id}
              type="button"
              disabled={disabled}
              onClick={() => onSelectPrompt(item.prompt)}
              initial={prefersReducedMotion ? false : { opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.22, delay: prefersReducedMotion ? 0 : idx * 0.04 }}
              className="group flex w-full cursor-pointer items-center gap-3 rounded-2xl border border-border/80 bg-card/70 px-4 py-3 text-left transition-all duration-150 hover:-translate-y-0.5 hover:border-blue-500/40 hover:bg-blue-50/50 hover:shadow-xs focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500/40 disabled:cursor-not-allowed disabled:opacity-50 sm:flex-col sm:items-start sm:gap-2.5 sm:p-4"
            >
              <span className="flex size-8 shrink-0 items-center justify-center rounded-xl bg-blue-50 text-blue-600 transition-colors group-hover:bg-blue-600 group-hover:text-white">
                <Icon className="size-4" aria-hidden="true" />
              </span>
              <span className="text-sm font-medium leading-snug text-foreground">
                {item.prompt}
              </span>
            </motion.button>
          )
        })}
      </div>
    </div>
  )
}

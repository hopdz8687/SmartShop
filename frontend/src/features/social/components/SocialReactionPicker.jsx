import { AnimatePresence, motion, useReducedMotion } from 'framer-motion'
import { SOCIAL_REACTION_META } from '@/features/social/utils/socialFormatters'

const REACTION_LIST = Object.values(SOCIAL_REACTION_META)

export function SocialReactionPicker({ open, currentReaction, disabled = false, onSelect }) {
  const shouldReduceMotion = useReducedMotion()

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          role="menu"
          aria-label="Chọn cảm xúc"
          initial={shouldReduceMotion ? { opacity: 0 } : { opacity: 0, y: 8, scale: 0.94 }}
          animate={{ opacity: 1, y: 0, scale: 1 }}
          exit={shouldReduceMotion ? { opacity: 0 } : { opacity: 0, y: 6, scale: 0.95 }}
          transition={shouldReduceMotion ? { duration: 0 } : { duration: 0.16, ease: 'easeOut' }}
          className="absolute bottom-full left-0 z-30 mb-2 flex items-center gap-1 rounded-full border border-border bg-popover p-1.5 shadow-xl"
        >
          {REACTION_LIST.map((item) => {
            const isActive = currentReaction === item.type
            return (
              <motion.button
                key={item.type}
                type="button"
                role="menuitem"
                disabled={disabled}
                whileHover={shouldReduceMotion ? undefined : { scale: 1.24, y: -3 }}
                whileTap={shouldReduceMotion ? undefined : { scale: 0.95 }}
                onClick={() => onSelect(item.type)}
                title={item.label}
                aria-label={item.label}
                className={`flex size-9 cursor-pointer items-center justify-center rounded-full text-lg transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:cursor-not-allowed disabled:opacity-60 ${
                  isActive ? 'bg-primary/15 ring-2 ring-primary/50' : 'hover:bg-muted'
                }`}
              >
                <span aria-hidden="true">{item.emoji}</span>
              </motion.button>
            )
          })}
        </motion.div>
      )}
    </AnimatePresence>
  )
}

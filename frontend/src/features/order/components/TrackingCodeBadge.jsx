import { useState } from 'react'
import { Check, Copy } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function TrackingCodeBadge({ trackingCode, className = '' }) {
  const [copied, setCopied] = useState(false)

  if (!trackingCode) return null

  const handleCopy = async () => {
    if (!navigator?.clipboard) return
    try {
      await navigator.clipboard.writeText(trackingCode)
      setCopied(true)
      window.setTimeout(() => setCopied(false), 2000)
    } catch {
      // Ignore clipboard permission errors
    }
  }

  return (
    <span className={`inline-flex items-center gap-1 ${className}`}>
      <span className="rounded-md border border-border/80 bg-muted/40 px-2 py-0.5 font-mono text-xs font-medium text-foreground break-all">
        {trackingCode}
      </span>
      <Button
        type="button"
        variant="ghost"
        size="icon"
        onClick={handleCopy}
        aria-label="Sao chép mã vận đơn"
        title={copied ? 'Đã sao chép' : 'Sao chép mã vận đơn'}
        className="size-6 shrink-0 cursor-pointer text-muted-foreground hover:text-foreground"
      >
        {copied ? (
          <Check className="size-3.5 text-emerald-600" aria-hidden="true" />
        ) : (
          <Copy className="size-3.5" aria-hidden="true" />
        )}
      </Button>
    </span>
  )
}

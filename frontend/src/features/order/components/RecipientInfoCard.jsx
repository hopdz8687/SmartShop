import { MapPin, Phone, User as UserIcon } from 'lucide-react'
import {
  Card,
  CardContent,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'

export function RecipientInfoCard({
  title = 'Thông tin người nhận & Giao hàng',
  recipientName,
  recipientPhone,
  shippingAddress,
  shippingWard,
  shippingDistrict,
  shippingProvince,
  customerNote,
  noteLabel = 'Ghi chú của khách',
  columns = 1,
}) {
  const fullAddress = [
    shippingAddress,
    shippingWard,
    shippingDistrict,
    shippingProvince,
  ]
    .filter(Boolean)
    .join(', ')

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex items-center gap-2">
          <MapPin className="size-4 text-primary" aria-hidden="true" />
          <CardTitle className="text-base">{title}</CardTitle>
        </div>
      </CardHeader>
      <CardContent
        className={`grid gap-3.5 pt-4 text-sm ${
          columns === 2 ? 'sm:grid-cols-2' : 'grid-cols-1'
        }`}
      >
        <div className="space-y-1">
          <p className="text-xs font-medium text-muted-foreground">Người nhận</p>
          <p className="flex items-center gap-1.5 font-semibold text-foreground">
            <UserIcon className="size-3.5 shrink-0 text-muted-foreground" aria-hidden="true" />
            <span>{recipientName}</span>
          </p>
          <p className="flex items-center gap-1.5 text-muted-foreground tabular-nums">
            <Phone className="size-3.5 shrink-0" aria-hidden="true" />
            <span>{recipientPhone}</span>
          </p>
        </div>

        <div className="space-y-1">
          <p className="text-xs font-medium text-muted-foreground">Địa chỉ nhận hàng</p>
          <p className="font-medium leading-relaxed text-foreground">
            {fullAddress || '—'}
          </p>
        </div>

        {customerNote ? (
          <div
            className={`rounded-lg border border-border/60 bg-muted/30 px-3 py-2 text-xs ${
              columns === 2 ? 'sm:col-span-2' : ''
            }`}
          >
            <span className="font-semibold text-foreground">{noteLabel}: </span>
            <span className="text-muted-foreground">{customerNote}</span>
          </div>
        ) : null}
      </CardContent>
    </Card>
  )
}

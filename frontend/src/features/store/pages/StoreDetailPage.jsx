import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion } from 'framer-motion'
import {
  AlertCircle,
  ArrowLeft,
  Calendar,
  Loader2,
  Mail,
  MessageSquare,
  Phone,
  Store,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { useOpenConversationMutation } from '@/features/chat/hooks/useChat'
import { storeApi } from '@/features/store/api/storeApi'
import {
  StoreStatusBadge,
  formatDateTime,
} from '@/features/store/components/StoreStatusBadge'
import { ReviewSection } from '@/features/review/components/ReviewSection'
import { useAuth } from '@/hooks/useAuth'

export function StoreDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { user } = useAuth()
  const [chatError, setChatError] = useState(null)

  const roles = user?.roles || []
  const isCustomer = roles.includes('CUSTOMER')

  const storeQuery = useQuery({
    queryKey: ['public', 'stores', id],
    queryFn: async () => {
      const res = await storeApi.getPublicStore(id)
      return res.data
    },
    enabled: Boolean(id),
  })

  const openConversationMutation = useOpenConversationMutation()
  const store = storeQuery.data

  const handleStartChat = () => {
    if (!store?.id || openConversationMutation.isPending) return
    setChatError(null)
    openConversationMutation.mutate(store.id, {
      onSuccess: (res) => {
        const convId = res?.data?.id
        navigate(convId ? `/messages?conversationId=${convId}` : '/messages', {
          state: { initialConversation: res?.data },
        })
      },
      onError: (err) => {
        setChatError(err?.message || 'Không thể mở cuộc trò chuyện với cửa hàng này.')
      },
    })
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div>
          <Button asChild variant="ghost" size="sm" className="-ml-2 text-muted-foreground">
            <Link to="/products">
              <ArrowLeft className="size-4" aria-hidden="true" />
              Quay lại sản phẩm
            </Link>
          </Button>
        </div>

        {storeQuery.isLoading ? (
          <Card className="border-border/80">
            <CardHeader className="flex flex-row items-center gap-4">
              <Skeleton className="size-16 rounded-xl" />
              <div className="space-y-2">
                <Skeleton className="h-6 w-48" />
                <Skeleton className="h-4 w-32" />
              </div>
            </CardHeader>
            <CardContent className="space-y-3">
              <Skeleton className="h-4 w-full" />
              <Skeleton className="h-4 w-2/3" />
            </CardContent>
          </Card>
        ) : storeQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không tìm thấy cửa hàng</AlertTitle>
            <AlertDescription>
              {storeQuery.error?.message ||
                'Cửa hàng không tồn tại hoặc hiện đang tạm ngừng hoạt động.'}
            </AlertDescription>
          </Alert>
        ) : store ? (
          <motion.div
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.2 }}
            className="space-y-5"
          >
            <Card className="border-border/80 shadow-sm">
              <CardHeader className="border-b border-border/60">
                <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
                  <div className="flex items-center gap-4">
                    <div className="size-16 shrink-0 overflow-hidden rounded-xl border border-border bg-secondary/40">
                      {store.logoUrl ? (
                        <img
                          src={store.logoUrl}
                          alt={store.storeName}
                          className="h-full w-full object-cover"
                        />
                      ) : (
                        <div className="flex h-full w-full items-center justify-center text-primary">
                          <Store className="size-7" aria-hidden="true" />
                        </div>
                      )}
                    </div>
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <CardTitle className="text-xl">{store.storeName}</CardTitle>
                        <StoreStatusBadge status={store.status} />
                      </div>
                      <CardDescription className="mt-1 font-mono text-xs">
                        @{store.slug}
                      </CardDescription>
                    </div>
                  </div>

                  {isCustomer && (
                    <motion.div whileTap={{ scale: 0.98 }}>
                      <Button
                        type="button"
                        onClick={handleStartChat}
                        disabled={openConversationMutation.isPending}
                        className="w-full cursor-pointer font-semibold shadow-xs sm:w-auto"
                      >
                        {openConversationMutation.isPending ? (
                          <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                        ) : (
                          <MessageSquare className="size-4" aria-hidden="true" />
                        )}
                        {openConversationMutation.isPending
                          ? 'Đang mở chat...'
                          : 'Chat với cửa hàng'}
                      </Button>
                    </motion.div>
                  )}
                </div>
              </CardHeader>

              <CardContent className="space-y-5 pt-5">
                {chatError && (
                  <Alert
                    variant="destructive"
                    className="border-red-200 bg-red-50 text-red-800"
                  >
                    <AlertCircle className="size-4" aria-hidden="true" />
                    <AlertDescription className="text-xs text-current/90">
                      {chatError}
                    </AlertDescription>
                  </Alert>
                )}

                <div>
                  <h2 className="text-sm font-semibold text-foreground">
                    Giới thiệu cửa hàng
                  </h2>
                  <p className="mt-1.5 whitespace-pre-line text-sm leading-relaxed text-muted-foreground">
                    {store.description || 'Cửa hàng chưa cập nhật mô tả chi tiết.'}
                  </p>
                </div>

                <div className="grid gap-3 border-t border-border/60 pt-4 text-xs text-muted-foreground sm:grid-cols-3">
                  <div className="flex items-center gap-2">
                    <Mail className="size-4 text-primary" aria-hidden="true" />
                    <span>{store.contactEmail || 'Chưa cập nhật email'}</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <Phone className="size-4 text-primary" aria-hidden="true" />
                    <span className="tabular-nums">
                      {store.contactPhone || 'Chưa cập nhật SĐT'}
                    </span>
                  </div>
                  <div className="flex items-center gap-2">
                    <Calendar className="size-4 text-primary" aria-hidden="true" />
                    <span>Tham gia: {formatDateTime(store.createdAt)}</span>
                  </div>
                </div>
              </CardContent>
            </Card>

            <ReviewSection
              targetType="STORE"
              targetId={store.id}
              title="Đánh giá cửa hàng"
            />
          </motion.div>
        ) : null}
      </div>
    </AppShell>
  )
}

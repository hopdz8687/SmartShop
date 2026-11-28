import { useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  CheckCircle2,
  Loader2,
  MapPin,
  Pencil,
  Phone,
  Plus,
  Star,
  Trash2,
  User,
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
import { AddressFormDialog } from '@/features/address/components/AddressFormDialog'
import { DeleteAddressDialog } from '@/features/address/components/DeleteAddressDialog'
import {
  useAddressesQuery,
  useCreateAddressMutation,
  useDeleteAddressMutation,
  useSetDefaultAddressMutation,
  useUpdateAddressMutation,
} from '@/features/address/hooks/useAddresses'

export function AddressesPage() {
  const addressesQuery = useAddressesQuery()
  const createMutation = useCreateAddressMutation()
  const updateMutation = useUpdateAddressMutation()
  const setDefaultMutation = useSetDefaultAddressMutation()
  const deleteMutation = useDeleteAddressMutation()

  const [formOpen, setFormOpen] = useState(false)
  const [editingAddress, setEditingAddress] = useState(null)
  const [formError, setFormError] = useState(null)

  const [deletingAddress, setDeletingAddress] = useState(null)
  const [deleteError, setDeleteError] = useState(null)

  const [feedback, setFeedback] = useState(null)
  const [settingDefaultId, setSettingDefaultId] = useState(null)

  const addresses = addressesQuery.data || []

  const openCreateDialog = () => {
    setEditingAddress(null)
    setFormError(null)
    setFormOpen(true)
  }

  const openEditDialog = (address) => {
    setEditingAddress(address)
    setFormError(null)
    setFormOpen(true)
  }

  const handleFormSubmit = (payload) => {
    setFormError(null)
    setFeedback(null)

    if (editingAddress) {
      updateMutation.mutate(
        { id: editingAddress.id, payload },
        {
          onSuccess: () => {
            setFormOpen(false)
            setEditingAddress(null)
            setFeedback({
              type: 'success',
              message: 'Đã cập nhật thông tin địa chỉ giao hàng.',
            })
          },
          onError: (err) => {
            setFormError(err?.message || 'Không thể cập nhật địa chỉ.')
          },
        },
      )
      return
    }

    createMutation.mutate(payload, {
      onSuccess: () => {
        setFormOpen(false)
        setFeedback({
          type: 'success',
          message: 'Đã thêm địa chỉ giao hàng mới.',
        })
      },
      onError: (err) => {
        setFormError(err?.message || 'Không thể thêm địa chỉ mới.')
      },
    })
  }

  const handleSetDefault = (address) => {
    if (address.isDefault || setDefaultMutation.isPending) return
    setFeedback(null)
    setSettingDefaultId(address.id)
    setDefaultMutation.mutate(address.id, {
      onSuccess: () => {
        setSettingDefaultId(null)
        setFeedback({
          type: 'success',
          message: `Đã đặt địa chỉ của ${address.recipientName} làm mặc định.`,
        })
      },
      onError: (err) => {
        setSettingDefaultId(null)
        setFeedback({
          type: 'error',
          message: err?.message || 'Không thể đặt địa chỉ mặc định.',
        })
      },
    })
  }

  const handleConfirmDelete = (id) => {
    setDeleteError(null)
    setFeedback(null)
    deleteMutation.mutate(id, {
      onSuccess: () => {
        setDeletingAddress(null)
        setFeedback({
          type: 'success',
          message: 'Đã xóa địa chỉ khỏi sổ địa chỉ.',
        })
      },
      onError: (err) => {
        setDeleteError(err?.message || 'Không thể xóa địa chỉ này.')
      },
    })
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-foreground">
              Sổ địa chỉ
            </h1>
            <p className="mt-1 text-sm text-muted-foreground">
              Quản lý địa chỉ nhận hàng để thanh toán nhanh chóng và chính xác hơn.
            </p>
          </div>
          <Button
            type="button"
            onClick={openCreateDialog}
            className="cursor-pointer font-semibold shadow-xs"
          >
            <Plus className="size-4" aria-hidden="true" />
            Thêm địa chỉ mới
          </Button>
        </div>

        <AnimatePresence>
          {feedback && (
            <motion.div
              initial={{ opacity: 0, y: -6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18 }}
            >
              <Alert
                variant={feedback.type === 'error' ? 'destructive' : 'default'}
                className={
                  feedback.type === 'success'
                    ? 'border-green-200 bg-green-50 text-green-800'
                    : 'border-red-200 bg-red-50 text-red-800'
                }
              >
                {feedback.type === 'success' ? (
                  <CheckCircle2 className="size-4" aria-hidden="true" />
                ) : (
                  <AlertCircle className="size-4" aria-hidden="true" />
                )}
                <AlertTitle>
                  {feedback.type === 'success' ? 'Thành công' : 'Có lỗi xảy ra'}
                </AlertTitle>
                <AlertDescription className="text-current/90">
                  {feedback.message}
                </AlertDescription>
              </Alert>
            </motion.div>
          )}
        </AnimatePresence>

        {addressesQuery.isLoading ? (
          <div className="grid gap-4 sm:grid-cols-2">
            {[1, 2].map((item) => (
              <Card key={item} className="border-border/80">
                <CardHeader className="space-y-2">
                  <Skeleton className="h-5 w-40" />
                  <Skeleton className="h-4 w-28" />
                </CardHeader>
                <CardContent className="space-y-3">
                  <Skeleton className="h-4 w-full" />
                  <Skeleton className="h-4 w-2/3" />
                  <div className="flex gap-2 pt-2">
                    <Skeleton className="h-8 w-20" />
                    <Skeleton className="h-8 w-20" />
                  </div>
                </CardContent>
              </Card>
            ))}
          </div>
        ) : addressesQuery.isError ? (
          <Alert
            variant="destructive"
            className="border-red-200 bg-red-50 text-red-800"
          >
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải sổ địa chỉ</AlertTitle>
            <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-3 text-current/90">
              <span>
                {addressesQuery.error?.message ||
                  'Đã xảy ra lỗi khi tải danh sách địa chỉ.'}
              </span>
              <Button
                type="button"
                size="sm"
                variant="outline"
                onClick={() => addressesQuery.refetch()}
                className="cursor-pointer bg-white"
              >
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : addresses.length === 0 ? (
          <Card className="border-dashed border-border/90">
            <CardContent className="flex flex-col items-center justify-center gap-3 py-14 text-center">
              <span className="flex size-14 items-center justify-center rounded-full bg-secondary text-primary">
                <MapPin className="size-7" aria-hidden="true" />
              </span>
              <div>
                <h2 className="text-base font-semibold text-foreground">
                  Bạn chưa có địa chỉ giao hàng nào
                </h2>
                <p className="mt-1 max-w-sm text-xs text-muted-foreground">
                  Thêm địa chỉ nhận hàng đầu tiên để tự động điền thông tin khi đặt hàng
                  tại Checkout.
                </p>
              </div>
              <Button
                type="button"
                onClick={openCreateDialog}
                className="mt-1 cursor-pointer font-semibold"
              >
                <Plus className="size-4" aria-hidden="true" />
                Thêm địa chỉ đầu tiên
              </Button>
            </CardContent>
          </Card>
        ) : (
          <div className="grid gap-4 sm:grid-cols-2">
            {addresses.map((address) => {
              const isDefault = Boolean(address.isDefault)
              const isSettingThis = settingDefaultId === address.id

              return (
                <Card
                  key={address.id}
                  className={`flex flex-col justify-between transition-all ${
                    isDefault
                      ? 'border-primary/60 bg-secondary/20 shadow-sm'
                      : 'border-border/80 bg-card hover:border-border'
                  }`}
                >
                  <CardHeader className="pb-3">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div className="space-y-1">
                        <CardTitle className="flex items-center gap-1.5 text-base">
                          <User className="size-4 text-primary" aria-hidden="true" />
                          <span>{address.recipientName}</span>
                        </CardTitle>
                        <CardDescription className="flex items-center gap-1.5 text-xs">
                          <Phone className="size-3.5" aria-hidden="true" />
                          <span className="tabular-nums">{address.phone}</span>
                        </CardDescription>
                      </div>

                      {isDefault && (
                        <span className="inline-flex items-center gap-1 rounded-full border border-primary/30 bg-primary/10 px-2.5 py-0.5 text-xs font-semibold text-primary">
                          <Star className="size-3 fill-current" aria-hidden="true" />
                          Mặc định
                        </span>
                      )}
                    </div>
                  </CardHeader>

                  <CardContent className="flex flex-1 flex-col justify-between gap-4 pt-0">
                    <div className="flex items-start gap-2 rounded-lg border border-border/60 bg-background/80 p-3 text-xs text-muted-foreground">
                      <MapPin
                        className="mt-0.5 size-3.5 shrink-0 text-primary"
                        aria-hidden="true"
                      />
                      <p className="leading-relaxed text-foreground">
                        {[
                          address.addressDetail,
                          address.ward,
                          address.district,
                          address.province,
                        ]
                          .filter(Boolean)
                          .join(', ')}
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/50 pt-3">
                      <div className="flex items-center gap-2">
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => openEditDialog(address)}
                          className="cursor-pointer"
                        >
                          <Pencil className="size-3.5" aria-hidden="true" />
                          Sửa
                        </Button>
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => {
                            setDeleteError(null)
                            setDeletingAddress(address)
                          }}
                          className="cursor-pointer text-destructive hover:bg-red-50 hover:text-destructive"
                        >
                          <Trash2 className="size-3.5" aria-hidden="true" />
                          Xóa
                        </Button>
                      </div>

                      {!isDefault && (
                        <Button
                          type="button"
                          variant="secondary"
                          size="sm"
                          disabled={setDefaultMutation.isPending}
                          onClick={() => handleSetDefault(address)}
                          className="cursor-pointer font-medium"
                        >
                          {isSettingThis ? (
                            <Loader2
                              className="size-3.5 animate-spin"
                              aria-hidden="true"
                            />
                          ) : (
                            <Star className="size-3.5" aria-hidden="true" />
                          )}
                          Đặt mặc định
                        </Button>
                      )}
                    </div>
                  </CardContent>
                </Card>
              )
            })}
          </div>
        )}
      </div>

      <AddressFormDialog
        open={formOpen}
        initialAddress={editingAddress}
        isFirstAddress={!editingAddress && addresses.length === 0}
        isPending={createMutation.isPending || updateMutation.isPending}
        errorMessage={formError}
        onClose={() => {
          setFormOpen(false)
          setEditingAddress(null)
          setFormError(null)
        }}
        onSubmit={handleFormSubmit}
      />

      <DeleteAddressDialog
        address={deletingAddress}
        isPending={deleteMutation.isPending}
        errorMessage={deleteError}
        onClose={() => {
          setDeletingAddress(null)
          setDeleteError(null)
        }}
        onConfirm={handleConfirmDelete}
      />
    </AppShell>
  )
}

import { useId, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import {
  AlertCircle,
  Camera,
  CheckCircle2,
  ClipboardCheck,
  KeyRound,
  Loader2,
  Mail,
  Pencil,
  Phone,
  Shield,
  Store,
  User as UserIcon,
  UserCheck,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { authApi } from '@/features/auth/api/authApi'
import { AvatarCropDialog } from '@/features/auth/components/AvatarCropDialog'
import { ChangePasswordForm } from '@/features/auth/components/ChangePasswordForm'
import { CONVERSATIONS_QUERY_KEY } from '@/features/chat/hooks/useChat'
import { profileUpdateSchema } from '@/features/auth/schemas/authSchemas'
import {
  getDefaultAcceptForPurpose,
  validateMediaFile,
} from '@/features/media/utils/mediaValidation'
import { useAuth } from '@/hooks/useAuth'

const ROLE_LABELS = {
  CUSTOMER: 'Customer',
  SELLER: 'Seller',
  ADMIN: 'Admin',
}

const STATUS_BADGE_CLASSES = {
  ACTIVE: 'bg-green-50 text-green-700 border-green-200',
  PENDING: 'bg-amber-50 text-amber-700 border-amber-200',
  INACTIVE: 'bg-red-50 text-red-700 border-red-200',
  LOCKED: 'bg-red-50 text-red-700 border-red-200',
}

export function AccountPage() {
  const { user, updateCurrentUser } = useAuth()
  const queryClient = useQueryClient()
  const avatarInputId = useId()
  const avatarInputRef = useRef(null)

  const [activeTab, setActiveTab] = useState('profile')
  const [isEditing, setIsEditing] = useState(false)
  const [serverError, setServerError] = useState(null)
  const [successMessage, setSuccessMessage] = useState(null)
  const [avatarFileError, setAvatarFileError] = useState(null)
  const [cropFile, setCropFile] = useState(null)

  const roles = user?.roles || []
  const isCustomer = roles.includes('CUSTOMER')
  const isSeller = roles.includes('SELLER')
  const isAdmin = roles.includes('ADMIN')

  const statusBadgeClass =
    STATUS_BADGE_CLASSES[user?.status] || 'bg-secondary text-secondary-foreground border-border'

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(profileUpdateSchema),
    values: {
      fullName: user?.fullName || '',
      phone: user?.phone || '',
    },
  })

  const syncUpdatedUser = (updatedUser) => {
    updateCurrentUser(updatedUser)
    queryClient.invalidateQueries({ queryKey: ['videos'] })
    queryClient.invalidateQueries({ queryKey: ['reviews'] })
  }

  const handleStartEdit = () => {
    setServerError(null)
    setSuccessMessage(null)
    reset({
      fullName: user?.fullName || '',
      phone: user?.phone || '',
    })
    setIsEditing(true)
  }

  const handleCancelEdit = () => {
    setServerError(null)
    reset({
      fullName: user?.fullName || '',
      phone: user?.phone || '',
    })
    setIsEditing(false)
  }

  const onSubmitProfile = async (values) => {
    setServerError(null)
    setSuccessMessage(null)
    try {
      const payload = {
        fullName: values.fullName.trim(),
        phone: values.phone?.trim() ? values.phone.trim() : null,
      }
      const res = await authApi.updateProfile(payload)
      if (res?.data) {
        syncUpdatedUser(res.data)
      }
      setIsEditing(false)
      setSuccessMessage('Cập nhật hồ sơ cá nhân thành công.')
    } catch (err) {
      if (err?.fieldErrors) {
        for (const [field, msg] of Object.entries(err.fieldErrors)) {
          if (field === 'fullName' || field === 'phone') {
            setError(field, { type: 'server', message: msg })
          }
        }
      }
      setServerError(err?.message || 'Không thể cập nhật hồ sơ. Vui lòng thử lại.')
    }
  }

  const handleSelectAvatarFile = (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return

    setAvatarFileError(null)
    setSuccessMessage(null)
    const check = validateMediaFile(file, 'USER_AVATAR')
    if (!check.valid) {
      setAvatarFileError(check.message)
      return
    }
    setCropFile(file)
  }

  const handleAvatarSuccess = (updatedUser) => {
    syncUpdatedUser(updatedUser)
    queryClient.invalidateQueries({ queryKey: CONVERSATIONS_QUERY_KEY })
    queryClient.invalidateQueries({ queryKey: ['chat', 'messages'] })
    setCropFile(null)
    setAvatarFileError(null)
    setSuccessMessage('Cập nhật ảnh đại diện thành công.')
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          {/* Left Account Sidebar (Desktop) & Compact Tab Strip (Mobile) */}
          <aside className="lg:col-span-3">
            <Card className="border-border/80 shadow-xs">
              <CardContent className="p-4">
                <div className="flex items-center gap-3 border-b border-border/60 pb-4">
                  {user?.avatarUrl ? (
                    <img
                      src={user.avatarUrl}
                      alt={user.fullName || 'Ảnh đại diện'}
                      className="size-12 shrink-0 rounded-full border border-border object-cover"
                    />
                  ) : (
                    <span className="flex size-12 shrink-0 items-center justify-center rounded-full border border-blue-200 bg-secondary text-primary">
                      <UserIcon className="size-6" aria-hidden="true" />
                    </span>
                  )}
                  <div className="min-w-0">
                    <p className="truncate text-sm font-bold text-foreground">
                      {user?.fullName || 'Tài khoản'}
                    </p>
                    <p className="truncate text-xs text-muted-foreground">{user?.email}</p>
                  </div>
                </div>

                <nav
                  aria-label="Menu tài khoản"
                  className="mt-3 flex gap-2 overflow-x-auto lg:flex-col lg:gap-1"
                >
                  <button
                    type="button"
                    aria-current={activeTab === 'profile' ? 'page' : undefined}
                    onClick={() => setActiveTab('profile')}
                    className={`inline-flex shrink-0 cursor-pointer items-center gap-2.5 rounded-xl px-3 py-2 text-sm transition-colors ${
                      activeTab === 'profile'
                        ? 'bg-secondary font-semibold text-primary'
                        : 'font-medium text-muted-foreground hover:bg-muted hover:text-foreground'
                    }`}
                  >
                    <UserIcon className="size-4 shrink-0" aria-hidden="true" />
                    <span>Hồ sơ cá nhân</span>
                  </button>

                  <button
                    type="button"
                    aria-current={activeTab === 'password' ? 'page' : undefined}
                    onClick={() => setActiveTab('password')}
                    className={`inline-flex shrink-0 cursor-pointer items-center gap-2.5 rounded-xl px-3 py-2 text-sm transition-colors ${
                      activeTab === 'password'
                        ? 'bg-secondary font-semibold text-primary'
                        : 'font-medium text-muted-foreground hover:bg-muted hover:text-foreground'
                    }`}
                  >
                    <KeyRound className="size-4 shrink-0" aria-hidden="true" />
                    <span>Đổi mật khẩu</span>
                  </button>
                </nav>
              </CardContent>
            </Card>
          </aside>

          {/* Right Main Content */}
          <div className="space-y-6 lg:col-span-9">
            {activeTab === 'password' ? (
              <ChangePasswordForm />
            ) : (
              <>
                {successMessage && (
              <Alert className="border-emerald-500/40 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400">
                <CheckCircle2 className="size-4" aria-hidden="true" />
                <AlertDescription className="flex items-center justify-between gap-2">
                  <span>{successMessage}</span>
                  <button
                    type="button"
                    aria-label="Đóng thông báo"
                    onClick={() => setSuccessMessage(null)}
                    className="cursor-pointer rounded p-1 hover:bg-emerald-500/15"
                  >
                    <X className="size-3.5" aria-hidden="true" />
                  </button>
                </AlertDescription>
              </Alert>
            )}

            <Card className="border-border/80 shadow-sm">
              <CardHeader className="border-b border-border/60 pb-5">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <CardTitle className="text-xl">Hồ sơ của tôi</CardTitle>
                    <CardDescription className="mt-0.5">
                      Quản lý thông tin hồ sơ và ảnh đại diện tài khoản SmartShop
                    </CardDescription>
                  </div>

                  <div className="flex items-center gap-2">
                    <span
                      className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-semibold ${statusBadgeClass}`}
                    >
                      <CheckCircle2 className="size-3.5" aria-hidden="true" />
                      {user?.status}
                    </span>
                    {!isEditing && (
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={handleStartEdit}
                        className="cursor-pointer"
                      >
                        <Pencil className="size-3.5" aria-hidden="true" />
                        Chỉnh sửa
                      </Button>
                    )}
                  </div>
                </div>
              </CardHeader>

              <CardContent className="pt-6">
                <div className="grid grid-cols-1 gap-8 md:grid-cols-12">
                  {/* Profile Form */}
                  <form
                    onSubmit={handleSubmit(onSubmitProfile)}
                    className="order-2 space-y-5 md:order-1 md:col-span-8"
                  >
                    {serverError && (
                      <Alert variant="destructive">
                        <AlertCircle className="size-4" aria-hidden="true" />
                        <AlertDescription>{serverError}</AlertDescription>
                      </Alert>
                    )}

                    {/* Full Name */}
                    <div className="space-y-1.5">
                      <Label htmlFor="profile-fullName">Họ và tên</Label>
                      {isEditing ? (
                        <>
                          <Input
                            id="profile-fullName"
                            disabled={isSubmitting}
                            maxLength={150}
                            {...register('fullName')}
                            placeholder="Nhập họ và tên của bạn"
                          />
                          {errors.fullName && (
                            <p role="alert" className="text-xs text-destructive">
                              {errors.fullName.message}
                            </p>
                          )}
                        </>
                      ) : (
                        <div className="rounded-lg border border-border/70 bg-muted/40 px-3.5 py-2.5 text-sm font-semibold text-foreground">
                          {user?.fullName || 'Chưa cập nhật'}
                        </div>
                      )}
                    </div>

                    {/* Email (Always Read-only) */}
                    <div className="space-y-1.5">
                      <div className="flex items-center justify-between gap-2">
                        <Label className="inline-flex items-center gap-1.5">
                          <Mail className="size-3.5 text-primary" aria-hidden="true" />
                          Email
                        </Label>
                        <span className="text-[11px] text-muted-foreground">
                          Không thể thay đổi trực tiếp
                        </span>
                      </div>
                      <div className="flex items-center justify-between gap-2 rounded-lg border border-border/70 bg-muted/40 px-3.5 py-2.5">
                        <span className="truncate text-sm font-medium text-foreground">
                          {user?.email}
                        </span>
                        {user?.emailVerified && (
                          <Badge variant="secondary" className="shrink-0 text-[11px]">
                            Đã xác minh
                          </Badge>
                        )}
                      </div>
                    </div>

                    {/* Phone */}
                    <div className="space-y-1.5">
                      <Label htmlFor="profile-phone" className="inline-flex items-center gap-1.5">
                        <Phone className="size-3.5 text-primary" aria-hidden="true" />
                        Số điện thoại
                      </Label>
                      {isEditing ? (
                        <>
                          <Input
                            id="profile-phone"
                            disabled={isSubmitting}
                            maxLength={20}
                            {...register('phone')}
                            placeholder="Nhập số điện thoại (tùy chọn)"
                          />
                          {errors.phone && (
                            <p role="alert" className="text-xs text-destructive">
                              {errors.phone.message}
                            </p>
                          )}
                        </>
                      ) : (
                        <div className="rounded-lg border border-border/70 bg-muted/40 px-3.5 py-2.5 text-sm font-medium text-foreground">
                          {user?.phone || 'Chưa cập nhật'}
                        </div>
                      )}
                    </div>

                    {/* Roles */}
                    <div className="space-y-1.5">
                      <Label className="inline-flex items-center gap-1.5">
                        <Shield className="size-3.5 text-primary" aria-hidden="true" />
                        Vai trò
                      </Label>
                      <div className="flex flex-wrap gap-2 pt-0.5">
                        {roles.map((role) => (
                          <span
                            key={role}
                            className="inline-flex items-center rounded-md border border-blue-200/80 bg-secondary px-2.5 py-1 text-xs font-semibold text-secondary-foreground"
                          >
                            {ROLE_LABELS[role] || role}
                          </span>
                        ))}
                      </div>
                    </div>

                    {isEditing && (
                      <div className="flex flex-wrap items-center gap-2.5 border-t border-border/60 pt-4">
                        <Button
                          type="submit"
                          disabled={isSubmitting}
                          className="cursor-pointer"
                        >
                          {isSubmitting && (
                            <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                          )}
                          Lưu thay đổi
                        </Button>
                        <Button
                          type="button"
                          variant="outline"
                          disabled={isSubmitting}
                          onClick={handleCancelEdit}
                          className="cursor-pointer"
                        >
                          Hủy
                        </Button>
                      </div>
                    )}
                  </form>

                  {/* Avatar Section */}
                  <div className="order-1 flex flex-col items-center justify-start gap-4 border-b border-border/60 pb-6 md:order-2 md:col-span-4 md:border-b-0 md:border-l md:pb-0 md:pl-6">
                    <input
                      ref={avatarInputRef}
                      id={avatarInputId}
                      type="file"
                      accept={getDefaultAcceptForPurpose('USER_AVATAR')}
                      onChange={handleSelectAvatarFile}
                      className="sr-only"
                    />

                    <div className="relative">
                      {user?.avatarUrl ? (
                        <img
                          src={user.avatarUrl}
                          alt={user.fullName || 'Ảnh đại diện'}
                          className="size-28 rounded-full border-2 border-border bg-muted object-cover shadow-sm"
                        />
                      ) : (
                        <span className="flex size-28 items-center justify-center rounded-full border-2 border-blue-200 bg-secondary text-primary shadow-sm">
                          <UserIcon className="size-12" aria-hidden="true" />
                        </span>
                      )}
                    </div>

                    <div className="flex flex-col items-center gap-2 text-center">
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={() => avatarInputRef.current?.click()}
                        className="cursor-pointer"
                      >
                        <Camera className="size-4" aria-hidden="true" />
                        Chọn ảnh
                      </Button>
                      <p className="text-[11px] leading-relaxed text-muted-foreground">
                        Định dạng: JPG, PNG, WebP
                        <br />
                        Dung lượng tối đa 5 MB
                      </p>
                    </div>

                    {avatarFileError && (
                      <Alert variant="destructive" className="text-left">
                        <AlertCircle className="size-4" aria-hidden="true" />
                        <AlertDescription className="text-xs">{avatarFileError}</AlertDescription>
                      </Alert>
                    )}
                  </div>
                </div>
              </CardContent>
            </Card>
              </>
            )}

            {(isCustomer || isSeller || isAdmin) && (
              <Card className="border-border/80 shadow-sm">
                <CardHeader className="pb-3">
                  <CardTitle className="text-base">Truy cập nhanh Store & Seller</CardTitle>
                  <CardDescription>
                    Chức năng khả dụng theo vai trò tài khoản của bạn.
                  </CardDescription>
                </CardHeader>
                <CardContent className="flex flex-wrap gap-3">
                  {isCustomer && (
                    <Button asChild variant="outline">
                      <Link to="/seller-application">
                        <UserCheck className="size-4 text-primary" aria-hidden="true" />
                        Đăng ký bán hàng
                      </Link>
                    </Button>
                  )}
                  {isSeller && (
                    <Button asChild>
                      <Link to="/seller/store">
                        <Store className="size-4" aria-hidden="true" />
                        Quản lý cửa hàng
                      </Link>
                    </Button>
                  )}
                  {isAdmin && (
                    <Button asChild variant="outline">
                      <Link to="/admin/seller-applications">
                        <ClipboardCheck className="size-4 text-primary" aria-hidden="true" />
                        Duyệt hồ sơ Seller
                      </Link>
                    </Button>
                  )}
                </CardContent>
              </Card>
            )}
          </div>
        </div>
      </div>

      <AvatarCropDialog
        open={Boolean(cropFile)}
        file={cropFile}
        onSuccess={handleAvatarSuccess}
        onClose={() => setCropFile(null)}
      />
    </AppShell>
  )
}

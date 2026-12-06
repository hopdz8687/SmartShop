import { useEffect, useRef, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Camera, CheckCircle2, Loader2, User, X } from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { AvatarCropDialog } from '@/features/auth/components/AvatarCropDialog'
import { getDefaultAcceptForPurpose, validateMediaFile } from '@/features/media/utils/mediaValidation'
import { profileKeys, useUpdateSocialProfileMutation } from '@/features/profile/hooks/useProfile'
import { editProfileSchema } from '@/features/profile/schemas/profileSchemas'
import { useAuth } from '@/hooks/useAuth'

function getInitials(name) {
  if (!name) return 'S'
  const parts = name.trim().split(/\s+/)
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

export function EditProfileDialog({ open, profile, onClose }) {
  if (!open || !profile?.isOwnProfile) {
    return null
  }

  return (
    <EditProfileDialogBody
      key={profile.id}
      profile={profile}
      onClose={onClose}
    />
  )
}

function EditProfileDialogBody({ profile, onClose }) {
  const queryClient = useQueryClient()
  const { updateCurrentUser } = useAuth()
  const updateMutation = useUpdateSocialProfileMutation(profile.id)

  const fileInputRef = useRef(null)
  const isPendingRef = useRef(false)
  const hasCropFileRef = useRef(false)
  const onCloseRef = useRef(onClose)

  const [cropFile, setCropFile] = useState(null)
  const [avatarError, setAvatarError] = useState(null)
  const [avatarSuccess, setAvatarSuccess] = useState(null)
  const [serverError, setServerError] = useState(null)
  const [avatarLoadFailed, setAvatarLoadFailed] = useState(false)

  useEffect(() => {
    isPendingRef.current = updateMutation.isPending
  }, [updateMutation.isPending])

  useEffect(() => {
    hasCropFileRef.current = Boolean(cropFile)
  }, [cropFile])

  useEffect(() => {
    onCloseRef.current = onClose
  }, [onClose])

  const {
    register,
    handleSubmit,
    setError,
    control,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(editProfileSchema),
    defaultValues: {
      fullName: profile.fullName || '',
      username: profile.username || '',
      bio: profile.bio || '',
    },
  })

  const bioValue = useWatch({ control, name: 'bio', defaultValue: '' }) || ''

  useEffect(() => {
    const prevOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'

    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isPendingRef.current && !hasCropFileRef.current) {
        onCloseRef.current?.()
      }
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.body.style.overflow = prevOverflow
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [])

  const trimmedAvatar = profile.avatarUrl?.trim()
  const showAvatarImage = Boolean(trimmedAvatar) && !avatarLoadFailed

  const handleSelectAvatarFile = (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return

    setAvatarError(null)
    setAvatarSuccess(null)
    const check = validateMediaFile(file, 'USER_AVATAR')
    if (!check.valid) {
      setAvatarError(check.message)
      return
    }
    setCropFile(file)
  }

  const handleAvatarSuccess = (updatedUser) => {
    if (updatedUser) {
      updateCurrentUser(updatedUser)
      queryClient.setQueryData(profileKeys.detail(profile.id), (prev) =>
        prev
          ? {
              ...prev,
              avatarUrl: updatedUser.avatarUrl,
              fullName: updatedUser.fullName ?? prev.fullName,
              username: updatedUser.username ?? prev.username,
              bio: updatedUser.bio ?? prev.bio,
            }
          : prev,
      )
    }
    queryClient.invalidateQueries({ queryKey: profileKeys.detail(profile.id) })
    setCropFile(null)
    setAvatarLoadFailed(false)
    setAvatarError(null)
    setAvatarSuccess('Cập nhật ảnh đại diện thành công.')
  }

  const onSubmit = async (values) => {
    if (updateMutation.isPending) return
    setServerError(null)
    try {
      await updateMutation.mutateAsync({
        fullName: values.fullName.trim(),
        username: values.username.trim().toLowerCase(),
        bio: values.bio?.trim() || '',
      })
      onClose?.()
    } catch (err) {
      if (err?.errorCode === 'USERNAME_ALREADY_TAKEN') {
        setError('username', {
          type: 'server',
          message: 'Username này đã được tài khoản khác sử dụng.',
        })
        return
      }
      if (err?.errorCode === 'INVALID_USERNAME') {
        setError('username', {
          type: 'server',
          message:
            err?.message ||
            'Username không hợp lệ (3–30 ký tự gồm chữ thường a-z, số 0-9, dấu chấm và gạch dưới).',
        })
        return
      }
      if (err?.errorCode === 'INVALID_FULL_NAME') {
        setError('fullName', {
          type: 'server',
          message: err?.message || 'Tên hiển thị không hợp lệ.',
        })
        return
      }
      if (err?.errorCode === 'INVALID_BIO') {
        setError('bio', {
          type: 'server',
          message: err?.message || 'Tiểu sử tối đa 500 ký tự.',
        })
        return
      }
      if (err?.fieldErrors) {
        let mapped = false
        for (const [field, msg] of Object.entries(err.fieldErrors)) {
          if (field === 'fullName' || field === 'username' || field === 'bio') {
            setError(field, { type: 'server', message: msg })
            mapped = true
          }
        }
        if (mapped) return
      }
      setServerError(err?.message || 'Không thể cập nhật hồ sơ. Vui lòng thử lại.')
    }
  }

  const handleClose = () => {
    if (updateMutation.isPending) return
    onClose?.()
  }

  return (
    <>
      <div
        className="fixed inset-0 z-50 flex items-end justify-center bg-slate-900/50 p-0 backdrop-blur-[1px] sm:items-center sm:p-4"
        onClick={handleClose}
      >
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="edit-profile-dialog-title"
          onClick={(e) => e.stopPropagation()}
          className="flex max-h-[92dvh] w-full flex-col overflow-hidden rounded-t-2xl bg-white shadow-2xl sm:max-w-lg sm:rounded-2xl"
        >
          <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3.5 sm:px-6">
            <h2
              id="edit-profile-dialog-title"
              className="text-base font-bold text-slate-900 sm:text-lg"
            >
              Chỉnh sửa hồ sơ
            </h2>
            <button
              type="button"
              onClick={handleClose}
              disabled={updateMutation.isPending}
              aria-label="Đóng"
              className="flex size-8 cursor-pointer items-center justify-center rounded-full text-slate-500 hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500 disabled:opacity-50"
            >
              <X className="size-4" aria-hidden="true" />
            </button>
          </div>

          <form
            onSubmit={handleSubmit(onSubmit)}
            className="flex flex-1 flex-col overflow-y-auto"
          >
            <div className="space-y-4 p-4 sm:p-6">
              {/* Avatar Row */}
              <div className="flex items-center gap-4 rounded-xl border border-slate-200/80 bg-slate-50/70 p-3.5">
                <div className="size-16 shrink-0 overflow-hidden rounded-full border border-blue-100 bg-blue-50">
                  {showAvatarImage ? (
                    <img
                      src={trimmedAvatar}
                      alt={profile.fullName || 'Ảnh đại diện'}
                      onError={() => setAvatarLoadFailed(true)}
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <span className="flex h-full w-full items-center justify-center text-lg font-bold text-blue-600">
                      {profile.fullName ? (
                        getInitials(profile.fullName)
                      ) : (
                        <User className="size-6" aria-hidden="true" />
                      )}
                    </span>
                  )}
                </div>

                <div className="min-w-0 flex-1 space-y-1.5">
                  <p className="truncate text-sm font-semibold text-slate-900">
                    Ảnh đại diện
                  </p>
                  <input
                    ref={fileInputRef}
                    type="file"
                    accept={getDefaultAcceptForPurpose('USER_AVATAR')}
                    onChange={handleSelectAvatarFile}
                    className="hidden"
                  />
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={updateMutation.isPending}
                    onClick={() => fileInputRef.current?.click()}
                    className="h-8 cursor-pointer gap-1.5 rounded-lg bg-white text-xs"
                  >
                    <Camera className="size-3.5 text-blue-600" aria-hidden="true" />
                    Đổi ảnh đại diện
                  </Button>
                </div>
              </div>

              {avatarError && (
                <Alert variant="destructive" className="border-red-200 bg-red-50 py-2.5 text-red-800">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription className="text-xs text-current/90">
                    {avatarError}
                  </AlertDescription>
                </Alert>
              )}

              {avatarSuccess && (
                <Alert className="border-emerald-200 bg-emerald-50 py-2.5 text-emerald-800">
                  <CheckCircle2 className="size-4 text-emerald-600" aria-hidden="true" />
                  <AlertDescription className="text-xs text-current/90">
                    {avatarSuccess}
                  </AlertDescription>
                </Alert>
              )}

              {serverError && (
                <Alert variant="destructive" className="border-red-200 bg-red-50 py-2.5 text-red-800">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription className="text-xs text-current/90">
                    {serverError}
                  </AlertDescription>
                </Alert>
              )}

              {/* Full Name */}
              <div className="space-y-1.5">
                <Label htmlFor="edit-profile-fullname">Tên hiển thị</Label>
                <Input
                  id="edit-profile-fullname"
                  maxLength={150}
                  disabled={updateMutation.isPending}
                  aria-invalid={Boolean(errors.fullName)}
                  {...register('fullName')}
                />
                {errors.fullName && (
                  <p className="text-xs text-destructive">{errors.fullName.message}</p>
                )}
              </div>

              {/* Username */}
              <div className="space-y-1.5">
                <Label htmlFor="edit-profile-username">Username</Label>
                <div className="relative">
                  <span className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-sm font-medium text-slate-400">
                    @
                  </span>
                  <Input
                    id="edit-profile-username"
                    maxLength={30}
                    disabled={updateMutation.isPending}
                    aria-invalid={Boolean(errors.username)}
                    className="pl-7"
                    {...register('username')}
                  />
                </div>
                {errors.username ? (
                  <p className="text-xs text-destructive">{errors.username.message}</p>
                ) : (
                  <p className="text-[11px] text-slate-500">
                    3–30 ký tự gồm chữ thường (a-z), số (0-9), dấu chấm (.) và gạch dưới (_).
                  </p>
                )}
              </div>

              {/* Bio */}
              <div className="space-y-1.5">
                <div className="flex items-center justify-between">
                  <Label htmlFor="edit-profile-bio">Tiểu sử (Bio)</Label>
                  <span className="text-[11px] text-slate-400 tabular-nums">
                    {bioValue.length}/500
                  </span>
                </div>
                <textarea
                  id="edit-profile-bio"
                  rows={3}
                  maxLength={500}
                  disabled={updateMutation.isPending}
                  placeholder="Giới thiệu ngắn về bạn..."
                  aria-invalid={Boolean(errors.bio)}
                  className="w-full resize-none rounded-lg border border-input bg-background px-3 py-2 text-sm shadow-2xs transition-[color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-60"
                  {...register('bio')}
                />
                {errors.bio && (
                  <p className="text-xs text-destructive">{errors.bio.message}</p>
                )}
              </div>
            </div>

            <div className="flex items-center justify-end gap-2.5 border-t border-slate-100 bg-slate-50/50 px-4 py-3 sm:px-6">
              <Button
                type="button"
                variant="outline"
                disabled={updateMutation.isPending}
                onClick={handleClose}
                className="cursor-pointer rounded-xl"
              >
                Hủy
              </Button>
              <Button
                type="submit"
                disabled={updateMutation.isPending}
                className="cursor-pointer rounded-xl bg-blue-600 font-semibold text-white hover:bg-blue-700"
              >
                {updateMutation.isPending && (
                  <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                )}
                Lưu thay đổi
              </Button>
            </div>
          </form>
        </div>
      </div>

      <AvatarCropDialog
        open={Boolean(cropFile)}
        file={cropFile}
        onSuccess={handleAvatarSuccess}
        onClose={() => setCropFile(null)}
      />
    </>
  )
}

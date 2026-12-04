import { AppShell } from '@/components/layout/AppShell'

function SocialPlaceholderView({ title, description }) {
  return (
    <AppShell>
      <div className="mx-auto max-w-3xl py-8">
        <div className="rounded-xl border border-border bg-card p-6 text-card-foreground shadow-sm">
          <h1 className="text-xl font-semibold">{title}</h1>
          <p className="mt-2 text-sm text-muted-foreground">{description}</p>
        </div>
      </div>
    </AppShell>
  )
}

export function SocialFeedPage() {
  return (
    <SocialPlaceholderView
      title="Bảng tin SmartShop"
      description="Giao diện Social Feed đang được triển khai ở giai đoạn tiếp theo."
    />
  )
}

export function SocialPostDetailPage() {
  return (
    <SocialPlaceholderView
      title="Chi tiết bài viết"
      description="Giao diện chi tiết bài viết Social Feed đang được triển khai ở giai đoạn tiếp theo."
    />
  )
}

export function MySocialPostsPage() {
  return (
    <SocialPlaceholderView
      title="Bài viết của tôi"
      description="Giao diện quản lý bài viết cá nhân đang được triển khai ở giai đoạn tiếp theo."
    />
  )
}

export function SocialPostFormPage() {
  return (
    <SocialPlaceholderView
      title="Đăng / Chỉnh sửa bài viết"
      description="Giao diện tạo và chỉnh sửa bài viết đang được triển khai ở giai đoạn tiếp theo."
    />
  )
}

export function AdminSocialModerationPage() {
  return (
    <SocialPlaceholderView
      title="Kiểm duyệt Social Feed"
      description="Giao diện quản trị báo cáo và kiểm duyệt Social Feed đang được triển khai ở giai đoạn tiếp theo."
    />
  )
}

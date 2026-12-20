import {
  Banknote,
  Clapperboard,
  ClipboardCheck,
  FileText,
  Film,
  FolderTree,
  HardDrive,
  MapPin,
  MessageSquare,
  Newspaper,
  Package,
  Plus,
  ReceiptText,
  RotateCcw,
  Scale,
  ShieldAlert,
  ShoppingBag,
  ShoppingCart,
  Sparkles,
  SquarePen,
  Star,
  Store,
  Ticket,
  Truck,
  User as UserIcon,
  UserCheck,
  Users,
} from 'lucide-react'

export function buildNavigationGroups({ isAuthenticated, isCustomer, isSeller, isAdmin }) {
  const groups = [
    {
      id: 'explore',
      label: 'Khám phá',
      items: [
        { to: '/products', label: 'Sản phẩm', icon: ShoppingBag },
        { to: '/feed', label: 'Bảng tin', icon: Newspaper },
        ...(isCustomer || isSeller || isAdmin
          ? [
              { to: '/feed/me', label: 'Bài viết của tôi', icon: FileText },
              { to: '/feed/create', label: 'Đăng bài viết', icon: SquarePen },
            ]
          : []),
        { to: '/videos', label: 'Video', icon: Clapperboard },
        ...(isCustomer || isSeller
          ? [
              { to: '/videos/me', label: 'Video của tôi', icon: Film },
              { to: '/videos/create', label: 'Đăng video', icon: Plus },
            ]
          : []),
        ...(isCustomer
          ? [{ to: '/ai-assistant', label: 'Trợ lý AI', icon: Sparkles }]
          : []),
      ],
    },
  ]

  if (isCustomer || isSeller || isAdmin) {
    groups.push({
      id: 'communication',
      label: 'Liên lạc',
      items: [{ to: '/messages', label: 'Tin nhắn', icon: MessageSquare }],
    })
  }

  if (isCustomer) {
    groups.push({
      id: 'customer',
      label: 'Mua sắm',
      items: [
        { to: '/cart', label: 'Giỏ hàng', icon: ShoppingCart },
        { to: '/orders', label: 'Đơn mua', icon: ReceiptText },
        { to: '/addresses', label: 'Sổ địa chỉ', icon: MapPin },
        { to: '/returns', label: 'Trả hàng', icon: RotateCcw },
        { to: '/seller-application', label: 'Đăng ký bán hàng', icon: UserCheck },
      ],
    })
  }

  if (isSeller) {
    groups.push({
      id: 'seller',
      label: 'Kênh người bán',
      items: [
        { to: '/seller/store', label: 'Cửa hàng', icon: Store },
        { to: '/seller/products', label: 'Quản lý sản phẩm', icon: Package },
        { to: '/seller/orders', label: 'Đơn hàng', icon: ClipboardCheck },
        { to: '/seller/vouchers', label: 'Voucher', icon: Ticket },
        { to: '/seller/reviews', label: 'Đánh giá', icon: Star },
        { to: '/seller/returns', label: 'Đổi trả', icon: RotateCcw },
      ],
    })
  }

  if (isAdmin) {
    groups.push({
      id: 'admin',
      label: 'Quản trị',
      items: [
        { to: '/admin/users', label: 'Tài khoản', icon: Users },
        { to: '/admin/categories', label: 'Danh mục', icon: FolderTree },
        { to: '/admin/products', label: 'Quản lý Sản phẩm', icon: Package },
        { to: '/admin/seller-applications', label: 'Duyệt Seller', icon: ClipboardCheck },
        { to: '/admin/shipments', label: 'Giao hàng', icon: Truck },
        { to: '/admin/payments', label: 'Thu COD', icon: Banknote, end: true },
        { to: '/admin/payments/reconciliation', label: 'Đối soát VNPay', icon: Scale },
        { to: '/admin/vouchers', label: 'Voucher', icon: Ticket },
        { to: '/admin/returns', label: 'Đổi trả', icon: RotateCcw },
        { to: '/admin/reviews', label: 'Kiểm duyệt đánh giá', icon: ShieldAlert },
        { to: '/admin/social', label: 'Kiểm duyệt Social', icon: ShieldAlert },
        { to: '/admin/videos', label: 'Quản lý Video', icon: Clapperboard },
        { to: '/admin/media-storage', label: 'Quản lý Media', icon: HardDrive },
      ],
    })
  }

  if (isAuthenticated) {
    groups.push({
      id: 'account',
      label: 'Tài khoản',
      items: [{ to: '/account', label: 'Tài khoản', icon: UserIcon }],
    })
  }

  return groups
}

export function buildDesktopPrimaryItems({ isCustomer, isSeller, isAdmin }) {
  const items = [{ to: '/products', label: 'Sản phẩm', icon: ShoppingBag }]

  if (isCustomer) {
    items.push({ to: '/ai-assistant', label: 'Trợ lý AI', icon: Sparkles })
  }

  items.push({ to: '/videos', label: 'Video', icon: Clapperboard })

  if (isCustomer || isSeller || isAdmin) {
    items.push({ to: '/messages', label: 'Tin nhắn', icon: MessageSquare })
  }

  return items
}

export function buildDesktopMoreGroups({ isAuthenticated, isCustomer, isSeller, isAdmin }) {
  const allGroups = buildNavigationGroups({ isAuthenticated, isCustomer, isSeller, isAdmin })
  const primaryPaths = new Set(buildDesktopPrimaryItems({ isCustomer, isSeller, isAdmin }).map((item) => item.to))
  const excludedPaths = new Set([...primaryPaths, '/account', '/cart'])

  const desktopOrder = ['customer', 'seller', 'explore', 'admin']
  const byId = new Map(
    allGroups.map((group) => [
      group.id,
      {
        ...group,
        items: group.items.filter((item) => !excludedPaths.has(item.to)),
      },
    ]),
  )

  return desktopOrder
    .map((id) => byId.get(id))
    .filter((group) => group && group.items.length > 0)
}

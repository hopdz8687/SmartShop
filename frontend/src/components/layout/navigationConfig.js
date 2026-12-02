import {
  Banknote,
  Clapperboard,
  ClipboardCheck,
  Film,
  FolderTree,
  MapPin,
  MessageSquare,
  Package,
  Plus,
  ReceiptText,
  RotateCcw,
  Scale,
  ShieldAlert,
  ShoppingBag,
  Sparkles,
  Star,
  Store,
  Ticket,
  Truck,
  User as UserIcon,
  UserCheck,
} from 'lucide-react'

export function buildNavigationGroups({ isAuthenticated, isCustomer, isSeller, isAdmin }) {
  const groups = [
    {
      id: 'explore',
      label: 'Khám phá',
      items: [
        { to: '/products', label: 'Sản phẩm', icon: ShoppingBag },
        { to: '/videos', label: 'Video', icon: Clapperboard },
        ...(isCustomer || isSeller
          ? [
              { to: '/videos/me', label: 'Video của tôi', icon: Film },
              { to: '/videos/create', label: 'Đăng video', icon: Plus },
            ]
          : []),
      ],
    },
  ]

  if (isCustomer) {
    groups.push({
      id: 'customer',
      label: 'Mua sắm',
      items: [
        { to: '/orders', label: 'Đơn mua', icon: ReceiptText },
        { to: '/ai-assistant', label: 'Trợ lý AI', icon: Sparkles },
        { to: '/returns', label: 'Trả hàng', icon: RotateCcw },
        { to: '/addresses', label: 'Sổ địa chỉ', icon: MapPin },
        { to: '/seller-application', label: 'Đăng ký bán hàng', icon: UserCheck },
      ],
    })
  }

  if (isSeller) {
    groups.push({
      id: 'seller',
      label: 'Kênh người bán',
      items: [
        { to: '/seller/orders', label: 'Đơn hàng', icon: ClipboardCheck },
        { to: '/seller/returns', label: 'Đổi trả', icon: RotateCcw },
        { to: '/seller/products', label: 'QL Sản phẩm', icon: Package },
        { to: '/seller/vouchers', label: 'Voucher', icon: Ticket },
        { to: '/seller/reviews', label: 'Đánh giá', icon: Star },
        { to: '/seller/store', label: 'Cửa hàng', icon: Store },
      ],
    })
  }

  if (isCustomer || isSeller) {
    groups.push({
      id: 'communication',
      label: 'Liên lạc',
      items: [{ to: '/messages', label: 'Tin nhắn', icon: MessageSquare }],
    })
  }

  if (isAdmin) {
    groups.push({
      id: 'admin',
      label: 'Quản trị',
      items: [
        { to: '/admin/categories', label: 'Danh mục', icon: FolderTree },
        { to: '/admin/seller-applications', label: 'Duyệt Seller', icon: ClipboardCheck },
        { to: '/admin/shipments', label: 'Giao hàng', icon: Truck },
        { to: '/admin/payments', label: 'Thu COD', icon: Banknote, end: true },
        { to: '/admin/payments/reconciliation', label: 'Đối soát VNPay', icon: Scale },
        { to: '/admin/vouchers', label: 'Voucher', icon: Ticket },
        { to: '/admin/returns', label: 'Đổi trả', icon: RotateCcw },
        { to: '/admin/reviews', label: 'Kiểm duyệt đánh giá', icon: ShieldAlert },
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
  const items = [
    { to: '/products', label: 'Sản phẩm', icon: ShoppingBag },
    { to: '/videos', label: 'Video', icon: Clapperboard },
  ]

  if (isCustomer) {
    items.push(
      { to: '/orders', label: 'Đơn mua', icon: ReceiptText },
      { to: '/ai-assistant', label: 'Trợ lý AI', icon: Sparkles },
    )
  } else if (isSeller) {
    items.push(
      { to: '/seller/orders', label: 'Đơn hàng', icon: ClipboardCheck },
      { to: '/seller/products', label: 'QL Sản phẩm', icon: Package },
    )
  } else if (isAdmin) {
    items.push(
      { to: '/admin/categories', label: 'Danh mục', icon: FolderTree },
      { to: '/admin/payments', label: 'Thu COD', icon: Banknote, end: true },
    )
  }

  return items
}

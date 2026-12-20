import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AccountPage } from '@/features/auth/pages/AccountPage'
import { ConfirmEmailChangePage } from '@/features/auth/pages/ConfirmEmailChangePage'
import { ForgotPasswordPage } from '@/features/auth/pages/ForgotPasswordPage'
import { LoginPage } from '@/features/auth/pages/LoginPage'
import { GoogleCallbackPage } from '@/features/auth/pages/GoogleCallbackPage'
import { RegisterPage } from '@/features/auth/pages/RegisterPage'
import { ResetPasswordPage } from '@/features/auth/pages/ResetPasswordPage'
import { VerifyEmailPage } from '@/features/auth/pages/VerifyEmailPage'
import { AddressesPage } from '@/features/address/pages/AddressesPage'
import { AiAssistantPage } from '@/features/ai/pages/AiAssistantPage'
import { MessagesPage } from '@/features/chat/pages/MessagesPage'
import { ProfilePage } from '@/features/profile/pages/ProfilePage'
import { CartPage } from '@/features/cart/pages/CartPage'
import { AdminCategoriesPage } from '@/features/catalog/pages/AdminCategoriesPage'
import { AdminProductsPage } from '@/features/catalog/pages/AdminProductsPage'
import { ProductDetailPage } from '@/features/catalog/pages/ProductDetailPage'
import { ProductsPage } from '@/features/catalog/pages/ProductsPage'
import { SellerProductFormPage } from '@/features/catalog/pages/SellerProductFormPage'
import { SellerProductsPage } from '@/features/catalog/pages/SellerProductsPage'
import { CheckoutPage } from '@/features/order/pages/CheckoutPage'
import { AdminCodPaymentsPage } from '@/features/order/pages/AdminCodPaymentsPage'
import { AdminShipmentsPage } from '@/features/order/pages/AdminShipmentsPage'
import { OrderDetailPage } from '@/features/order/pages/OrderDetailPage'
import { OrdersPage } from '@/features/order/pages/OrdersPage'
import { SellerOrderDetailPage } from '@/features/order/pages/SellerOrderDetailPage'
import { SellerOrdersPage } from '@/features/order/pages/SellerOrdersPage'
import { AdminSellerApplicationsPage } from '@/features/store/pages/AdminSellerApplicationsPage'
import { SellerApplicationPage } from '@/features/store/pages/SellerApplicationPage'
import { SellerStorePage } from '@/features/store/pages/SellerStorePage'
import { StoreDetailPage } from '@/features/store/pages/StoreDetailPage'
import { SellerReviewsPage } from '@/features/review/pages/SellerReviewsPage'
import { AdminReviewModerationPage } from '@/features/review/pages/AdminReviewModerationPage'
import { VideoFeedPage } from '@/features/video/pages/VideoFeedPage'
import { VideoDetailPage } from '@/features/video/pages/VideoDetailPage'
import { MyVideosPage } from '@/features/video/pages/MyVideosPage'
import { VideoCreatePage } from '@/features/video/pages/VideoCreatePage'
import { AdminVideosPage } from '@/features/video/pages/AdminVideosPage'
import { SocialFeedPage } from '@/features/social/pages/SocialFeedPage'
import { SocialPostDetailPage } from '@/features/social/pages/SocialPostDetailPage'
import { MySocialPostsPage } from '@/features/social/pages/MySocialPostsPage'
import { SocialPostFormPage } from '@/features/social/pages/SocialPostFormPage'
import { AdminSocialModerationPage } from '@/features/social/pages/AdminSocialModerationPage'
import { SellerVouchersPage } from '@/features/voucher/pages/SellerVouchersPage'
import { AdminVouchersPage } from '@/features/voucher/pages/AdminVouchersPage'
import { CustomerReturnsPage } from '@/features/returns/pages/CustomerReturnsPage'
import { CustomerReturnDetailPage } from '@/features/returns/pages/CustomerReturnDetailPage'
import { SellerReturnsPage } from '@/features/returns/pages/SellerReturnsPage'
import { SellerReturnDetailPage } from '@/features/returns/pages/SellerReturnDetailPage'
import { AdminReturnsPage } from '@/features/returns/pages/AdminReturnsPage'
import { AdminReturnDetailPage } from '@/features/returns/pages/AdminReturnDetailPage'
import { AdminReconciliationPage } from '@/features/payment/pages/AdminReconciliationPage'
import { AdminReconciliationDetailPage } from '@/features/payment/pages/AdminReconciliationDetailPage'
import { AdminUsersPage } from '@/features/admin/pages/AdminUsersPage'
import { AdminMediaStoragePage } from '@/features/admin/pages/AdminMediaStoragePage'
import { VnPayReturnPage } from '@/features/payment/pages/VnPayReturnPage'
import { ProtectedRoute } from '@/routes/ProtectedRoute'
import { PublicOnlyRoute } from '@/routes/PublicOnlyRoute'

export function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/videos" element={<VideoFeedPage />} />
        <Route path="/videos/:videoId" element={<VideoDetailPage />} />
        <Route path="/feed" element={<SocialFeedPage />} />
        <Route path="/feed/posts/:postId" element={<SocialPostDetailPage />} />
        <Route path="/products" element={<ProductsPage />} />
        <Route path="/products/:id" element={<ProductDetailPage />} />
        <Route path="/stores/:id" element={<StoreDetailPage />} />
        <Route path="/users/:userId" element={<ProfilePage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />

        <Route element={<PublicOnlyRoute />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/auth/google/callback" element={<GoogleCallbackPage />} />
          <Route path="/register" element={<RegisterPage />} />
        </Route>

        <Route element={<ProtectedRoute />}>
          <Route path="/account" element={<AccountPage />} />
          <Route path="/verify-email" element={<VerifyEmailPage />} />
          <Route path="/confirm-email-change" element={<ConfirmEmailChangePage />} />
          <Route path="/cart" element={<CartPage />} />
          <Route path="/checkout" element={<CheckoutPage />} />
        </Route>

        <Route element={<ProtectedRoute allowedRoles={['CUSTOMER', 'SELLER', 'ADMIN']} />}>
          <Route path="/messages" element={<MessagesPage />} />
          <Route path="/feed/me" element={<MySocialPostsPage />} />
          <Route path="/feed/create" element={<SocialPostFormPage />} />
          <Route path="/feed/posts/:postId/edit" element={<SocialPostFormPage />} />
        </Route>

        <Route element={<ProtectedRoute allowedRoles={['CUSTOMER', 'SELLER']} />}>
          <Route path="/videos/me" element={<MyVideosPage />} />
          <Route path="/videos/create" element={<VideoCreatePage />} />
        </Route>

        <Route element={<ProtectedRoute allowedRoles={['CUSTOMER']} />}>
          <Route path="/ai-assistant" element={<AiAssistantPage />} />
          <Route path="/orders" element={<OrdersPage />} />
          <Route path="/orders/:id" element={<OrderDetailPage />} />
          <Route path="/payment/vnpay-return" element={<VnPayReturnPage />} />
          <Route path="/returns" element={<CustomerReturnsPage />} />
          <Route path="/returns/:id" element={<CustomerReturnDetailPage />} />
          <Route path="/addresses" element={<AddressesPage />} />
          <Route path="/seller-application" element={<SellerApplicationPage />} />
        </Route>

        <Route element={<ProtectedRoute allowedRoles={['SELLER']} />}>
          <Route path="/seller/store" element={<SellerStorePage />} />
          <Route path="/seller/orders" element={<SellerOrdersPage />} />
          <Route path="/seller/orders/:id" element={<SellerOrderDetailPage />} />
          <Route path="/seller/returns" element={<SellerReturnsPage />} />
          <Route path="/seller/returns/:id" element={<SellerReturnDetailPage />} />
          <Route path="/seller/vouchers" element={<SellerVouchersPage />} />
          <Route path="/seller/reviews" element={<SellerReviewsPage />} />
          <Route path="/seller/products" element={<SellerProductsPage />} />
          <Route path="/seller/products/new" element={<SellerProductFormPage />} />
          <Route path="/seller/products/:id" element={<SellerProductFormPage />} />
        </Route>

        <Route element={<ProtectedRoute allowedRoles={['ADMIN']} />}>
          <Route path="/admin/users" element={<AdminUsersPage />} />
          <Route path="/admin/categories" element={<AdminCategoriesPage />} />
          <Route path="/admin/products" element={<AdminProductsPage />} />
          <Route path="/admin/shipments" element={<AdminShipmentsPage />} />
          <Route path="/admin/payments" element={<AdminCodPaymentsPage />} />
          <Route path="/admin/payments/reconciliation" element={<AdminReconciliationPage />} />
          <Route path="/admin/payments/transactions/:id" element={<AdminReconciliationDetailPage />} />
          <Route path="/admin/vouchers" element={<AdminVouchersPage />} />
          <Route path="/admin/returns" element={<AdminReturnsPage />} />
          <Route path="/admin/returns/:id" element={<AdminReturnDetailPage />} />
          <Route path="/admin/reviews" element={<AdminReviewModerationPage />} />
          <Route path="/admin/social" element={<AdminSocialModerationPage />} />
          <Route path="/admin/videos" element={<AdminVideosPage />} />
          <Route path="/admin/media-storage" element={<AdminMediaStoragePage />} />
          <Route
            path="/admin/seller-applications"
            element={<AdminSellerApplicationsPage />}
          />
        </Route>

        <Route path="/" element={<Navigate to="/products" replace />} />
        <Route path="*" element={<Navigate to="/products" replace />} />
      </Routes>
    </BrowserRouter>
  )
}

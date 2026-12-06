# SmartShop – Shop Module Overview & Storefront Architecture

> Tài liệu trung tâm cho module **Public Shop Storefront & Seller Store**. Mỗi task `SHOP-*` tiếp theo phải đọc tài liệu này trước khi triển khai và cập nhật trạng thái/quyết định sau khi hoàn thành.

---

## A. Tổng quan module

### 1. Mục tiêu và phạm vi
Xây dựng trải nghiệm **Public Shop Storefront** hoàn chỉnh trên SmartShop, giúp khách hàng (bao gồm cả Guest chưa đăng nhập) khi nhấn vào tên Shop hoặc nút **Xem Shop** từ sản phẩm, tin nhắn, hoặc bảng tin có thể khám phá trọn vẹn cửa hàng:
- Nhận diện thương hiệu Shop (Banner/Cover, Logo, Tên Shop, Trạng thái hoạt động, Mô tả).
- Điểm đánh giá & nhận xét riêng của Shop.
- Danh sách sản phẩm nổi bật (`soldCount` cao), sản phẩm mới nhất và bộ lọc sản phẩm trong Shop.
- Thông tin liên hệ công khai của Shop.
- Kết nối Chat trực tiếp với Shop và Theo dõi Shop (theo lộ trình).

### 2. Đối tượng sử dụng
- **Guest (chưa đăng nhập):** Xem trang Shop, xem sản phẩm của Shop, xem chi tiết sản phẩm và đánh giá công khai. Các thao tác yêu cầu danh tính (Chat, Mua hàng, Theo dõi) chuyển hướng về `/login` kèm đường dẫn quay lại.
- **Customer (đã đăng nhập):** Xem đầy đủ Storefront, Chat với Shop, Mua sản phẩm, Đánh giá Shop sau đơn hàng hợp lệ, Theo dõi Shop (SHOP-05).
- **Seller (chủ Shop):** Quản lý hồ sơ, logo, banner/cover (`STORE_COVER`), sản phẩm, phản hồi đánh giá và đơn hàng của Shop mình qua khu vực `/seller/*`.

### 3. Luồng chính
- **Khách hàng:** Danh sách/Chi tiết sản phẩm / Chat → nhấn tên Shop hoặc `"Xem Shop"` → `/stores/:id` → xem Banner, Logo, Rating, Sản phẩm nổi bật, Sản phẩm mới, Thông tin Shop, Đánh giá, hoặc nhấn `"Chat với Shop"`.
- **Người bán:** `/seller/store` → cập nhật thông tin, upload Logo (`STORE_LOGO`) và upload Banner (`STORE_COVER`) → xem trước hoặc mở `/stores/:id`.

---

## B. Existing System Inventory

### Backend & Database
- **Schema & Migrations:**
  - `backend/src/main/resources/db/migration/V1__init_schema.sql`: bảng `stores` (`id`, `user_id`, `store_name`, `slug`, `description`, `logo_url`, `contact_email`, `contact_phone`, `status`, `created_at`, `updated_at`, `deleted_at`), `products`.
  - `V6__add_media_management.sql`: `media_files`, `media_links`, `media_delete_outbox` (`MediaPurpose.STORE_LOGO`, `MediaPurpose.STORE_COVER`, `MediaEntityType.STORE`).
  - `V7__add_review_management.sql`: `store_reviews`, `review_replies`, `review_reports`.
  - `V16__add_store_cover_url.sql` *(bổ sung trong SHOP-02)*: thêm `cover_url VARCHAR(1000) NULL` vào bảng `stores`.
- **Entities & Repositories:**
  - `Store.java`, `StoreStatus.java` (`ACTIVE`, `INACTIVE`, `SUSPENDED`), `StoreRepository.java`.
  - `Product.java`, `ProductStatus.java`, `ProductRepository.java`, `OrderItemRepository.java` (`findNetDeliveredSoldCountsByProductIdIn`).
  - `StoreReview.java`, `ProductReview.java`, `StoreReviewRepository.java`.
  - `Conversation.java`, `ConversationParticipant.java`.
- **Services & Controllers:**
  - `StoreService.java`, `PublicStoreController.java` (`GET /api/v1/stores/{id}`), `SellerStoreController.java` (`GET/PUT /api/v1/seller/stores/me`, `PUT /api/v1/seller/stores/me/logo`, và `PUT /api/v1/seller/stores/me/cover` trong SHOP-02).
  - `ProductService.java`, `PublicProductController.java` (`GET /api/v1/products`, `GET /api/v1/products/search`, `GET /api/v1/products/{id}`).
  - `PublicReviewController.java` (`GET /api/v1/stores/{storeId}/reviews`, `GET /api/v1/stores/{storeId}/reviews/summary`).
  - `ConversationController.java` (`POST /api/v1/conversations`), `ChatService.java`.
  - `MediaService.java`, `MediaLinkService.java`.

### Frontend
- **Routes (`frontend/src/routes/AppRouter.jsx`):** `/stores/:id` (`StoreDetailPage`), `/products` (`ProductsPage`), `/products/:id` (`ProductDetailPage`), `/seller/store` (`SellerStorePage`), `/messages` (`MessagesPage`).
- **Store Feature (`frontend/src/features/store/`):** `storeApi.js`, `StoreDetailPage.jsx`, `SellerStorePage.jsx`, `StorePreviewCard.jsx`, `StoreStatusBadge.jsx`, `StoreLogoCropDialog.jsx`, `storeSchemas.js`, `useStore.js` *(bổ sung trong SHOP-02)*.
- **Catalog, Review, Chat, Media:** `catalogApi.js`, `ProductsPage.jsx`, `ProductDetailPage.jsx`, `publicReviewApi.js`, `usePublicReviews.js`, `ReviewSection.jsx`, `chatApi.js`, `useChat.js`, `useMediaUpload.js`, `mediaValidation.js`.

---

## C. Gap Analysis

| Chức năng | Phân loại | Ghi chú |
|---|---|---|
| Public Store API (`GET /api/v1/stores/{id}`) | `NEEDS_EXTENSION` | Cần bổ sung `coverUrl` và đồng bộ kiểm tra chủ Shop `UserStatus.ACTIVE` & `deletedAt == null`. |
| Shop Banner / Cover (`STORE_COVER`) | `NEEDS_EXTENSION` | `MediaPurpose.STORE_COVER` đã có; cần cột `cover_url`, endpoint `PUT /api/v1/seller/stores/me/cover` và UI upload trên `SellerStorePage`. |
| Guest Access (`/stores/:id`, `/products`, `/products/:id`) | `NEEDS_EXTENSION` | Backend đã `.permitAll()`; Frontend cần đưa 3 route ra khỏi `<ProtectedRoute />` và redirect Guest sang `/login` khi bấm Chat/Mua hàng. |
| Shop Home & Featured Products (`soldCount` cao) | `NEEDS_EXTENSION` | `ProductService` đã tính `soldCount`; cần thêm `sort=best_selling` trên `GET /api/v1/products/search` và lọc `p.store.deletedAt IS NULL` + `p.store.user.status = 'ACTIVE'`. |
| Shop Header, Tabs & Info UI (`StoreDetailPage`) | `NEEDS_EXTENSION` | Tái thiết kế `StoreDetailPage` theo cấu trúc Storefront, giữ tab Sản phẩm (đầy đủ filter thuộc SHOP-03) và tab Đánh giá (`ReviewSection`). |
| Shop Products Search, Filter & Card Shop Link | `EXISTING` | Đã hoàn thiện trong `SHOP-03` (`StoreProductsTab.jsx`, `ProductCard.jsx`). |
| Shop Reviews Tab Polish | `EXISTING` | `ReviewSection(targetType="STORE")` đã hoạt động; tích hợp sâu hơn ở `SHOP-04`. |
| Follow Shop | `EXISTING` | Đã hoàn thiện trong `SHOP-05` (bảng `store_followers`, `StoreFollowService`, API follow/unfollow/status/count, UI Follow trên `StoreDetailPage`). |
| Chat Shop Integration | `EXISTING` | `POST /api/v1/conversations` đã hoạt động; tối ưu UX Guest/Seller ở `SHOP-02` & `SHOP-06`. |

---

## D. Business Decisions (Chính thức từ Project Owner)

| Nội dung | Quyết định chính thức | Ngày chốt |
|---|---|---|
| **Guest access** | **ALL**: Guest được xem trang Shop (`/stores/:id`), danh sách sản phẩm (`/products`) và chi tiết sản phẩm (`/products/:id`). | 2026-12-06 |
| **Shop Banner** | Triển khai ngay trong `SHOP-02`, tái sử dụng `MediaPurpose.STORE_COVER` và `MediaLinkService`. | 2026-12-06 |
| **Thông tin liên hệ** | Công khai thông tin liên hệ của Shop (`contactEmail`, `contactPhone` trên `stores`). Không expose dữ liệu nội bộ `User`/Seller. | 2026-12-06 |
| **Sản phẩm nổi bật** | Ưu tiên sản phẩm có `soldCount` cao nhất (chỉ lấy sản phẩm `ACTIVE` của Shop/Danh mục `ACTIVE`, không tạo số liệu giả). | 2026-12-06 |

---

## E. Proposed Architecture

### 1. Quan hệ & Dữ liệu công khai
- `User (1) ── (0..1) Store (1) ── (0..N) Product`
- `Store (1) ── (0..N) StoreReview`
- `MediaEntityType.STORE` hỗ trợ tối đa 1 `STORE_LOGO` (`logoUrl`) và 1 `STORE_COVER` (`coverUrl`).
- **Quy tắc hiển thị công khai:**
  - `PublicStoreResponse` chỉ trả: `id`, `storeName`, `slug`, `description`, `logoUrl`, `coverUrl`, `contactEmail`, `contactPhone`, `status`, `createdAt`. Tuyệt đối không trả `userId`, `deletedAt`, mật khẩu, token hay dữ liệu quản trị.
  - Shop chỉ hiển thị công khai khi `store.status == ACTIVE`, `store.deletedAt == null`, `store.user.status == ACTIVE`, `store.user.deletedAt == null`.

### 2. API Inventory & Mở rộng
- `GET /api/v1/stores/{id}` *(đã có, mở rộng thêm `coverUrl` và check owner active)* — `.permitAll()`.
- `PUT /api/v1/seller/stores/me/cover` *(mở rộng trong SHOP-02)* — `hasRole('SELLER')`, nhận `{ mediaId }`, validate `STORE_COVER` + `IMAGE` + ownership, detach cover cũ qua `MediaLinkService` (đưa vào `MediaDeleteOutbox`, không xóa vật lý trực tiếp), attach cover mới và cập nhật `stores.cover_url`.
- `GET /api/v1/products/search` *(đã có, mở rộng `sort=best_selling`)* — `.permitAll()`, sắp xếp theo số lượng đã bán ròng (`OrderItem` thuộc `SellerOrderStatus.DELIVERED` và chưa `ReturnRequestStatus.REFUNDED`) giảm dần, tie-break `p.createdAt DESC, p.id DESC`.
- `GET /api/v1/stores/{storeId}/reviews` & `/summary` *(đã có)* — `.permitAll()`.
- `POST /api/v1/conversations` *(đã có)* — `CUSTOMER`, `SELLER`, `ADMIN`.
- `GET /api/v1/stores/{storeId}/followers/count` (`.permitAll()`) và `GET/POST/DELETE /api/v1/stores/{storeId}/follow*` (`hasRole('CUSTOMER')`) *(đã hoàn thiện trong SHOP-05)*.

### 3. Quyền truy cập & Guest Access
- **Frontend `AppRouter.jsx`:** `/products`, `/products/:id`, `/stores/:id` là public routes. `/cart`, `/checkout`, `/account`, `/messages`, `/seller/*`, `/admin/*` vẫn giữ trong `<ProtectedRoute />`.
- **Guest actions:** Chat, Thêm vào giỏ, Mua ngay, Báo cáo đánh giá chuyển hướng `/login` kèm `state={{ from: location }}`.

---

## F. Roadmap

| Task | Tên & Phạm vi | Trạng thái |
|---|---|---|
| **SHOP-01** | Audit Existing Shop Architecture & Plan Storefront | `COMPLETED` |
| **SHOP-02** | Public Shop Profile, Banner (`STORE_COVER`), Guest Access, Storefront Home (`soldCount`) | `REVIEWING` |
| **SHOP-03** | Shop Product Listing, Search, Filter, Sort & Product Card Shop Links | `REVIEWING` |
| **SHOP-04** | Shop Reviews & Rating Tab Polish | `PLANNED` |
| **SHOP-05** | Follow Shop (Migration `store_followers`, API & UI) | `REVIEWING` |
| **SHOP-06** | Chat Shop Integration & UX Polish | `PLANNED` |
| **SHOP-07** | Responsive, Performance & E2E Testing | `PLANNED` |

---

## G. Acceptance Criteria
- **SHOP-01:** Hoàn tất audit Backend/DB/Frontend, chốt 4 quyết định nghiệp vụ, lập roadmap.
- **SHOP-02:** Guest xem được `/stores/:id`, `/products`, `/products/:id`; `PublicStoreResponse` có `coverUrl` và không lộ dữ liệu nội bộ; Seller upload/cập nhật banner qua `STORE_COVER` đúng ownership & lifecycle `MediaLinkService`; `StoreDetailPage` hiển thị đầy đủ Header + Banner fallback + Navigation tabs + Shop Home (sản phẩm nổi bật theo `soldCount`, sản phẩm mới nhất) + empty/error states; tests/lint/build pass.
- **SHOP-03:** Tab Sản phẩm trong Shop hỗ trợ tìm kiếm, lọc danh mục/giá, sắp xếp, phân trang; Product Card click được tới Shop.
- **SHOP-04:** Tab Đánh giá hiển thị đầy đủ tổng quan sao, bộ lọc và danh sách nhận xét của Shop.
- **SHOP-05:** Khách hàng theo dõi/bỏ theo dõi Shop idempotent, đếm chính xác `followerCount`.
- **SHOP-06:** Điểm vào Chat hoạt động mượt cho Guest (redirect login), Customer (mở hội thoại) và Seller (không tự chat).
- **SHOP-07:** Kiểm thử responsive Mobile/Tablet/Desktop và E2E hoàn chỉnh.

---

## H. Decision Log & Change History

| Ngày | Hạng mục | Nội dung & Lý do |
|---|---|---|
| 2026-12-06 | SHOP-01 Audit | Hoàn tất audit kiến trúc Store, Product, Review, Chat, Follow và Frontend Router/UI. |
| 2026-12-06 | Project Owner Decisions | Chốt 4 quyết định: Guest access = ALL; triển khai Shop Banner ngay trong SHOP-02; công khai thông tin liên hệ Shop; sản phẩm nổi bật ưu tiên `soldCount` cao. |

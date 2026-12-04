# 10. Nhật ký tiến độ SmartShop

**Ngày cập nhật:** 28/11/2026

## 10.1. Trạng thái tổng quan

| Hạng mục | Trạng thái | Ghi chú |
|---|---|---|
| Phân tích mục tiêu và phạm vi MVP | Đã chốt | Multi-Vendor, COD, AI catalog |
| Quy tắc nghiệp vụ Order/Cancel/Stock | Đã chốt | Xem docs/04 và docs/12 |
| Database schema v2.1 | Đã chốt để triển khai | 24 bảng; MariaDB 10.11 import test được báo cáo thành công |
| Tài liệu AI agent | Đã bổ sung | AGENTS.md, Copilot, Antigravity rules |
| Spring Boot project | Đã khởi tạo & hoạt động | Java 21, Spring Boot, Flyway, JWT, Store/Seller, Catalog |
| Flyway migration trong repo ứng dụng | Đã có `V1__init_schema.sql` | Khớp DDL v2.1; `ddl-auto=none` |
| Entity/Repository | Đang triển khai (Task 01, 04, 05 hoàn thành) | `User`, `Role`, `UserRole`, `SellerApplication`, `Store`, `Category`, `Product`, `ProductVariant`, `ProductImage` |
| Spring Security/JWT | Đã triển khai (Task 02, 04, 05) | JJWT 0.12.6, Register/Login/Logout, `/api/v1/users/me`, RBAC |
| ReactJS Frontend | Đang triển khai (Task 03, 04, 05 hoàn thành) | Auth, Store & Seller, Category & Product (Admin/Seller/Customer) |
| AI integration | Chưa triển khai | MVP theo flow hai bước |
| Automated tests | Đang triển khai theo module | Backend: 44/44 tests PASS (`mvnw.cmd test`) |
| Docker/CI/CD/Deployment | Chưa triển khai | Để giai đoạn sau |

## 10.2. Các quyết định đã chốt
- Modular Monolith + Layered Architecture.
- Backend: Java 21, Spring Boot, Spring Data JPA/Hibernate.
- Frontend: ReactJS + Vite, Tailwind CSS, shadcn/ui, Lucide React, React Router, Axios, TanStack Query, React Hook Form + Zod.
- UI UX Pro Max là Skill hỗ trợ AI Agent, không phải dependency của website.
- Chỉ sử dụng một Agent chính theo Agent Mode truyền thống; không mặc định dùng Autopilot hoặc Multi-Agent.
- Một Seller sở hữu tối đa một Store trong MVP.
- Sản phẩm có Variant; tồn kho và giá ở cấp Variant.
- MVP dùng flat variant; attribute tables để mở rộng.
- Một checkout tạo một Order cha và một Seller Order cho mỗi Store.
- Payment COD, một Payment trên mỗi Seller Order theo schema hiện tại.
- Cart persistent; checkout theo selected `cartItemIds`.
- Snapshot địa chỉ/recipient ở Order; snapshot sản phẩm/variant/giá ở Order Item.
- Quy tắc hủy, hoàn kho, status aggregation, shipment, COD được mô tả trong docs/04.
- AI chỉ dùng catalog sản phẩm công khai; không vector DB trong MVP.
- Chat REST API trong MVP; WebSocket/STOMP để mở rộng.
- JPA `ddl-auto=none`, Flyway quản lý schema.

## 10.3. Kiểm thử database được báo cáo
Theo kết quả kiểm thử được cung cấp:
- DDL v2.1 import trên MariaDB 10.11 vào database mới, không lỗi.
- Có 24 bảng, 35 FK, 8 CHECK và 3 role.
- Đã thử CHECK tổng tiền với dữ liệu không hợp lệ bị chặn và dữ liệu hợp lệ được chấp nhận.
- `payments.payment_status` có `CANCELLED`.
- `orders.order_status` không có `PARTIALLY_CANCELLED`.
- Một seed Order tổng 888.000đ được quan sát tách thành hai Seller Order 418.000đ và 470.000đ.

Giới hạn: đây là kết quả được báo cáo từ lần chạy MariaDB 10.11, chưa phải xác nhận trực tiếp trên mọi máy XAMPP/MySQL. Seed data không chứng minh logic transaction, rollback hay chống overselling trong Backend.

## 10.4. Việc chưa làm / cần làm khi triển khai
- Đưa DDL v2.1 đã duyệt vào repository ứng dụng dưới dạng Flyway `V1__init_schema.sql` (bỏ lệnh `CREATE DATABASE`/`USE` dành cho import tay).
- Import/validate trên môi trường XAMPP thực tế.
- Viết lại hoặc rà soát Seed SQL đúng schema v2.1 nếu cần data demo.
- Chốt chi tiết actor xác nhận COD PAID trong API.
- Kiểm tra Product moderation workflow trước khi triển khai hiển thị sản phẩm.
- Hoàn thiện DTO/API errors/pagination khi code từng module.
- Kiểm thử transaction, rollback, concurrency, cancellation idempotency bằng automated tests.

## 10.5. Bước tiếp theo được chốt – chuẩn bị môi trường và triển khai

1. Kiểm tra toolchain trên máy phát triển: Java 21, Maven, Node.js/npm, Git và MySQL/MariaDB. Ghi nhận phiên bản thực tế; không cài trùng nếu đã có.
2. Khởi tạo repository và cấu trúc `backend/`, `frontend/`, `database/`, `docs/`; đặt `AGENTS.md`, `.github/copilot-instructions.md` và `.agent/rules/smartshop-project.md` ở root.
3. Khởi tạo Spring Boot với Java 21/Maven và dependencies cần thiết; cấu hình qua environment variables, không commit secrets.
4. Đưa DDL schema v2.1 đã duyệt vào `database/source/` và tạo Flyway migration phù hợp; `spring.jpa.hibernate.ddl-auto=none`.
5. Khởi tạo ReactJS + Vite; cấu hình Tailwind CSS và shadcn/ui theo hướng dẫn tương thích với phiên bản thực tế.
6. Cài các frontend dependencies đã chốt: `lucide-react`, `react-router-dom`, `axios`, `@tanstack/react-query`, `react-hook-form`, `zod`, `@hookform/resolvers`. Chỉ cài package còn thiếu; tránh cài trùng.
7. Cấu hình UI UX Pro Max Skill cho Agent được sử dụng. Antigravity và GitHub Copilot có thể cần cấu hình Skill/rules riêng. Browser/Playwright là tùy chọn; chưa cần cài MCP nếu công cụ browser có sẵn đáp ứng.
8. Smoke test frontend, backend, database, Tailwind, shadcn/ui và Git. Chỉ ghi nhận hoàn thành sau khi chạy và quan sát kết quả.
9. Phân tích nghiệp vụ và chốt API Contract/DTO trước khi tích hợp.
10. Triển khai theo hướng Frontend-first kết hợp API-first: tạo Design System và giao diện bằng Mock Data; sau đó triển khai Backend theo API Contract; cuối cùng tích hợp API và kiểm thử end-to-end.

## 10.6. Quyết định quy trình và công cụ AI đã thống nhất – 26/11/2026

- Mô hình làm việc: một Agent chính; ưu tiên Agent Mode truyền thống có người dùng giám sát và nghiệm thu.
- Không mặc định cài Multi-Agent, Autopilot, Ralph Loop hoặc nhiều plugin. Chỉ bổ sung khi có nhu cầu cụ thể, lợi ích rõ ràng và được người dùng đồng ý.
- UI UX Pro Max là Skill thiết kế UI/UX cho Agent.
- Browser tool: ưu tiên công cụ có sẵn; Playwright/MCP chỉ bổ sung khi cần kiểm thử trình duyệt tự động hoặc khả năng tích hợp còn thiếu.
- Antigravity và GitHub Copilot dùng chung source code và tài liệu dự án, nhưng cấu hình Skill/tool có thể phải thực hiện riêng theo từng môi trường.
- Không chạy hai IDE/Agent cùng lúc trên máy phát triển hiện tại; ưu tiên tiết kiệm RAM.

## 10.7. Thứ tự triển khai đã thống nhất

1. Kiểm tra và chuẩn bị môi trường/framework/dependencies/Agent instructions.
2. Smoke test các nền tảng.
3. Phân tích nghiệp vụ và API Contract.
4. Frontend Design System và giao diện với Mock Data.
5. Backend API và nghiệp vụ.
6. Tích hợp Frontend–Backend.
7. Kiểm thử, sửa lỗi, nghiệm thu và commit Git.

## 10.8. Quy tắc ghi tiến độ
Mỗi lần cập nhật phải ghi ngày, thay đổi thực tế, file/module ảnh hưởng, lệnh/test đã chạy, kết quả quan sát, vấn đề chưa xác minh và bước tiếp theo. Không đánh dấu hoàn thành chỉ vì code đã được sinh ra; phải build/test phù hợp.

---

## 10.9. Nhật ký triển khai – 28/11/2026

### Task 01 – User / Role / UserRole
- **Thay đổi thực tế**:
  - Tạo JPA Entity khớp DDL v2.1 (`V1__init_schema.sql`): `UserStatus`, `User` (`users`), `Role` (`roles`), `UserRoleId` (`@Embeddable`), `UserRole` (`user_roles` dùng `@EmbeddedId` + `@MapsId`, không thêm cột ID giả).
  - Tạo Repository: `UserRepository`, `RoleRepository`, `UserRoleRepository` (có `JOIN FETCH` tránh N+1).
  - Tạo Integration Test `UserRoleIntegrationTest` (`@Transactional(readOnly = true)`, dùng `Assumptions` kiểm tra sự tồn tại của dữ liệu, không xóa/reset `smartshop_dev`).
- **File / module ảnh hưởng**:
  - `backend/src/main/java/com/smartshop/modules/user/entity/{UserStatus,User,Role,UserRoleId,UserRole}.java`
  - `backend/src/main/java/com/smartshop/modules/user/repository/{UserRepository,RoleRepository,UserRoleRepository}.java`
  - `backend/src/test/java/com/smartshop/modules/user/UserRoleIntegrationTest.java`
- **Lệnh & kết quả kiểm thử**:
  - Chạy `mvnw.cmd clean test` tại `backend/`: **BUILD SUCCESS** — `Tests run: 4, Failures: 0, Errors: 0, Skipped: 0` (`BackendApplicationTests`: 1/1 pass; `UserRoleIntegrationTest`: 3/3 pass trên datasource `smartshop_dev`).
- **Chưa xác minh / Lưu ý**:
  - Chưa triển khai thao tác ghi (insert/update) từ Java xuống DB trong task này; mới kiểm thử đọc dữ liệu seed với `@Transactional(readOnly = true)`.
- **Bước tiếp theo**:
  - Triển khai các Entity/Repository tiếp theo hoặc lớp Auth/JWT khi có chỉ định.

### Task 02 – Authentication & JWT
- **Thay đổi thực tế**:
  - Thêm `jjwt-api`, `jjwt-impl`, `jjwt-jackson` (`0.12.6`) vào `backend/pom.xml`.
  - Triển khai `ApiResponse`, `BusinessException`/`DuplicateResourceException`/`ResourceNotFoundException` và `GlobalExceptionHandler`.
  - Triển khai `JwtProperties`, `CorsProperties`, `JwtService` (yêu cầu `JWT_SECRET` từ env >= 32 bytes, từ chối khởi động nếu thiếu/ngắn), `CustomUserDetails`, `CustomUserDetailsService`, `JwtAuthenticationFilter` (tải lại trạng thái + role từ DB trên mỗi request), `RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`, `SecurityConfig` (stateless, CORS cấu hình explicit origin).
  - Triển khai `POST /api/v1/auth/register` (chỉ cấp `CUSTOMER` từ DB, BCrypt, `@Transactional`, bắt trùng email qua pre-check và `DataIntegrityViolationException`), `POST /api/v1/auth/login`, `POST /api/v1/auth/logout` (stateless), và `GET /api/v1/users/me`.
- **File / module ảnh hưởng**:
  - `backend/pom.xml`, `backend/src/main/resources/application.properties`, `backend/src/test/resources/application.properties`
  - `backend/src/main/java/com/smartshop/common/**`
  - `backend/src/main/java/com/smartshop/security/**`
  - `backend/src/main/java/com/smartshop/modules/auth/**`
  - `backend/src/main/java/com/smartshop/modules/user/{dto/UserResponse,service/UserService,controller/UserController}.java`
  - `backend/src/test/java/com/smartshop/security/JwtServiceTest.java`, `backend/src/test/java/com/smartshop/modules/auth/AuthControllerIntegrationTest.java`
- **Lệnh & kết quả kiểm thử**:
  - Chạy `mvnw.cmd clean test` tại `backend/`: **BUILD SUCCESS** — `Tests run: 15, Failures: 0, Errors: 0, Skipped: 0` (`BackendApplicationTests`: 1/1, `AuthControllerIntegrationTest`: 6/6, `UserRoleIntegrationTest`: 3/3, `JwtServiceTest`: 5/5).
- **Chưa xác minh / Lưu ý**:
  - Logout ở MVP là stateless (Client tự xóa token; chưa có blacklist/revocation phía server).
  - Refresh token và email verification chưa triển khai (ngoài phạm vi Task 02).
- **Bước tiếp theo**:
  - Triển khai các module tiếp theo theo kế hoạch (`Address`, `SellerApplication`/`Store`, `Category`/`Product`).

### Task 03 – Frontend Authentication
- **Thay đổi thực tế**:
  - Cập nhật Design System token SmartShop trong `frontend/src/index.css` theo định hướng UI UX Pro Max (Emerald `#059669`, nền sáng, độ tương phản cao, Tailwind CSS v4).
  - Thêm các component shadcn/ui chuẩn (`input`, `label`, `card`, `alert`) và tạo `AuthLayout`, `PasswordInput`.
  - Triển khai `tokenStorage`, `apiClient` (tự động gắn Bearer JWT, xử lý 401 phân biệt lỗi phiên đăng nhập với lỗi nghiệp vụ/login), `authApi`, `authSchemas` (Zod), `AuthProvider` + `useAuth` (TanStack Query `/users/me`, stateless logout).
  - Triển khai `LoginPage`, `RegisterPage` (CUSTOMER), `AccountPage` (hỗ trợ `CUSTOMER`, `SELLER`, `ADMIN`), và `ProtectedRoute` / `PublicOnlyRoute` / `AppRouter`.
- **File / module ảnh hưởng**:
  - `frontend/src/index.css`, `frontend/src/App.jsx`
  - `frontend/src/components/ui/{input,label,card,alert}.jsx`, `frontend/src/components/layout/AuthLayout.jsx`
  - `frontend/src/lib/tokenStorage.js`, `frontend/src/services/apiClient.js`, `frontend/src/stores/{authContext,authContextObject}.{jsx,js}`, `frontend/src/hooks/useAuth.js`
  - `frontend/src/features/auth/**`, `frontend/src/routes/**`
- **Lệnh & kết quả kiểm thử**:
  - Chạy `npm run lint` (`oxlint`) và `npm run build` (`vite build`) tại `frontend/`: **PASS** (0 errors; Vite production build thành công).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt end-to-end (E2E) kết nối trực tiếp frontend với backend server đang chạy (`localhost:8080`).
- **Bước tiếp theo**:
  - Chạy backend + frontend để nghiệm thu luồng đăng ký, đăng nhập, `/account`, đăng xuất trên trình duyệt trước khi sang module tiếp theo.


### Task 04 – Store & Seller Module (Backend)

**Ngày hoàn thành:** 28/11/2026

- **Phạm vi**: Backend-only. Toàn bộ luồng đăng ký Seller, duyệt/từ chối hồ sơ, quản lý Store, và public Store API.

- **File tạo mới**:

  *Entities:*
  - `backend/.../store/entity/SellerApplicationStatus.java` — Enum: PENDING, APPROVED, REJECTED, CANCELLED
  - `backend/.../store/entity/SellerApplication.java` — Maps `seller_applications`; FK → users (applicant + reviewer)
  - `backend/.../store/entity/StoreStatus.java` — Enum: ACTIVE, INACTIVE, SUSPENDED
  - `backend/.../store/entity/Store.java` — Maps `stores`; `uk_stores_user` (1 store/seller), `uk_stores_slug`

  *Repositories:*
  - `SellerApplicationRepository.java` — Conditional JPQL updates: `approveIfPending`, `rejectIfPending`, `cancelIfPendingAndOwned`
  - `StoreRepository.java` — `findByUserId`, `existsByUserId`, `existsBySlug`, `findByIdAndStatusAndDeletedAtIsNull`

  *DTOs:*
  - `CreateSellerApplicationRequest`, `RejectSellerApplicationRequest`, `SellerApplicationResponse`
  - `UpdateStoreRequest`, `StoreResponse`, `PublicStoreResponse`

  *Services:*
  - `SellerApplicationService.java` — submit, cancel, getMyApplications, admin CRUD, approve (fully transactional), reject
  - `StoreService.java` — createStoreForApprovedSeller (slug gen + collision retry), getMyStore, updateMyStore, getPublicStore

  *Controllers:*
  - `SellerApplicationController.java` — `POST /api/v1/seller-applications`, `GET /me`, `PUT /{id}/cancel`
  - `AdminSellerApplicationController.java` — `GET/PUT /api/v1/admin/seller-applications/**`
  - `SellerStoreController.java` — `GET/PUT /api/v1/seller/stores/me`
  - `PublicStoreController.java` — `GET /api/v1/stores/{id}` (no auth)

  *Tests:*
  - `StoreAndSellerIntegrationTest.java` — 20 test cases across 8 `@Nested` groups

- **File chỉnh sửa**:
  - `SecurityConfig.java` — Thêm: `GET /api/v1/stores/{id}` → permitAll; `POST /api/v1/seller-applications` và `PUT /api/v1/seller-applications/*/cancel` → hasRole(CUSTOMER); `GET /api/v1/seller-applications/me` → authenticated

- **Lệnh & kết quả kiểm thử**:
  - `mvnw.cmd clean test` — **BUILD SUCCESS**
  - **Tests run: 39, Failures: 0, Errors: 0, Skipped: 0** (15 cũ Task 01–02 + 4 cũ Task 03 JwtServiceTest/UserRole + 20 mới Task 04)

- **Nghiệp vụ đã xác minh**:
  - Approve tạo Store + cấp SELLER role trong cùng transaction; rollback toàn bộ nếu thất bại.
  - Conditional update (approve/reject/cancel) dùng JPQL `@Modifying`; trả 409 nếu trạng thái không hợp lệ.
  - Slug được tạo từ `businessName` (normalize diacritics, lowercase, strip non-alnum), retry + UUID suffix nếu trùng.
  - `uk_stores_user` đảm bảo 1 Store/Seller; `DataIntegrityViolationException` được bắt an toàn.
  - Customer chỉ hủy hồ sơ của chính mình khi trạng thái PENDING.
  - `GET /api/v1/stores/{id}` chỉ trả Store ACTIVE + deletedAt IS NULL; không lộ userId.
  - Seller routes được bảo vệ; Customer nhận 403 khi truy cập `/api/v1/seller/**`.

- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử end-to-end trên browser kết nối backend thực.
  - `GET /api/v1/stores` (danh sách cửa hàng) chưa triển khai theo kế hoạch MVP (chỉ có `/{id}`).
  - Seller Application list của Admin (`GET /api/v1/admin/seller-applications`) trả Page; sort và filter nâng cao để mở rộng sau.

- **Bước tiếp theo**:
  - Frontend Task 04: giao diện đăng ký Seller, Admin duyệt/từ chối, Seller quản lý Store.
  - Hoặc tiếp tục backend: Category, Product, Product Variant.


### Task 04 – Frontend Store & Seller

**Ngày hoàn thành:** 28/11/2026

- **Thay đổi thực tế**:
  - Tạo `AppShell.jsx` làm layout chung với thanh điều hướng responsive theo vai trò (`CUSTOMER`, `SELLER`, `ADMIN`), tái sử dụng Design System xanh dương.
  - Khách hàng: trang `SellerApplicationPage.jsx` gửi hồ sơ đăng ký Seller, xem lịch sử và hủy hồ sơ đang chờ (`PENDING`).
  - Admin: trang `AdminSellerApplicationsPage.jsx` lọc theo trạng thái, phân trang, xem chi tiết, duyệt hoặc từ chối (kèm lý do) hồ sơ.
  - Seller: trang `SellerStorePage.jsx` xem và cập nhật thông tin cửa hàng (`storeName`, `contactEmail`, `contactPhone`, `logoUrl`, `description`).
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/components/layout/AppShell.jsx`
  - `frontend/src/features/store/api/storeApi.js`, `frontend/src/features/store/schemas/storeSchemas.js`, `frontend/src/features/store/components/StoreStatusBadge.jsx`
  - `frontend/src/features/store/pages/{SellerApplicationPage,AdminSellerApplicationsPage,SellerStorePage}.jsx`
  - `frontend/src/routes/AppRouter.jsx`, `frontend/src/features/auth/pages/AccountPage.jsx`
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors, 2 warnings).
  - `npm.cmd run build` (`vite build`): **PASS** (2.50s).

### Task 05 – Category & Product (Backend)

**Ngày hoàn thành:** 28/11/2026

- **Phạm vi**: CRUD Category (Admin), CRUD Product + Variant + Image (Seller theo Store sở hữu), Public Catalog & Search (lọc giá/sắp xếp theo Variant), Admin quản lý trạng thái Product.
- **File tạo mới / chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/common/util/SlugUtils.java`
  - `backend/.../catalog/entity/{Category,CategoryStatus,Product,ProductStatus,ProductVariant,VariantStatus,ProductImage}.java`
  - `backend/.../catalog/repository/{CategoryRepository,ProductRepository,ProductVariantRepository,ProductImageRepository}.java`
  - `backend/.../catalog/dto/*` (11 DTOs)
  - `backend/.../catalog/service/{CategoryService,ProductService}.java`
  - `backend/.../catalog/controller/{PublicCategoryController,AdminCategoryController,PublicProductController,AdminProductController,SellerProductController}.java`
  - `backend/src/main/java/com/smartshop/security/SecurityConfig.java` (mở `permitAll()` cho `GET /api/v1/categories`, `GET /api/v1/products/**`)
  - `backend/src/test/java/com/smartshop/modules/catalog/CatalogIntegrationTest.java`
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test`: **BUILD SUCCESS** — **Tests run: 44, Failures: 0, Errors: 0, Skipped: 0**.

### Task 05 – Frontend Category & Product

**Ngày hoàn thành:** 28/11/2026

- **Thay đổi thực tế**:
  - Customer: `ProductsPage.jsx` (tìm kiếm từ khóa, lọc danh mục chip `flex-wrap`, khoảng giá, sắp xếp `newest`/`price_asc`/`price_desc`, phân trang) và `ProductDetailPage.jsx` (thư viện ảnh, chọn Variant xem giá/SKU/tồn kho).
  - Admin: `AdminCategoriesPage.jsx` (tạo, sửa, phân cấp danh mục cha, ẩn danh mục).
  - Seller: `SellerProductsPage.jsx` và `SellerProductFormPage.jsx` (tạo sản phẩm kèm nhiều biến thể, sửa thông tin, thêm/sửa/ngừng bán biến thể, thêm/xóa hình ảnh).
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/features/catalog/api/catalogApi.js`, `frontend/src/features/catalog/schemas/catalogSchemas.js`, `frontend/src/features/catalog/utils/catalogFormatters.js`
  - `frontend/src/features/catalog/pages/{ProductsPage,ProductDetailPage,AdminCategoriesPage,SellerProductsPage,SellerProductFormPage}.jsx`
  - `frontend/src/components/layout/AppShell.jsx`, `frontend/src/routes/AppRouter.jsx`
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors, 3 warnings).
  - `npm.cmd run build` (`vite build`): **PASS** (1.88s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử E2E trên trình duyệt kết nối trực tiếp frontend với backend server đang chạy.
- **Bước tiếp theo**:
  - Tiếp tục Task 06: Cart & Checkout (Backend + Frontend) theo `docs/04` và `docs/07`.


### Task 06 – Cart & Checkout (Backend)

**Ngày hoàn thành:** 28/11/2026

- **Phạm vi**: Cart CRUD (`GET /api/v1/cart`, `POST /api/v1/cart/items`, `PUT /api/v1/cart/items/{id}`, `DELETE /api/v1/cart/items/{id}`) và Checkout đa cửa hàng (`POST /api/v1/orders`).
- **File tạo mới / chỉnh sửa**:
  - `backend/.../cart/entity/{Cart,CartItem}.java`, `backend/.../cart/repository/{CartRepository,CartItemRepository}.java`
  - `backend/.../cart/dto/{AddCartItemRequest,UpdateCartItemRequest,CartItemResponse,CartResponse}.java`
  - `backend/.../cart/service/CartService.java`, `backend/.../cart/controller/CartController.java`
  - `backend/.../order/entity/{Order,OrderStatus,SellerOrder,SellerOrderStatus,OrderItem,Payment,PaymentMethod,PaymentStatus}.java`
  - `backend/.../order/repository/{OrderRepository,SellerOrderRepository,OrderItemRepository,PaymentRepository}.java`
  - `backend/.../order/dto/{CheckoutRequest,OrderItemResponse,PaymentResponse,SellerOrderResponse,OrderResponse}.java`
  - `backend/.../order/service/CheckoutService.java`, `backend/.../order/controller/OrderController.java`
  - `backend/.../catalog/repository/ProductVariantRepository.java` (bổ sung atomic conditional update `decrementStockIfAvailable`)
  - `backend/src/test/java/com/smartshop/modules/order/CartAndCheckoutIntegrationTest.java`
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test`: **BUILD SUCCESS** — **Tests run: 49, Failures: 0, Errors: 0, Skipped: 0** (thêm 5 test mới cho Cart CRUD, quyền sở hữu, checkout nhiều Store + xóa đúng item được chọn, và rollback toàn bộ khi thiếu tồn kho).
- **Chưa xác minh / Lưu ý**:
  - Theo `docs/12-Decision-Log.md`, công thức phân bổ phí ship/giảm giá chưa được chốt nên MVP gán `shippingFee = 0` và `discountAmount = 0` trên cả Order cha và Seller Order con.
  - Chưa triển khai xem/hủy Order/Seller Order, Shipment và Address CRUD (ngoài phạm vi Task 06).

### Task 06 – Frontend Cart & Checkout

**Ngày hoàn thành:** 28/11/2026

- **Thay đổi thực tế**:
  - Cài đặt `framer-motion` (tương thích React 19, bọc `<MotionConfig reducedMotion="user">` tại `App.jsx`) và bổ sung `Skeleton` component theo chuẩn shadcn/ui.
  - Bổ sung badge giỏ hàng động có slot cố định (`AnimatePresence` / `motion.span`) trên `AppShell.jsx`.
  - Nâng cấp `ProductDetailPage.jsx`: thêm skeleton loading, bộ chọn số lượng theo tồn kho, nút `Thêm vào giỏ hàng`, nút `Mua ngay` và banner phản hồi mượt mà.
  - Triển khai `CartPage.jsx` (`/cart`): skeleton, empty state, nhóm sản phẩm theo từng cửa hàng (`Store`), chọn từng sản phẩm / theo cửa hàng / chọn tất cả, chỉnh số lượng, xóa item với hiệu ứng `AnimatePresence`, và summary sticky bên phải.
  - Triển khai `CheckoutPage.jsx` (`/checkout`): bước xác nhận, Focusable Error Summary theo chuẩn UI UX Pro Max, form địa chỉ người nhận (React Hook Form + Zod), hiển thị phân tách đơn theo cửa hàng & COD, màn hình đặt hàng thành công hiển thị mã Order tổng và từng Seller Order con.
- **File tạo mới / chỉnh sửa**:
  - `frontend/package.json` (`framer-motion`)
  - `frontend/src/App.jsx`, `frontend/src/components/ui/skeleton.jsx`, `frontend/src/components/layout/AppShell.jsx`, `frontend/src/routes/AppRouter.jsx`
  - `frontend/src/features/catalog/pages/ProductDetailPage.jsx`
  - `frontend/src/features/cart/{api/cartApi.js,hooks/useCart.js,pages/CartPage.jsx}`
  - `frontend/src/features/order/{api/orderApi.js,schemas/checkoutSchema.js,pages/CheckoutPage.jsx}`
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn từ Task 04/05).
  - `npm.cmd run build` (`vite build`): **PASS** (1.88s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử E2E trên trình duyệt kết nối trực tiếp với backend server đang chạy (`localhost:8080`).
- **Bước tiếp theo**:
  - Kiểm thử luồng E2E từ xem sản phẩm → thêm giỏ → checkout đa cửa hàng, sau đó triển khai Task 07 (Order History, Seller Order Management, Cancellation & Shipment/COD).

### Task 07.1 – Backend Order History

**Ngày hoàn thành:** 28/11/2026

- **Phạm vi**:
  - `GET /api/v1/orders/my`: Customer xem lịch sử đơn hàng của chính mình (phân trang, sắp xếp mới nhất).
  - `GET /api/v1/orders/{id}`: Customer xem chi tiết đơn hàng của chính mình (Order + Seller Orders + Order Items + địa chỉ snapshot + Payment COD).
- **File tạo mới / chỉnh sửa**:
  - `backend/.../order/service/OrderService.java` (batch-load `SellerOrder`, `OrderItem`, `Payment` tránh N+1; kiểm tra quyền sở hữu `403` / `404`).
  - `backend/.../order/controller/OrderController.java` (bổ sung `GET /my` và `GET /{id}`).
  - `backend/.../order/repository/{OrderRepository,SellerOrderRepository,OrderItemRepository,PaymentRepository}.java` (bổ sung các query phân trang & batch `In`).
  - `backend/src/test/java/com/smartshop/modules/order/OrderHistoryIntegrationTest.java`.
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test`: **BUILD SUCCESS** — **Tests run: 51, Failures: 0, Errors: 0, Skipped: 0** (thêm 2 test mới kiểm tra danh sách phân trang, chi tiết đầy đủ, lỗi 404 không tồn tại và 403 truy cập đơn người khác).
- **Chưa xác minh / Lưu ý**:
  - Chưa triển khai Seller Order Management, Cancellation và Shipment (thuộc các task sau của Task 07).

### Task 07.2 – Frontend Order History

**Ngày hoàn thành:** 28/11/2026

- **Thay đổi thực tế**:
  - Mở rộng `orderApi.js` với `getMyOrders` (`GET /orders/my`) và `getOrderDetail` (`GET /orders/{id}`).
  - Tạo `OrderStatusBadge.jsx` hiển thị trạng thái đơn hàng (`OrderStatus` / `SellerOrderStatus`) và thanh toán COD (`PaymentStatus`) bằng tiếng Việt với màu sắc phân biệt rõ ràng.
  - Tạo `OrdersPage.jsx` (`/orders`): danh sách đơn hàng phân trang, mã đơn, ngày đặt, tổng tiền, danh sách cửa hàng, loading skeleton, empty state, error state.
  - Tạo `OrderDetailPage.jsx` (`/orders/:id`): thông tin người nhận & địa chỉ snapshot, chi tiết từng `SellerOrder`, sản phẩm, giá, số lượng và thanh toán COD.
  - Cập nhật `AppShell.jsx` (thêm liên kết **Đơn mua** cho `CUSTOMER`), `CheckoutPage.jsx` (thêm liên kết **Xem chi tiết đơn hàng** và **Đơn mua của tôi** sau khi đặt hàng thành công) và `AppRouter.jsx` (bảo vệ `/orders` và `/orders/:id` chỉ cho `CUSTOMER`).
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/features/order/{api/orderApi.js,components/OrderStatusBadge.jsx,pages/OrdersPage.jsx,pages/OrderDetailPage.jsx,pages/CheckoutPage.jsx}`
  - `frontend/src/components/layout/AppShell.jsx`, `frontend/src/routes/AppRouter.jsx`
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn từ trước).
  - `npm.cmd run build` (`vite build`): **PASS** (1.93s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E kết nối trực tiếp với backend server đang chạy (`localhost:8080`).
- **Bước tiếp theo**:
  - Triển khai các phần tiếp theo của Task 07 (Seller Order Management, Hủy đơn hàng, Shipment & COD confirmation).

### Task 07.3 – Backend Seller Order Management

**Ngày hoàn thành:** 28/11/2026

- **Phạm vi API**:
  - `GET /api/v1/seller/orders`: Danh sách đơn của Store hiện tại (phân trang, mới nhất trước).
  - `GET /api/v1/seller/orders/{id}`: Chi tiết Seller Order (kèm snapshot địa chỉ từ Order cha, Items, Payment COD).
  - `PUT /api/v1/seller/orders/{id}/confirm`: Chuyển trạng thái có điều kiện `PENDING` → `CONFIRMED`.
  - `PUT /api/v1/seller/orders/{id}/processing`: Chuyển trạng thái có điều kiện `CONFIRMED` → `PROCESSING`.
- **File tạo mới / chỉnh sửa**:
  - [SellerOrderRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/repository/SellerOrderRepository.java) (bổ sung truy vấn theo `storeId`, `orderId` và `transitionStatusIfExpected`).
  - [SellerOrderManageResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/dto/SellerOrderManageResponse.java).
  - [OrderService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/service/OrderService.java) (bổ sung quản lý đơn Seller và hàm `recalculateParentOrderStatus` đồng bộ `orders.order_status`).
  - [SellerOrderController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/controller/SellerOrderController.java).
  - [SellerOrderIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/order/SellerOrderIntegrationTest.java).
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test`: **BUILD SUCCESS** — **Tests run: 53, Failures: 0, Errors: 0, Skipped: 0** (thêm 2 test kiểm tra danh sách/chi tiết theo Store, chuyển trạng thái `PENDING -> CONFIRMED -> PROCESSING`, đồng bộ Order tổng sang `PROCESSING`, chặn thao tác lặp/sai trạng thái `409`, chặn Store khác/Customer/Admin `403`, và `401` khi chưa đăng nhập).
- **Chưa xử lý / Lưu ý**:
  - Chưa triển khai hủy đơn (`cancel`), giao hàng (`ship`/`Shipment`) và thu tiền COD (thuộc các task tiếp theo).

### Task 07.4 – Frontend Seller Order Management

**Ngày hoàn thành:** 28/11/2026

- **Thay đổi thực tế**:
  - Bổ sung `getSellerOrders`, `getSellerOrderDetail`, `confirmSellerOrder` (`PUT /seller/orders/{id}/confirm`) và `startProcessingSellerOrder` (`PUT /seller/orders/{id}/processing`) vào `orderApi.js`.
  - Tạo `SellerOrdersPage.jsx` (`/seller/orders`): danh sách đơn hàng của Store phân trang, mới nhất trước, hiển thị mã đơn con/cha, trạng thái đơn & COD tiếng Việt, thông tin người nhận/địa chỉ, nút thao tác nhanh (`Xác nhận đơn`, `Chuẩn bị hàng`), skeleton, empty state và error state.
  - Tạo `SellerOrderDetailPage.jsx` (`/seller/orders/:id`): thanh tiến trình xử lý đơn (`PENDING → CONFIRMED → PROCESSING → SHIPPED`), danh sách sản phẩm snapshot, thông tin người nhận, tổng tiền COD và khu vực thao tác nổi bật có loading/disabled & feedback.
  - Cập nhật `AppShell.jsx` (thêm menu **Đơn hàng** cho `SELLER`) và `AppRouter.jsx` (bảo vệ `/seller/orders` và `/seller/orders/:id` cho `SELLER`).
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/features/order/{api/orderApi.js,pages/SellerOrdersPage.jsx,pages/SellerOrderDetailPage.jsx}`
  - `frontend/src/components/layout/AppShell.jsx`, `frontend/src/routes/AppRouter.jsx`
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn từ Task 04/05).
  - `npm.cmd run build` (`vite build`): **PASS** (1.92s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E kết nối trực tiếp với backend server đang chạy (`localhost:8080`).
- **Bước tiếp theo**:
  - Triển khai hủy đơn hàng (Customer & Seller cancellation + hoàn kho) và Shipment/COD.

### Task 07.5 – Backend Shipment Management

**Ngày hoàn thành:** 28/11/2026

- **Phạm vi API**:
  - `PUT /api/v1/seller/orders/{id}/ship`: Seller chuyển đơn `PROCESSING` → `SHIPPED`, tạo `Shipment` (tùy chọn `providerId`, `trackingCode`, `note`) và đồng bộ Order tổng.
  - `GET /api/v1/seller/orders/{id}/shipment`: Seller xem `Shipment` của đơn thuộc Store mình.
  - `PUT /api/v1/admin/shipments/{id}/delivered`: Admin xác nhận giao thành công, cập nhật có điều kiện `Shipment` → `DELIVERED`, `SellerOrder` → `DELIVERED` và đồng bộ Order tổng.
- **File tạo mới / chỉnh sửa**:
  - `backend/.../shipment/entity/{Shipment,ShipmentStatus,ShippingProvider,ShippingProviderStatus}.java`
  - `backend/.../shipment/repository/{ShipmentRepository,ShippingProviderRepository}.java`
  - `backend/.../shipment/dto/{ShipOrderRequest,ShipmentResponse}.java`
  - `backend/.../shipment/service/ShipmentService.java`, `backend/.../shipment/controller/AdminShipmentController.java`
  - `backend/.../order/service/OrderService.java` (bổ sung `markSellerOrderShipped`, `markSellerOrderDelivered`)
  - `backend/.../order/controller/SellerOrderController.java` (bổ sung `PUT /{id}/ship`, `GET /{id}/shipment`)
  - `backend/src/test/java/com/smartshop/modules/shipment/ShipmentIntegrationTest.java`
  - `docs/{07-API-Documentation.md,09-Test-Plan.md,10-Progress-Log.md}`
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test`: **BUILD SUCCESS** — **Tests run: 56, Failures: 0, Errors: 0, Skipped: 0** (thêm 3 test mới cho Shipment flow, state/cancelled/rollback và phân quyền).
- **Vấn đề còn lại / Ngoài phạm vi**:
  - Chưa triển khai hủy đơn (`cancel`), xác nhận thu tiền COD (`mark-paid`) và giao diện Frontend cho Shipment.

### Task 07.6 – Frontend Shipment Management

**Ngày hoàn thành:** 28/11/2026

- **Thay đổi thực tế**:
  - Mở rộng `orderApi.js` với `shipSellerOrder` (`PUT /seller/orders/{id}/ship`), `getSellerOrderShipment` (`GET /seller/orders/{id}/shipment`) và `confirmShipmentDelivered` (`PUT /admin/shipments/{id}/delivered`).
  - Bổ sung `ShipmentStatusBadge` vào `OrderStatusBadge.jsx` và `shipmentSchema.js` (Zod validation).
  - Nâng cấp `SellerOrderDetailPage.jsx`: khi đơn ở `PROCESSING` hiển thị form gửi hàng (`providerId`, `trackingCode`, `note` tùy chọn); khi `SHIPPED` / `DELIVERED` tự động tải và hiển thị card Thông tin vận chuyển (kèm Shipment ID) và chặn gửi hàng lặp lại.
  - Tạo `AdminShipmentsPage.jsx` (`/admin/shipments`, bảo vệ cho `ADMIN`): form xác nhận giao hàng thành công theo Shipment ID và danh sách kết quả đã xác nhận trong phiên.
  - Cập nhật `AppShell.jsx` (thêm menu **Giao hàng** cho `ADMIN`) và `AppRouter.jsx`.
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/features/order/{api/orderApi.js,components/OrderStatusBadge.jsx,schemas/shipmentSchema.js,pages/SellerOrderDetailPage.jsx,pages/AdminShipmentsPage.jsx}`
  - `frontend/src/components/layout/AppShell.jsx`, `frontend/src/routes/AppRouter.jsx`
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn từ Task 04/05).
  - `npm.cmd run build` (`vite build`): **PASS** (2.33s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E kết nối trực tiếp với backend server (`localhost:8080`).
- **Bước tiếp theo**:
  - Triển khai hủy đơn hàng (Customer/Seller cancellation + hoàn kho) và xác nhận thu tiền COD (`mark-paid`).

### Task 07.7 – Backend Order Cancellation & Stock Restoration

**Ngày hoàn thành:** 28/11/2026

- **Phạm vi API**:
  - `PUT /api/v1/seller-orders/{id}/cancel`: Customer hủy Seller Order của chính mình khi ở trạng thái `PENDING` (nhận `reason` tùy chọn, tối đa 1000 ký tự).
  - `PUT /api/v1/seller/orders/{id}/cancel`: Seller hủy Seller Order thuộc Store mình khi ở trạng thái `PENDING` hoặc `CONFIRMED`.
- **File tạo mới / chỉnh sửa**:
  - [CancelOrderRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/dto/CancelOrderRequest.java)
  - [CustomerSellerOrderController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/controller/CustomerSellerOrderController.java), [SellerOrderController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/controller/SellerOrderController.java)
  - [OrderService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/service/OrderService.java) (conditional update `CANCELLED`, hoàn kho theo `variantId` tăng dần, hủy Payment `PENDING`, gọi `recalculateParentOrderStatus`)
  - [SellerOrderRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/repository/SellerOrderRepository.java), [PaymentRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/repository/PaymentRepository.java), [ProductVariantRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/catalog/repository/ProductVariantRepository.java)
  - [SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java)
  - [OrderCancellationIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/order/OrderCancellationIntegrationTest.java)
  - `docs/{07-API-Documentation.md,09-Test-Plan.md,10-Progress-Log.md}`
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test`: **BUILD SUCCESS** — **Tests run: 59, Failures: 0, Errors: 0, Skipped: 0** (thêm 3 test mới kiểm tra Customer/Seller cancel, hoàn kho một lần, partial/full cancel sync Order cha, chặn Payment `PAID`, chặn sai quyền `403` và sai trạng thái/lặp `409`).
- **Vấn đề chưa xử lý / Ngoài phạm vi**:
  - Chưa triển khai giao diện Frontend hủy đơn, xác nhận COD `PAID` và quy trình hoàn tiền (refund).

### Task 07.8 – Frontend Order Cancellation

**Ngày hoàn thành:** 28/11/2026

- **Thay đổi thực tế**:
  - Bổ sung `cancelSellerOrderByCustomer` (`PUT /seller-orders/{id}/cancel`) và `cancelSellerOrderBySeller` (`PUT /seller/orders/{id}/cancel`) vào `orderApi.js`.
  - Tạo `CancelOrderDialog.jsx`: dialog xác nhận hủy đơn dùng chung cho Customer & Seller, hiệu ứng Framer Motion, hỗ trợ Escape/backdrop, nhập `reason` tùy chọn (Zod max 1000 ký tự), disable nút & loading khi đang gửi, hiển thị lỗi API ngay trong dialog mà không làm mất dữ liệu trang.
  - Tích hợp nút **Hủy đơn** trên `OrdersPage.jsx` và `OrderDetailPage.jsx` (chỉ hiển thị khi `SellerOrder.status === 'PENDING'`).
  - Tích hợp nút **Hủy đơn** trên `SellerOrdersPage.jsx` và `SellerOrderDetailPage.jsx` (chỉ hiển thị khi `status === 'PENDING' || status === 'CONFIRMED'`).
  - Tự động invalidate cache danh sách đơn, chi tiết đơn và danh sách sản phẩm sau khi hủy thành công.
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/features/order/{api/orderApi.js,components/CancelOrderDialog.jsx,pages/OrdersPage.jsx,pages/OrderDetailPage.jsx,pages/SellerOrdersPage.jsx,pages/SellerOrderDetailPage.jsx}`
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn từ Task 04/05).
  - `npm.cmd run build` (`vite build`): **PASS** (2.00s).
- **Chưa kiểm thử / Lưu ý**:
  - Chưa chạy kiểm thử E2E trên trình duyệt kết nối trực tiếp với backend server (`localhost:8080`).
- **Bước tiếp theo**:
  - Triển khai xác nhận thu tiền COD (`PUT /api/v1/admin/payments/{id}/mark-paid`) và các module còn lại của MVP (Address, Review, Chat, AI).

### Task 07.9 – Backend xác nhận thanh toán COD

**Ngày hoàn thành:** 28/11/2026

- **Phạm vi API**:
  - `PUT /api/v1/admin/payments/{id}/mark-paid`: Admin xác nhận đã thu tiền COD (`PENDING → PAID`) khi `SellerOrder` đã ở trạng thái `DELIVERED`, nhận `note` tùy chọn (tối đa 1000 ký tự), server tự gán `paidAt` và `collectedBy` (`fullName` Admin hiện tại).
- **File tạo mới / chỉnh sửa**:
  - [MarkPaymentPaidRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/dto/MarkPaymentPaidRequest.java), [PaymentResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/dto/PaymentResponse.java)
  - [PaymentRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/repository/PaymentRepository.java) (bổ sung `findWithSellerOrderById`, `markPaidIfPendingAndDelivered`)
  - [PaymentService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/service/PaymentService.java), [AdminPaymentController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/controller/AdminPaymentController.java)
  - [CodPaymentIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/order/CodPaymentIntegrationTest.java)
  - `docs/{07-API-Documentation.md,09-Test-Plan.md,10-Progress-Log.md,12-Decision-Log.md}`
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test`: **BUILD SUCCESS** — **Tests run: 62, Failures: 0, Errors: 0, Skipped: 0** (thêm 3 test tích hợp cho luồng xác nhận COD thành công, chặn lặp, chặn sai trạng thái/không tồn tại và phân quyền `ADMIN`).
- **Vấn đề chưa xử lý / Ngoài phạm vi**:
  - Chưa triển khai giao diện Frontend xác nhận COD, quy trình hoàn tiền (`REFUNDED`) và thanh toán trực tuyến.

### Task 07.10 – Frontend Admin xác nhận COD

**Ngày hoàn thành:** 28/11/2026

- **Thay đổi thực tế**:
  - Bổ sung `markPaymentPaid(id, payload)` (`PUT /admin/payments/{id}/mark-paid`) vào `orderApi.js`.
  - Tạo `paymentSchema.js` (Zod validation cho `paymentId` nguyên dương và `note` tùy chọn tối đa 1000 ký tự).
  - Tạo `AdminCodPaymentsPage.jsx` (`/admin/payments`, bảo vệ cho `ADMIN`): form nhập Payment ID + ghi chú (kèm bộ đếm ký tự), trạng thái loading & chặn gửi lặp, hiển thị thông báo thành công/lỗi API, hiển thị đầy đủ thông tin Payment (`id`, `sellerOrderId`, `paymentMethod`, `amount`, `paymentStatus`, `paidAt`, `collectedBy`, `note`) và lưu lịch sử xác nhận trong phiên hiện tại.
  - Cập nhật `AppShell.jsx` (thêm menu **Thu COD** cho `ADMIN`) và `AppRouter.jsx`.
- **File tạo mới / chỉnh sửa**:
  - [orderApi.js](file:///c:/Projects/SmartShop/frontend/src/features/order/api/orderApi.js)
  - [paymentSchema.js](file:///c:/Projects/SmartShop/frontend/src/features/order/schemas/paymentSchema.js)
  - [AdminCodPaymentsPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/order/pages/AdminCodPaymentsPage.jsx)
  - [AppShell.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/AppShell.jsx), [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx)
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn từ Task 04/05).
  - `npm.cmd run build` (`vite build`): **PASS** (2.16s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E kết nối trực tiếp với backend server (`localhost:8080`) cho các tình huống thực tế (thành công, 404, chưa `DELIVERED`, đã `PAID`, lỗi mạng); các trạng thái lỗi và thành công đã được xử lý qua `normalizeApiError` và mutation state trên giao diện.

### Điều chỉnh nghiệp vụ Admin – Danh sách xác nhận giao hàng & thu COD

**Ngày hoàn thành:** 28/11/2026

- **Backend**:
  - Bổ sung `GET /api/v1/admin/shipments/pending-delivery` (`AdminPendingShipmentResponse`, `ShipmentRepository.findPendingDelivery`, `ShipmentService.getPendingDeliveryShipments`, `AdminShipmentController.getPendingDelivery`): danh sách Shipment chưa `DELIVERED` của `SellerOrder` đang `SHIPPED`, phân trang, tìm theo `keyword` (`sellerOrderCode`), sắp xếp mới nhất trước.
  - Bổ sung `GET /api/v1/admin/payments/pending` (`AdminPendingCodPaymentResponse`, `PaymentRepository.findPendingCodPayments`, `PaymentService.getPendingCodPayments`, `AdminPaymentController.getPendingCodPayments`): danh sách Payment COD `PENDING` của `SellerOrder` đã `DELIVERED`, batch-load `deliveredAt` từ `ShipmentRepository.findBySellerOrderIdIn`, phân trang, tìm theo `keyword`, sắp xếp mới nhất trước.
  - Bổ sung Integration Test trong `ShipmentIntegrationTest` và `CodPaymentIntegrationTest`.
- **Frontend**:
  - Bổ sung `getAdminPendingShipments` và `getAdminPendingCodPayments` trong `orderApi.js`.
  - Thay form nhập Shipment ID ở `AdminShipmentsPage.jsx` (`/admin/shipments`) bằng danh sách đơn đang giao có tìm kiếm, phân trang, loading/empty/error state, hộp thoại xác nhận **Xác nhận đã giao** và tự động refetch sau khi xác nhận.
  - Thay form nhập Payment ID ở `AdminCodPaymentsPage.jsx` (`/admin/payments`) bằng danh sách COD chờ thu có tìm kiếm, phân trang, loading/empty/error state, hộp thoại xác nhận **Xác nhận đã thu COD** kèm ô nhập ghi chú tùy chọn (tối đa 1000 ký tự) và tự động refetch sau khi xác nhận.

### Task 08.1 – Backend Address Management

**Ngày hoàn thành:** 28/11/2026

- **Phạm vi API (chỉ `CUSTOMER`)**:
  - `GET /api/v1/addresses`: danh sách địa chỉ của Customer hiện tại (mặc định lên đầu).
  - `POST /api/v1/addresses`: thêm địa chỉ mới, validate theo DDL `addresses`.
  - `PUT /api/v1/addresses/{id}`: cập nhật địa chỉ thuộc Customer hiện tại.
  - `PUT /api/v1/addresses/{id}/default`: đặt địa chỉ làm mặc định (bỏ mặc định cũ và gán mặc định mới trong cùng transaction).
  - `DELETE /api/v1/addresses/{id}`: xóa địa chỉ thuộc Customer hiện tại (tự động chọn địa chỉ còn lại làm mặc định nếu xóa địa chỉ mặc định).
- **File tạo mới / chỉnh sửa**:
  - [Address.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/address/entity/Address.java)
  - [AddressRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/address/repository/AddressRepository.java)
  - [AddressRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/address/dto/AddressRequest.java), [AddressResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/address/dto/AddressResponse.java)
  - [AddressService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/address/service/AddressService.java), [AddressController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/address/controller/AddressController.java)
  - [SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java) (khóa `/api/v1/addresses/**` cho `CUSTOMER`)
  - [AddressIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/address/AddressIntegrationTest.java)
  - `docs/{07-API-Documentation.md,09-Test-Plan.md,10-Progress-Log.md}`
- **Điều chỉnh invariant địa chỉ mặc định**:
  - Địa chỉ đầu tiên luôn tự động là mặc định kể cả khi Client gửi `isDefault=false`.
  - Chặn bỏ mặc định của địa chỉ hiện tại khi cập nhật (`409 DEFAULT_ADDRESS_REQUIRED`) nếu không chọn địa chỉ thay thế, đảm bảo Customer có địa chỉ luôn có đúng một địa chỉ mặc định.

### Task 08.2 – Frontend Address Management

**Ngày hoàn thành:** 29/11/2026

- **Thay đổi thực tế**:
  - Tạo feature `address` (`addressApi.js`, `addressSchema.js`, `useAddresses.js`, `AddressFormDialog.jsx`, `DeleteAddressDialog.jsx`, `AddressesPage.jsx`).
  - Route `/addresses` (chỉ `CUSTOMER`) và menu **Sổ địa chỉ** trên `AppShell.jsx`: hiển thị danh sách địa chỉ dạng card, làm nổi bật địa chỉ mặc định, hỗ trợ thêm/sửa/xóa (có hộp thoại xác nhận) và đặt mặc định; đầy đủ loading, empty, error và feedback state.
  - Tích hợp sổ địa chỉ vào `CheckoutPage.jsx`: tự động tải và điền địa chỉ mặc định (nếu có), cho phép chọn địa chỉ khác hoặc thêm địa chỉ mới ngay tại Checkout, giữ nguyên snapshot trên đơn hàng và không tự ý ghi đè Address đã lưu khi người dùng chỉnh tay tại Checkout.
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/features/address/{api/addressApi.js,schemas/addressSchema.js,hooks/useAddresses.js,components/AddressFormDialog.jsx,components/DeleteAddressDialog.jsx,pages/AddressesPage.jsx}`
  - [CheckoutPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/order/pages/CheckoutPage.jsx)
  - [AppShell.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/AppShell.jsx), [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx)
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn).
  - `npm.cmd run build` (`vite build`): **PASS**.
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E kết nối trực tiếp frontend với backend server (`localhost:8080`) cho luồng CRUD địa chỉ và Checkout.

### Task 09 – Backend Chat cơ bản (MVP)

**Ngày hoàn thành:** 29/11/2026

- **Phạm vi API**:
  - `GET /api/v1/conversations`: danh sách hội thoại phân trang của user hiện tại (`CUSTOMER` hoặc chủ `Store`), sắp xếp mới nhất trước kèm `lastMessageContent`.
  - `POST /api/v1/conversations`: `CUSTOMER` tạo hoặc mở lại hội thoại với Store `ACTIVE` (không tạo trùng theo `uk_conversation_customer_store`).
  - `GET /api/v1/conversations/{id}/messages`: lịch sử tin nhắn phân trang (kiểm tra membership).
  - `POST /api/v1/conversations/{id}/messages`: gửi tin nhắn `TEXT` (`NotBlank`, tối đa 5000 ký tự), kiểm tra membership và cập nhật `conversations.updated_at`.
- **File tạo mới / chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/modules/chat/entity/{Conversation,ConversationStatus,Message,MessageType}.java`
  - `backend/src/main/java/com/smartshop/modules/chat/repository/{ConversationRepository,MessageRepository}.java`
  - `backend/src/main/java/com/smartshop/modules/chat/dto/{CreateConversationRequest,SendMessageRequest,ConversationResponse,MessageResponse}.java`
  - [ChatService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/service/ChatService.java), [ConversationController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/controller/ConversationController.java)
  - [SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java)
  - [ChatIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/chat/ChatIntegrationTest.java)
  - `docs/{07-API-Documentation.md,09-Test-Plan.md,10-Progress-Log.md}`
- **Ngoài phạm vi MVP**: WebSocket/STOMP, gửi file/ảnh, đánh dấu đã đọc (`read_at`) và giao diện Frontend Chat.

### Task 09.2 – Frontend Chat MVP

**Ngày hoàn thành:** 29/11/2026

- **Thay đổi thực tế**:
  - Tạo feature `chat` (`chatApi.js`, `chatSchema.js`, `useChat.js`, `ConversationList.jsx`, `ChatThread.jsx`, `MessagesPage.jsx`).
  - Route `/messages` (phân quyền `CUSTOMER` và `SELLER`) cùng menu **Tin nhắn** trên `AppShell.jsx`: bố cục 2 cột trên desktop và chuyển đổi 2 màn hình trên mobile, tìm kiếm hội thoại phía client, tải thêm hội thoại, phân trang lịch sử tin nhắn ("Tải tin nhắn cũ hơn"), tự động polling tin nhắn mới (4s) và hội thoại (8s) qua TanStack Query (tự cleanup khi rời trang/đổi hội thoại), phân tách ngày, Enter gửi / Shift+Enter xuống dòng, chặn gửi rỗng & gửi lặp.
  - Bổ sung `getPublicStore` trong `storeApi.js`, tạo `StoreDetailPage.jsx` (`/stores/:id`) và tích hợp nút **Chat với cửa hàng** / **Chat với Shop** (chỉ `CUSTOMER`) tại `StoreDetailPage.jsx` và `ProductDetailPage.jsx`.
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/features/chat/{api/chatApi.js,schemas/chatSchema.js,hooks/useChat.js,components/ConversationList.jsx,components/ChatThread.jsx,pages/MessagesPage.jsx}`
  - [storeApi.js](file:///c:/Projects/SmartShop/frontend/src/features/store/api/storeApi.js), [StoreDetailPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/store/pages/StoreDetailPage.jsx), [ProductDetailPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/pages/ProductDetailPage.jsx)
  - [AppShell.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/AppShell.jsx), [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx)
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd run lint` (`oxlint`): **PASS** (0 errors).
  - `npm.cmd run build` (`vite build`): **PASS**.
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E kết nối trực tiếp frontend với backend server cho luồng polling realtime giữa Customer và Seller.

### Task 10.2 – Backend AI Shopping Assistant (Gemini)

**Ngày hoàn thành:** 29/11/2026

- **Thay đổi thực tế**:
  - Triển khai module `com.smartshop.modules.ai` tích hợp Google Gemini REST API (`gemini-3.8-flash`) qua Spring `RestClient` + Java 21 `HttpClient` (không thêm dependency ngoài, không hardcode/log API key, đọc `GEMINI_API_KEY` từ biến môi trường và truyền qua header `x-goog-api-key`).
  - Triển khai luồng 2 bước: Gemini trích xuất tiêu chí có cấu trúc (`AiSearchCriteria`) → Backend chuẩn hóa và tái sử dụng `ProductService.searchPublicProducts` + `ProductVariantRepository` lấy tối đa 8 sản phẩm `ACTIVE` còn hàng (`totalStock > 0`) → Gemini tư vấn/so sánh (`AiAdviceResult`) chỉ dựa trên dữ liệu catalog do Backend cung cấp → Backend đối chiếu lại `recommendedProductIds` với DB và chỉ trả `ProductSummaryResponse` xác thực từ DB.
  - Bổ sung kiểm tra đầu vào (`@NotBlank`, tối đa 500 ký tự), chặn yêu cầu ngoài phạm vi/mutation/dữ liệu cá nhân (`outOfScope = true`, `products = []`), xử lý timeout/quota (`429`)/lỗi provider bằng fallback sang tìm kiếm catalog trực tiếp (`fallbackUsed = true`, `fallbackReason`).
  - Khóa phân quyền `/api/v1/ai/**` chỉ cho `CUSTOMER` trong `SecurityConfig.java`.
- **File tạo mới / chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/modules/ai/config/GeminiProperties.java`
  - `backend/src/main/java/com/smartshop/modules/ai/exception/AiProviderException.java`
  - `backend/src/main/java/com/smartshop/modules/ai/dto/{AiChatRequest,AiSearchRequest,AiSearchCriteria,AiAppliedFiltersResponse,AiAssistantResponse,AiCatalogProductContext,AiAdviceResult}.java`
  - `backend/src/main/java/com/smartshop/modules/ai/client/{GeminiClient,GeminiRestClient}.java`
  - `backend/src/main/java/com/smartshop/modules/ai/service/AiAssistantService.java`
  - `backend/src/main/java/com/smartshop/modules/ai/controller/AiAssistantController.java`
  - `backend/src/main/java/com/smartshop/security/SecurityConfig.java`
  - `backend/src/main/resources/application.properties`, `backend/src/test/resources/application.properties`
  - `backend/src/test/java/com/smartshop/modules/ai/{GeminiRestClientTest,AiAssistantIntegrationTest}.java`
  - `docs/{05-System-Architecture.md,07-API-Documentation.md,09-Test-Plan.md,10-Progress-Log.md,11-Implementation-Guide.md}`
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop"` tại `backend/`: **BUILD SUCCESS — 87/87 PASS** (0 failures, 0 errors, 0 skipped; gồm `GeminiRestClientTest` 7/7 và `AiAssistantIntegrationTest` 8/8).
- **Chưa xác minh / Lưu ý**:
  - Kiểm thử tích hợp chạy với `GeminiClient` được mock (`@MockitoBean`) và `GeminiRestClient` test bằng `MockRestServiceServer`; chưa gọi trực tiếp API Google Gemini thật bằng `GEMINI_API_KEY` thực tế.

### Task 10.3.1 – Frontend AI Shopping Assistant UI

**Ngày hoàn thành:** 29/11/2026

- **Thay đổi thực tế**:
  - Tạo trang `/ai-assistant` chỉ cho `CUSTOMER` qua `ProtectedRoute` trong `AppRouter.jsx` và bổ sung mục **Trợ lý AI** (`Sparkles`) vào thanh điều hướng Customer trong `AppShell.jsx`.
  - Xây dựng giao diện `features/ai` đồng bộ với design system SmartShop (Geist Variable, `--primary: #2563eb`, Lucide React icons, Framer Motion tôn trọng `prefers-reduced-motion`):
    - `AiWelcomeScreen.jsx`: lời chào cá nhân hóa, giới thiệu năng lực trợ lý (tìm kiếm tự nhiên, tư vấn ngân sách, so sánh sản phẩm) và lưới 4 câu hỏi gợi ý tương tác nhanh.
    - `AiMessageBubble.jsx` & `AiProductCard.jsx`: phân biệt rõ tin nhắn Customer vs AI, khu vực lưới Product Cards sẵn sàng hiển thị kết quả sản phẩm (tái sử dụng `formatPriceRange` từ catalog) và trạng thái khi không có sản phẩm phù hợp.
    - `AiThinkingIndicator.jsx` & `AiComposer.jsx`: animation chờ phản hồi kèm skeleton preview, ô nhập tự co giãn hỗ trợ `Enter` gửi / `Shift+Enter` xuống dòng, đếm ký tự tối đa 500 và nút tạo cuộc trò chuyện mới.
  - Chỉ sử dụng state cục bộ và dữ liệu xem trước tách biệt trong `aiSuggestions.js`; chưa kết nối API Backend `/api/v1/ai/*` (để cho Task 10.3.2).
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/features/ai/{data/aiSuggestions.js,components/AiWelcomeScreen.jsx,components/AiProductCard.jsx,components/AiMessageBubble.jsx,components/AiThinkingIndicator.jsx,components/AiComposer.jsx,pages/AiAssistantPage.jsx}`
  - [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx), [AppShell.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/AppShell.jsx)
  - [10-Progress-Log.md](file:///c:/Projects/SmartShop/docs/10-Progress-Log.md)
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (built in 2.17s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt/E2E trên giao diện `/ai-assistant` và chưa kết nối API `/api/v1/ai/chat` / `/api/v1/ai/search` (thuộc Task 10.3.2).

### Task 10.3.2 – Frontend AI API Integration

**Ngày hoàn thành:** 29/11/2026

- **Thay đổi thực tế**:
  - Tạo [aiApi.js](file:///c:/Projects/SmartShop/frontend/src/features/ai/api/aiApi.js) gọi `POST /api/v1/ai/chat` (`{ message }`) và `POST /api/v1/ai/search` (`{ query }`) qua `apiClient` (timeout 25s, không lưu hay gửi `GEMINI_API_KEY` từ Frontend).
  - Tạo [useAiAssistant.js](file:///c:/Projects/SmartShop/frontend/src/features/ai/hooks/useAiAssistant.js) dùng TanStack Query `useMutation` (`useAiChatMutation`, `useAiSearchMutation`).
  - Loại bỏ dữ liệu xem trước mock trong [aiSuggestions.js](file:///c:/Projects/SmartShop/frontend/src/features/ai/data/aiSuggestions.js); kết nối [AiAssistantPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/ai/pages/AiAssistantPage.jsx) với API thật, hỗ trợ chuyển chế độ **Tư vấn & So sánh** (`/ai/chat`) và **Tìm kiếm nhanh** (`/ai/search`) trên [AiComposer.jsx](file:///c:/Projects/SmartShop/frontend/src/features/ai/components/AiComposer.jsx).
  - Hiển thị ngay tin nhắn Customer và `AiThinkingIndicator`, khóa gửi trùng khi `isPending`, hiển thị `appliedFilters` và thẻ sản phẩm thật trên [AiMessageBubble.jsx](file:///c:/Projects/SmartShop/frontend/src/features/ai/components/AiMessageBubble.jsx), hiển thị lỗi kèm nút **Thử lại** khi API lỗi/timeout, và reset sạch state khi nhấn **Cuộc trò chuyện mới**.
- **File tạo mới / chỉnh sửa**:
  - `frontend/src/features/ai/api/aiApi.js` (mới)
  - `frontend/src/features/ai/hooks/useAiAssistant.js` (mới)
  - `frontend/src/features/ai/{data/aiSuggestions.js,components/AiWelcomeScreen.jsx,components/AiMessageBubble.jsx,components/AiComposer.jsx,pages/AiAssistantPage.jsx}`
  - [10-Progress-Log.md](file:///c:/Projects/SmartShop/docs/10-Progress-Log.md)
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn, 78 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (2.48s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt/E2E thực tế kết nối `/ai-assistant` với Backend đang chạy và `GEMINI_API_KEY` thực tế (do chưa chạy live server + trình duyệt trong phiên này).

### Task 10.3.3 – Tối ưu độ ổn định & Retry Gemini API

**Ngày hoàn thành:** 29/11/2026

- **Thay đổi thực tế**:
  - Bổ sung `thinkingConfig.thinkingLevel = "LOW"` vào `generationConfig` trong [GeminiRestClient.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/client/GeminiRestClient.java) theo chuẩn Gemini 3.8 Flash để giảm độ trễ và tránh `Request cancelled`.
  - Bổ sung retry tối đa 2 lần (`MAX_RETRIES = 2`) với exponential backoff có jitter (`600ms * 2^attempt + 0..300ms`) cho lỗi `502`/`503`/`504` và lỗi mạng tạm thời (`ResourceAccessException` không phải timeout).
  - Xử lý `429` riêng: đọc `Retry-After`, chỉ chờ tối đa `3000ms` và thử lại tối đa 1 lần (không retry liên tục); nếu vẫn `429` hoặc header không hợp lệ/quá lớn thì ném `AI_QUOTA_EXCEEDED`.
  - Phân biệt rõ mã lỗi `AI_OVERLOADED` (`503`), `AI_TIMEOUT` (bao gồm `HttpTimeoutException`, `SocketTimeoutException`, `"timed out"`, `"request cancelled"`) và `AI_PROVIDER_ERROR` (`500`/`502`/`504`/lỗi mạng), đồng thời giữ nguyên cơ chế fallback trong [AiAssistantService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/AiAssistantService.java) và bật `FAIL_ON_NULL_FOR_PRIMITIVES = false` cho Jackson 3.
- **File sửa đổi**:
  - [GeminiRestClient.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/client/GeminiRestClient.java)
  - [AiAssistantService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/AiAssistantService.java)
  - [GeminiRestClientTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/ai/GeminiRestClientTest.java), [AiAssistantIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/ai/AiAssistantIntegrationTest.java)
  - [10-Progress-Log.md](file:///c:/Projects/SmartShop/docs/10-Progress-Log.md)
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop"` tại `backend/`: **BUILD SUCCESS — 93/93 PASS** (0 failures, 0 errors, 0 skipped; gồm `GeminiRestClientTest` 13/13 và `AiAssistantIntegrationTest` 8/8).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy thử nghiệm trực tiếp với Google Gemini server thật sau khi bật `thinkingLevel: "LOW"` và cơ chế retry (test dùng `MockRestServiceServer` và `@MockitoBean`).

### Task 10.4.1 – AI Persona & General Conversation (Hợp AI)

**Ngày hoàn thành:** 29/11/2026

- **Thay đổi thực tế**:
  - Bổ sung `generateGeneralConversationReply` vào [GeminiClient.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/client/GeminiClient.java) và [GeminiRestClient.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/client/GeminiRestClient.java) với System Prompt riêng của **Hợp AI** (`HOP_AI_PERSONA_SYSTEM_PROMPT`), trả lời text/markdown tự nhiên (không ép `responseMimeType: "application/json"`), tái sử dụng toàn bộ cấu hình model, `GEMINI_API_KEY`, timeout, `thinkingLevel: "LOW"`, retry/backoff và phân loại lỗi hiện có.
  - Tạo [ConversationIntentClassifier.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/ConversationIntentClassifier.java) phân luồng nhẹ (không tốn thêm lượt gọi Gemini) giữa `GENERAL` (mặc định cho chào hỏi, lập trình, đời sống, tình cảm, kiến thức...) và `SHOPPING` (tìm kiếm/tư vấn/so sánh sản phẩm).
  - Cập nhật [AiAssistantService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/AiAssistantService.java): luồng General Conversation không truy vấn catalog, không trả Product Card (`products: []`, `appliedFilters: null`), và khi Gemini lỗi (`503` `AI_OVERLOADED`, `AI_TIMEOUT`, `AI_QUOTA_EXCEEDED`, `AI_PROVIDER_ERROR`) chỉ trả thông báo thân thiện, trung thực rằng Hợp AI đang tạm thời không khả dụng (không fallback tìm kiếm sản phẩm và không bịa câu trả lời giả). Giữ nguyên endpoint `/api/v1/ai/search` và API contract hiện tại.
- **File tạo mới / chỉnh sửa**:
  - [ConversationIntentClassifier.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/ConversationIntentClassifier.java) (mới)
  - [GeminiClient.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/client/GeminiClient.java), [GeminiRestClient.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/client/GeminiRestClient.java), [AiAssistantService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/AiAssistantService.java)
  - [ConversationIntentClassifierTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/ai/ConversationIntentClassifierTest.java) (mới), [GeminiRestClientTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/ai/GeminiRestClientTest.java), [AiAssistantIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/ai/AiAssistantIntegrationTest.java)
  - [10-Progress-Log.md](file:///c:/Projects/SmartShop/docs/10-Progress-Log.md)
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop"` tại `backend/`: **BUILD SUCCESS — 98/98 PASS** (0 failures, 0 errors, 0 skipped).
- **Chưa xác minh / Lưu ý**:
  - Chưa kiểm thử end-to-end với Google Gemini API thật cho các câu hỏi hội thoại đa chủ đề; đồng thời lưu ý Frontend hiện tại (`AiMessageBubble.jsx` trước Task 10.4.4) hiển thị gợi ý "Không có sản phẩm phù hợp..." khi `products: []` và `outOfScope: false`.

### Gemini Model Fallback (`gemini-3.8-flash` → `gemini-3.5-flash-lite`)

**Ngày hoàn thành:** 29/11/2026

- **Thay đổi thực tế**:
  - Bổ sung cấu hình `app.ai.gemini.fallback-model=${GEMINI_FALLBACK_MODEL:gemini-3.5-flash-lite}`, `primary-timeout-ms=12000`, `fallback-timeout-ms=15000` vào [application.properties](file:///c:/Projects/SmartShop/backend/src/main/resources/application.properties) và [GeminiProperties.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/config/GeminiProperties.java) (nếu rỗng hoặc trùng Primary thì bỏ qua).
  - Cập nhật [AiProviderException.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/exception/AiProviderException.java) và [GeminiRestClient.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/client/GeminiRestClient.java):
    - Tự động chuyển sang `fallbackModel` khi Primary gặp `503` (`AI_OVERLOADED`), `504` hoặc `HTTP_TIMEOUT` (`AI_TIMEOUT`), với `0` retry lặp dài trên Primary và tối đa `1` retry ngắn trên Fallback để phù hợp ngưỡng Axios `45s`.
    - Không fallback với `400`, `401`, `403`, `429`, `AI_API_KEY_MISSING` và `AI_INVALID_RESPONSE`.
    - Dùng chung System Prompt, `generationConfig` (đã đối chiếu `ai.google.dev`: `gemini-3.5-flash-lite` hỗ trợ `thinkingConfig.thinkingLevel`), parser text/JSON và log `model`, `role` (`primary`/`fallback`), `triggerReason`, `attemptElapsedMs`, `totalElapsedMs` (không log API key).
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop"` tại `backend/`: **BUILD SUCCESS — 94/94 PASS** (0 failures, 0 errors, 0 skipped).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy thử nghiệm trực tiếp với server Google Gemini thật (unit test dùng `MockRestServiceServer` và integration test dùng `@MockitoBean`).

### Hợp AI – Fix General Conversation & Improve Shopping Intent

**Ngày hoàn thành:** 29/11/2026

- **Thay đổi thực tế**:
  - **Frontend** ([AiAssistantPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/ai/pages/AiAssistantPage.jsx), [AiMessageBubble.jsx](file:///c:/Projects/SmartShop/frontend/src/features/ai/components/AiMessageBubble.jsx)): xác định `isShopping = targetMode === 'search' || Boolean(payload.appliedFilters) || products.length > 0`; chỉ hiển thị `filterChips`, lưới `AiProductCard` và thông báo *"Không có sản phẩm phù hợp để hiển thị..."* khi `isShopping === true`, đồng thời phân biệt nhãn `Tìm kiếm trực tiếp` (Shopping fallback) với `AI tạm gián đoạn` (General error).
  - **Backend – Intent** ([ConversationIntentClassifier.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/ConversationIntentClassifier.java)): dùng ranh giới từ (`containsTerm` với Unicode word boundary) tránh khớp nhầm từ giao tiếp thông thường; bổ sung tín hiệu đánh giá/review (`"đánh giá"`, `"review"`, `"nhận xét"`, `"nên chọn"`) và các dòng thiết bị (`galaxy`, `iqoo`, `xiaomi`, `ultra`, `turbo`, ...); thêm `isComparisonRequest(message)`.
  - **Backend – Fallback Keyword & Comparison** ([AiAssistantService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/AiAssistantService.java)): lọc bỏ từ giao tiếp/hành động và token giá tiền khi tạo fallback keyword; trích xuất khoảng giá (`triệu`/`k`) và tách tên từng sản phẩm trong câu so sánh (`extractComparisonProductPhrases`) để tìm đủ sản phẩm liên quan trong catalog; thông báo rõ khi AI gián đoạn không thể so sánh/tư vấn chi tiết và phân biệt log fallback catalog với Gemini Model Fallback.
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop"` tại `backend/`: **BUILD SUCCESS — 95/95 PASS** (0 failures, 0 errors, 0 skipped).
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (2.11s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trực tiếp với Google Gemini API thật trên trình duyệt cho các câu hỏi đánh giá và so sánh thực tế.

### Task 10.4.2 – Session Conversation Context

**Ngày hoàn thành:** 30/11/2026

- **Thay đổi thực tế**:
  - **Backend**:
    - Thêm [AiChatHistoryItem.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/dto/AiChatHistoryItem.java) (`role` chỉ `user|assistant`, `content` tối đa 1000 ký tự) và trường tùy chọn `history` (`@Valid @Size(max = 10)`) trong [AiChatRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/dto/AiChatRequest.java) — tương thích ngược hoàn toàn với request không có `history`.
    - Cập nhật [AiAssistantController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/controller/AiAssistantController.java) và [AiAssistantService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/AiAssistantService.java): chuẩn hóa tối đa 10 tin nhắn / 4000 ký tự, hỗ trợ fallback catalog search cho câu nối tiếp từ lịch sử mua sắm gần nhất.
    - Cập nhật [ConversationIntentClassifier.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/service/ConversationIntentClassifier.java) nhận diện câu hỏi nối tiếp (*"còn mẫu nào tốt hơn không?"*, *"chiếc đó giá bao nhiêu?"*, *"chọn máy nào?"*...) khi phiên đang có ngữ cảnh mua sắm, nhưng vẫn trả về `GENERAL` nếu người dùng chuyển sang chủ đề đời thường/học tập.
    - Cập nhật [GeminiClient.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/client/GeminiClient.java) và [GeminiRestClient.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/ai/client/GeminiRestClient.java) gửi mảng `contents` đa lượt (`user` / `model`) cho cả General Conversation và Shopping.
  - **Frontend**:
    - Cập nhật [aiApi.js](file:///c:/Projects/SmartShop/frontend/src/features/ai/api/aiApi.js), [useAiAssistant.js](file:///c:/Projects/SmartShop/frontend/src/features/ai/hooks/useAiAssistant.js) và [AiAssistantPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/ai/pages/AiAssistantPage.jsx) tự động đính kèm tối đa 10 tin nhắn gần nhất trong phiên hiện tại khi gọi `/api/v1/ai/chat`, và xóa sạch ngữ cảnh khi nhấn **Cuộc trò chuyện mới**. Không lưu hội thoại vào Database.
- **Lệnh & kết quả kiểm thử**:
  - `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop"` tại `backend/`: **BUILD SUCCESS — 99/99 PASS** (0 failures, 0 errors, 0 skipped).
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3.11s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E kết nối trực tiếp với Google Gemini API thật cho hội thoại nhiều lượt.

### Điều chỉnh UI Hợp AI – Ô nhập chat thống nhất

**Ngày hoàn thành:** 30/11/2026

- **Thay đổi thực tế**:
  - Loại bỏ bộ chọn chế độ **Tư vấn & So sánh** / **Tìm kiếm nhanh** khỏi [AiComposer.jsx](file:///c:/Projects/SmartShop/frontend/src/features/ai/components/AiComposer.jsx), giữ một ô nhập chat thống nhất.
  - Cập nhật [AiAssistantPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/ai/pages/AiAssistantPage.jsx) luôn gửi câu hỏi qua `POST /api/v1/ai/chat` kèm session `history` (tối đa 10 tin nhắn), để Backend `ConversationIntentClassifier` tự phân loại `GENERAL` hoặc `SHOPPING`, và giữ nguyên cơ chế reset sạch ngữ cảnh khi nhấn **Cuộc trò chuyện mới**.
  - Cập nhật [aiSuggestions.js](file:///c:/Projects/SmartShop/frontend/src/features/ai/data/aiSuggestions.js) và [AiWelcomeScreen.jsx](file:///c:/Projects/SmartShop/frontend/src/features/ai/components/AiWelcomeScreen.jsx): gỡ thuộc tính `mode` khỏi gợi ý, cập nhật nội dung chào mừng & gợi ý đa chủ đề cho **Hợp AI**.
  - Giữ nguyên API `/api/v1/ai/search` và toàn bộ logic phân loại ở Backend.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (1.68s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E cho luồng hội thoại đa lượt, chuyển chủ đề và reset conversation với Backend đang chạy.

### Task 10.4.4a – Rich Message Rendering

- **Mục tiêu**: Nâng cấp hiển thị tin nhắn của Hợp AI hỗ trợ Markdown an toàn (heading, bold, italic, list, blockquote, code block có nút copy, inline code, GFM table cuộn ngang), xuống dòng tốt cho URL/nội dung dài, tương thích dark mode và giữ nguyên tin nhắn người dùng, Product Card, filter chips, timestamp và các badge hiện tại.
- **Thay đổi**:
  - `frontend/package.json`, `frontend/package-lock.json`: cài thêm `react-markdown` và `remark-gfm`.
  - `frontend/src/features/ai/components/AiMarkdownContent.jsx`: tạo component render Markdown an toàn (không dùng `rehype-raw`, lọc URL qua `safeUrlTransform` chỉ cho phép `http:`, `https:`, `mailto:`, hoặc relative `/`), hỗ trợ heading `h1`–`h4`, danh sách, blockquote, GFM table bọc `overflow-x-auto`, code block nền tối kèm nhãn ngôn ngữ và nút Copy (`Đã chép`), hỗ trợ token dark mode và `break-words`/`break-all`.
  - `frontend/src/features/ai/components/AiMessageBubble.jsx`: thay `<p>{message.content}</p>` ở tin nhắn AI bằng `<AiMarkdownContent content={message.content} />`, giữ nguyên bubble người dùng, `filterChips`, `AiProductCard`, trạng thái rỗng, timestamp và badge fallback/out-of-scope.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 79 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (1.77s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trực quan trên trình duyệt thực tế (desktop, mobile, dark mode) với các mẫu Markdown thực tế (bảng so sánh, code Java, danh sách dài, tiếng Việt, URL dài).

### Task 10.4.4b – Follow-up Suggestions & Conversation UX

- **Mục tiêu**: Nâng cấp trải nghiệm hội thoại Hợp AI trên Frontend với gợi ý câu hỏi tiếp theo theo ngữ cảnh và cơ chế auto-scroll thông minh kèm nút "Cuộn xuống mới nhất".
- **Thay đổi**:
  - `frontend/src/features/ai/utils/followUpSuggestions.js`: Tạo helper thuần Frontend sinh 2–3 gợi ý câu hỏi tiếp theo phù hợp với ngữ cảnh (mua sắm có ≥ 2 sản phẩm, 1 sản phẩm, 0 sản phẩm; hoặc hội thoại lập trình/công nghệ, so sánh/tư vấn, chào hỏi, giải thích kiến thức), lọc trùng với các câu hỏi gần nhất và không hiển thị khi lỗi, `fallbackUsed`, hoặc `outOfScope`.
  - `frontend/src/features/ai/components/AiMessageBubble.jsx`: Bổ sung vùng hiển thị pill gợi ý câu hỏi tiếp theo bên dưới tin nhắn AI mới nhất; khi nhấn sẽ gửi trực tiếp qua luồng chat hiện tại.
  - `frontend/src/features/ai/pages/AiAssistantPage.jsx`: Tích hợp `buildFollowUpSuggestions` cho phản hồi AI mới nhất (ẩn khi đang loading hoặc có lỗi); nâng cấp auto-scroll chỉ tự cuộn khi người dùng gửi tin, nhấn Retry hoặc đang ở gần cuối danh sách tin nhắn (`<= 120px`), giữ nguyên vị trí đọc khi người dùng cuộn lên xem tin cũ, bổ sung nút nổi "Cuộn xuống mới nhất" và dùng `100dvh` trên mobile để tối ưu không gian hiển thị.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 80 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3223 modules, `1.81s`).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E với Backend đang chạy cho hội thoại dài, cuộn lên đọc tin cũ khi nhận phản hồi mới, nhấn gợi ý liên tiếp, retry, reset và responsive trên thiết bị mobile thực tế.

### Task 12.1 & 12.2 – Checkout Audit, Shipping Fee & Checkout Preview

- **Mục tiêu**: Rà soát luồng Checkout, chốt quy tắc phí vận chuyển MVP (25.000 VND cố định mỗi `SellerOrder`, phương thức `STANDARD`), bổ sung API preview phía Server và cập nhật Frontend Checkout & Order Detail.
- **Thay đổi**:
  - `backend/src/main/resources/application.properties`: thêm cấu hình `app.shipping.standard-fee=${SHIPPING_STANDARD_FEE:25000.00}`.
  - `backend/src/main/java/com/smartshop/modules/order/entity/ShippingMethod.java`, `backend/src/main/java/com/smartshop/modules/order/service/ShippingFeeService.java`: tập trung logic tính phí vận chuyển theo từng `SellerOrder`.
  - `backend/src/main/java/com/smartshop/modules/order/dto/CheckoutPreviewRequest.java`, `CheckoutPreviewResponse.java`, `CheckoutPreviewStoreResponse.java`, `CheckoutPreviewItemResponse.java`: DTO cho API preview.
  - `backend/src/main/java/com/smartshop/modules/order/service/CheckoutService.java`, `backend/src/main/java/com/smartshop/modules/order/controller/OrderController.java`: bổ sung `POST /api/v1/orders/checkout-preview` (read-only, không trừ kho, không tạo đơn/payment, không xóa giỏ hàng), tái sử dụng cùng logic kiểm tra & tính phí cho cả Preview và Checkout; cập nhật `Order`, `SellerOrder` và `Payment.amount` bao gồm phí vận chuyển.
  - `backend/src/test/java/com/smartshop/modules/order/CartAndCheckoutIntegrationTest.java`: bổ sung kiểm thử phí ship 1 Shop (25.000đ), 2 Shop (50.000đ), `Payment.amount`, preview read-only, phân quyền preview, thiếu hàng và rollback.
  - `frontend/src/features/order/api/orderApi.js`, `frontend/src/features/order/pages/CheckoutPage.jsx`, `frontend/src/features/order/pages/OrderDetailPage.jsx`: tích hợp `checkout-preview` với loading/error state, chặn đặt hàng khi preview chưa hợp lệ, hiển thị `subtotal`/`shippingFee`/`totalAmount` theo từng Shop và tổng đơn ở Checkout, màn xác nhận và Order Detail.
  - `docs/12-Decision-Log.md`: cập nhật quyết định phí vận chuyển cố định 25.000 VND/SellerOrder.
- **Lệnh & kết quả kiểm thử**:
  - `Set-Location backend; .\mvnw.cmd test`: **PASS** (`Tests run: 101, Failures: 0, Errors: 0, Skipped: 0`).
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 80 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3223 modules, `1.85s`).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E trên UI thực tế cho luồng Checkout Preview, đổi địa chỉ và Order Detail khi kết nối Backend đang chạy.

### Task 13.2 – Voucher Foundation & Management API

- **Mục tiêu**: Triển khai nền tảng dữ liệu Voucher (Flyway V2), domain/repository/DTO/service và API quản lý cho Admin, Seller cùng API tra cứu công khai cho Customer.
- **Thay đổi**:
  - `backend/src/main/resources/db/migration/V2__add_voucher_tables.sql`: Tạo bảng `vouchers` và `voucher_usages` với đầy đủ FK, unique constraint, CHECK constraint và indexes.
  - `backend/src/main/java/com/smartshop/modules/voucher/entity/*`: Tạo `Voucher`, `VoucherUsage`, `VoucherScopeType` (`STORE`, `PLATFORM`, `SHIPPING`), `VoucherDiscountType` (`FIXED_AMOUNT`, `PERCENTAGE`), `VoucherStatus`, `VoucherUsageStatus`.
  - `backend/src/main/java/com/smartshop/modules/voucher/repository/*`: Tạo `VoucherRepository` (kèm query lọc không N+1 và atomic `incrementUsedCountIfAvailable`/`decrementUsedCountIfPositive`) và `VoucherUsageRepository`.
  - `backend/src/main/java/com/smartshop/modules/voucher/dto/*`: Tạo `VoucherCreateRequest`, `VoucherUpdateRequest`, `VoucherStatusUpdateRequest`, `VoucherManageResponse`, `PublicVoucherResponse`.
  - `backend/src/main/java/com/smartshop/modules/voucher/service/VoucherService.java`: Triển khai CRUD Admin (`PLATFORM`/`SHIPPING`), CRUD Seller (`STORE` theo Store của Seller), tra cứu công khai Customer, cùng các hàm `validateVoucherEligibility()` và `calculateDiscount()` dùng `BigDecimal` làm tròn `HALF_UP` 2 chữ số cho Task 13.3.
  - `backend/src/main/java/com/smartshop/modules/voucher/controller/*` & `SecurityConfig.java`: Tạo `AdminVoucherController`, `SellerVoucherController`, `CustomerVoucherController` và mở `permitAll()` cho `GET /api/v1/vouchers`, `GET /api/v1/vouchers/{code}`.
  - `backend/src/test/java/com/smartshop/modules/voucher/*`: Thêm `VoucherServiceUnitTest` (2 tests) và `VoucherManagementIntegrationTest` (4 tests).
  - `docs/06-Database-Design.md`, `docs/07-API-Documentation.md`: Cập nhật tài liệu migration V2 và API Voucher.
- **Lệnh & kết quả kiểm thử**:
  - `Set-Location backend; .\mvnw.cmd test`: **PASS** (`Tests run: 107, Failures: 0, Errors: 0, Skipped: 0`).
- **Bước tiếp theo**:
  - Task 13.3: Tích hợp Voucher vào `CheckoutService` (`previewCheckout`, `checkout`, phân bổ `PLATFORM`/`SHIPPING` voucher và hoàn lượt khi hủy đơn).

### Task 13.3 – Checkout Voucher Integration (Backend)

- **Mục tiêu**: Tích hợp `STORE` và `PLATFORM` Voucher vào `CheckoutService` (Preview & Checkout), `OrderService.executeCancellation()`, bảo vệ quota đồng thời trên MariaDB và giữ nguyên snapshot tiền khi hủy đơn.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/order/dto/*`: Thêm `StoreVoucherSelection`, `AppliedVoucherResponse`; mở rộng tương thích ngược `CheckoutPreviewRequest`, `CheckoutRequest`, `CheckoutPreviewStoreResponse`, `CheckoutPreviewResponse`, `OrderResponse`.
  - `backend/src/main/java/com/smartshop/modules/voucher/repository/VoucherRepository.java`, `VoucherUsageRepository.java`: Thêm native `FOR UPDATE` (`findAllByIdInOrderByIdAscForUpdate`, `findAppliedIdsForUpdate`) để tránh lỗi cú pháp `FOR UPDATE OF` và lỗi snapshot `REPEATABLE READ` trên MariaDB, cùng `releaseIfApplied` (`clearAutomatically = true, flushAutomatically = true`).
  - `backend/src/main/java/com/smartshop/modules/order/service/CheckoutService.java`: Tích hợp validate/tính giảm giá `STORE` và `PLATFORM` voucher (chặn `SHIPPING` voucher với `400 UNSUPPORTED_VOUCHER_SCOPE`), phân bổ `PLATFORM` discount theo tỷ lệ subtotal còn lại (Store cuối nhận phần dư), khóa voucher theo ID tăng dần khi `checkout()`, tăng `usedCount` nguyên tử, lưu `VoucherUsage` (`APPLIED`) và `Payment.amount` sau discount.
  - `backend/src/main/java/com/smartshop/modules/order/service/OrderService.java`: Tích hợp hoàn lượt `VoucherUsage` (`RELEASED` + `decrementUsedCountIfPositive`) trong `executeCancellation()` — hoàn `STORE` usage khi hủy `SellerOrder`, chỉ hoàn `PLATFORM` usage khi toàn bộ `Order` chuyển `CANCELLED`.
  - `backend/src/main/java/com/smartshop/common/exception/GlobalExceptionHandler.java`: Bổ sung `log.error` cho unhandled 500 exception (không lộ stack trace ra response).
  - `backend/src/test/java/com/smartshop/modules/order/CheckoutVoucherIntegrationTest.java`: Bổ sung 6 integration + multi-threaded MariaDB concurrency tests.
  - `docs/04-Business-Workflows.md`, `docs/07-API-Documentation.md`: Cập nhật luồng Voucher Checkout/Cancellation và API contract.
- **Lệnh & kết quả kiểm thử**:
  - `Set-Location backend; .\mvnw.cmd test`: **PASS** (`Tests run: 113, Failures: 0, Errors: 0, Skipped: 0`).
- **Bước tiếp theo**:
  - Task 13.4: Triển khai Frontend Voucher UI trên `CheckoutPage`, `OrderDetailPage` và trang quản lý Voucher.

### Task 13.3 (Fix) – Order Detail & Order List Voucher Snapshot

- **Mục tiêu**: Trả `appliedVouchers` nhất quán trong `GET /api/v1/orders/my` và `GET /api/v1/orders/{id}` từ snapshot `voucher_usages` (`APPLIED`), không N+1 query.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/voucher/repository/VoucherUsageRepository.java`: Thêm `findWithDetailsByOrderIdInAndStatus(...)` với `JOIN FETCH` `voucher` và `LEFT JOIN FETCH` `sellerOrder.store` để tải batch theo danh sách `orderIds`.
  - `backend/src/main/java/com/smartshop/modules/order/service/OrderService.java`: Bổ sung `loadAppliedVouchersByOrderIds()` và truyền `appliedVouchers` vào `OrderResponse.of(...)` trong `getMyOrders()` và `getMyOrderDetail()` (chỉ lấy `APPLIED`, dùng snapshot `voucherCode`/`discountAmount`, không trả `RELEASED`).
  - `backend/src/test/java/com/smartshop/modules/order/CheckoutVoucherIntegrationTest.java`: Bổ sung test `shouldReturnAppliedVoucherSnapshotsInOrderDetailAndOrderListExcludingReleased()` kiểm tra `STORE`, `PLATFORM`, stacking + snapshot bất biến khi đổi cấu hình voucher, `RELEASED` bị loại khỏi `appliedVouchers`, đơn không dùng voucher trả `[]`, và `GET /api/v1/orders/my` nhiều đơn.
  - `docs/07-API-Documentation.md`: Cập nhật mô tả `OrderResponse.appliedVouchers` cho Order List & Order Detail.
- **Lệnh & kết quả kiểm thử**:
  - `Set-Location backend; .\mvnw.cmd test`: **PASS** (`Tests run: 114, Failures: 0, Errors: 0, Skipped: 0`).

### Task 13.4.1 – Giao diện Voucher cho Khách hàng (Frontend)

- **Mục tiêu**: Xây dựng trải nghiệm chọn, nhập mã, áp dụng, thay đổi, gỡ Platform Voucher và Shop Voucher tại Checkout, tích hợp Checkout Preview có Voucher và hiển thị snapshot Voucher đã sử dụng tại Order Detail.
- **Thay đổi**:
  - `frontend/src/features/voucher/api/voucherApi.js`, `hooks/useVouchers.js`, `utils/voucherFormatters.js`: Tạo API client cho `GET /api/v1/vouchers` và `GET /api/v1/vouchers/{code}`, hook TanStack Query và helper định dạng/ánh xạ mã lỗi Backend.
  - `frontend/src/features/voucher/components/VoucherCard.jsx`, `VoucherPickerDialog.jsx`: Tạo Voucher Card kiểu vé (ticket-style) hiển thị mức giảm, đơn tối thiểu, hạn dùng, trạng thái đủ/chưa đủ điều kiện và Dialog chọn/nhập mã thủ công hỗ trợ Escape, loading skeleton, error retry và empty state.
  - `frontend/src/features/order/pages/CheckoutPage.jsx`: Tích hợp chọn/nhập/gỡ Platform Voucher và Shop Voucher độc lập theo từng cửa hàng, đưa voucher vào Query Key của `checkout-preview`, hiển thị chi tiết giảm giá Shop Voucher + phân bổ Platform Voucher ở cấp từng Shop và tổng đơn hoàn toàn từ dữ liệu Backend, khóa đặt hàng khi preview đang tải/refetch hoặc lỗi, và hiển thị voucher đã áp dụng trên màn xác nhận thành công.
  - `frontend/src/features/order/pages/OrderDetailPage.jsx`: Hiển thị khối `Voucher đã áp dụng` từ snapshot `order.appliedVouchers` (phân biệt Shop Voucher theo tên cửa hàng và Platform Voucher, giữ nguyên snapshot lịch sử và không hiển thị voucher đã `RELEASED`).
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 85 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3228 modules, `1.97s`).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E trên UI thực tế với Backend đang chạy cho các kịch bản chọn/nhập/gỡ voucher, preview lỗi, checkout thành công và xem lại Order Detail trên desktop/tablet/mobile.

### Bugfix – Integration Test Data Pollution & Test DB Isolation

- **Nguyên nhân gốc**:
  - `backend/src/test/resources/application.properties` trước đây trỏ chung datasource tới `smartshop_dev`.
  - Test `CheckoutVoucherIntegrationTest.shouldEnforceGlobalAndPerUserQuotaUnderConcurrentCheckoutsOnMariaDB()` không dùng `@Transactional` (để chạy race condition đa luồng thật trên MariaDB) và chưa có cleanup trong `finally`, khiến mỗi lần chạy test ghi trực tiếp `Concurrent Cat`, `Concurrent Store ...`, `Concurrent Item*` vào `smartshop_dev`. (`ChatIntegrationTest` cũng non-`@Transactional` nhưng đã có `@AfterEach` dọn dữ liệu.)
- **Thay đổi**:
  - `backend/src/test/resources/application.properties`: Tách datasource test sang `smartshop_test?createDatabaseIfNotExist=true&useSSL=false&serverTimezone=Asia/Ho_Chi_Minh` (hỗ trợ override qua `TEST_DB_URL`), tự động chạy Flyway V1/V2 trên `smartshop_test`.
  - `backend/src/test/java/com/smartshop/modules/order/CheckoutVoucherIntegrationTest.java`: Bổ sung `cleanupConcurrentTestData(...)` trong `finally` xóa đúng các bản ghi do test concurrency tạo theo thứ tự FK.
  - `backend/src/test/java/com/smartshop/modules/user/UserRoleIntegrationTest.java`: Cập nhật `shouldUseIsolatedTestDatasource()` kiểm tra URL trỏ vào `smartshop_test` và không trỏ vào `smartshop_dev`.
  - `docs/database/cleanup_concurrent_test_data.sql`: Tạo script `SELECT` kiểm tra + `DELETE` có điều kiện cho dữ liệu test tồn đọng trên `smartshop_dev` (chờ người dùng xác nhận trước khi thực thi).
- **Lệnh & kết quả kiểm thử**:
  - `CheckoutVoucherIntegrationTest` chạy 2 lần liên tiếp trên `smartshop_test`: **PASS** (`7/7` mỗi lần).
  - `Set-Location backend; .\mvnw.cmd test`: **PASS** (`Tests run: 114, Failures: 0, Errors: 0, Skipped: 1` — 1 test seed user trong `UserRoleIntegrationTest` skip hợp lệ qua `Assumptions.assumeTrue` do `smartshop_test` không nạp seed user dev).
  - Xác minh DB: `smartshop_test` còn `0` bản ghi `Concurrent Cat`/`Concurrent Store %`/`Concurrent Item%`; `smartshop_dev` giữ nguyên trạng thái (`8`/`8`/`16`), không bị ghi thêm.

### Task 13.4.1 (Fix) – Đồng bộ Checkout Preview & Focus Trap cho VoucherPickerDialog

- **Mục tiêu**: Đóng khoảng trễ giữa địa chỉ người dùng đang nhập và `debouncedAddress` khi đặt hàng, đồng thời hoàn thiện focus management cho `VoucherPickerDialog`.
- **Thay đổi**:
  - `frontend/src/features/order/pages/CheckoutPage.jsx`: Bổ sung `isAddressSyncing` (so sánh `watchedProvince/District/Ward/Address` với `debouncedAddress`) và `isPreviewReady = Boolean(preview) && !isAddressSyncing && !previewQuery.isLoading && !previewQuery.isFetching && !previewQuery.isError`; khóa nút đặt hàng và chặn `onSubmit` khi `!isPreviewReady`, đồng thời hiển thị trạng thái `Đang cập nhật tạm tính...` trong lúc chờ đồng bộ.
  - `frontend/src/features/voucher/components/VoucherPickerDialog.jsx`: Lưu `previousActiveElement` khi mở, đưa focus vào dialog (`dialogPanelRef` với `tabIndex={-1}`), giữ focus vòng lặp (`Tab` / `Shift+Tab`) trong dialog, đóng bằng `Escape` và trả focus về nút mở khi đóng.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 85 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3228 modules, `1.83s`).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt thực tế cho thao tác nhập địa chỉ trong cửa sổ debounce 250ms và điều hướng bàn phím trong `VoucherPickerDialog`.

### Task 13.4.2 – Seller Voucher Management (Frontend)

- **Mục tiêu**: Xây dựng trang quản lý Shop Voucher (`/seller/vouchers`) dành riêng cho Seller, tích hợp đầy đủ Seller Voucher API của Backend.
- **Thay đổi**:
  - `frontend/src/features/voucher/api/voucherApi.js`, `hooks/useVouchers.js`, `utils/voucherFormatters.js`, `schemas/sellerVoucherSchema.js`: Bổ sung Seller API (`GET/POST/PUT/PATCH /api/v1/seller/vouchers`), TanStack Query hooks, Zod validation (ép `scopeType = 'STORE'`, không gửi `storeId`) và thông báo lỗi Backend.
  - `frontend/src/features/voucher/components/SellerVoucherStatusBadge.jsx`, `SellerVoucherFormDialog.jsx`, `SellerVoucherDetailDialog.jsx`, `SellerVoucherStatusDialog.jsx`: Hiển thị 5 trạng thái (`Đang hoạt động`, `Chưa bắt đầu`, `Hết hạn`, `Hết lượt`, `Đã tắt`), form tạo/sửa chia nhóm, dialog chi tiết số liệu thật và dialog xác nhận bật/tắt trạng thái.
  - `frontend/src/features/voucher/pages/SellerVouchersPage.jsx`, `routes/AppRouter.jsx`, `components/layout/AppShell.jsx`: Tạo trang `/seller/vouchers` với tìm kiếm, lọc trạng thái (`Tất cả`, `ACTIVE`, `INACTIVE`), phân trang, bảng desktop + card mobile, bảo vệ bằng `ProtectedRoute allowedRoles={['SELLER']}` và thêm liên kết `Voucher` vào thanh điều hướng Seller.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 91 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3234 modules, `1.83s`).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E trên UI thực tế với Backend đang chạy cho tạo/sửa/bật-tắt, tìm kiếm/lọc/phân trang và responsive trên `/seller/vouchers`.
- **Bước tiếp theo**:
  - Task 13.4.3: Đã hoàn thành.

### Task 13.4.3 – Admin Voucher Management (Frontend)

- **Mục tiêu**: Xây dựng trang quản lý Voucher hệ thống (`/admin/vouchers`) dành riêng cho `ADMIN`, hỗ trợ tạo và quản lý `PLATFORM` (toàn sàn) và `SHIPPING` (vận chuyển) qua Admin Voucher API.
- **Thay đổi**:
  - `frontend/src/features/voucher/api/voucherApi.js`, `hooks/useVouchers.js`, `schemas/adminVoucherSchema.js`: Bổ sung Admin API (`GET/POST/PUT/PATCH /api/v1/admin/vouchers`), TanStack Query hooks (`useAdminVouchersQuery`, `useAdminVoucherDetailQuery`, `useCreateAdminVoucherMutation`, `useUpdateAdminVoucherMutation`, `useUpdateAdminVoucherStatusMutation`) và Zod schema (`createAdminVoucherSchema`) chỉ cho phép `scopeType` thuộc `PLATFORM` hoặc `SHIPPING` (không gửi `storeId`, kiểm tra `usageLimit >= usedCount`).
  - `frontend/src/features/voucher/components/AdminVoucherFormDialog.jsx`, `AdminVoucherDetailDialog.jsx`: Form tạo/cập nhật voucher hệ thống (chọn `PLATFORM`/`SHIPPING`, `useWatch` cho `discountType`, tự xóa `maxDiscountAmount` khi chọn `FIXED_AMOUNT`, focus trap + `Escape` + trả focus) và dialog chi tiết hiển thị badge phân loại, số lượt đã dùng/giới hạn và hành động Sửa/Bật-Tắt.
  - `frontend/src/features/voucher/pages/AdminVouchersPage.jsx`, `routes/AppRouter.jsx`, `components/layout/AppShell.jsx`: Trang `/admin/vouchers` tái sử dụng `SellerVoucherStatusBadge` và `SellerVoucherStatusDialog`, hỗ trợ tìm kiếm theo mã/tên, lọc `scopeType` (`Tất cả`/`PLATFORM`/`SHIPPING`), lọc `status` (`Tất cả`/`ACTIVE`/`INACTIVE`), phân trang, bảng desktop + card mobile, thông báo rõ `SHIPPING` voucher chưa được hỗ trợ áp dụng trong Checkout hiện tại; bảo vệ route dưới `ProtectedRoute allowedRoles={['ADMIN']}` và thêm mục `Voucher` trong thanh điều hướng Admin.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 95 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3238 modules, `1.83s`).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt E2E trên UI thực tế với Backend đang chạy cho `/admin/vouchers`; người dùng sẽ tự kiểm thử thủ công trên trình duyệt.
  - Luồng Checkout (`CheckoutService`) trên `main` vẫn từ chối áp dụng `SHIPPING` voucher theo đúng phạm vi Task 13.4.3.

### Task 14.1 & 14.2 – Shipping Audit & Backend Shipment Completion

- **Mục tiêu**: Rà soát module Shipment (Task 14.1) và hoàn thiện Backend để Customer xem thông tin vận chuyển trên đơn hàng, đồng thời Seller lấy danh sách đơn vị vận chuyển `ACTIVE` (Task 14.2).
- **Thay đổi**:
  - `backend/src/main/resources/db/migration/V3__seed_shipping_providers.sql`: Migration an toàn với DB đã có dữ liệu (`INSERT IGNORE` theo `uk_shipping_providers_code`), seed 4 ĐVVC mặc định (`GHN`, `GHTK`, `VIETTEL_POST`, `SELF_DELIVERY`) với `status = 'ACTIVE'`.
  - `backend/src/main/java/com/smartshop/modules/shipment/dto/ShipmentSummaryResponse.java`, `ShippingProviderResponse.java`: DTO tóm tắt vận chuyển cho Customer (`shipmentStatus`, `providerName`, `trackingCode`, `shippedAt`, `deliveredAt`) và DTO ĐVVC (`id`, `name`, `code`, `website`).
  - `backend/src/main/java/com/smartshop/modules/order/dto/SellerOrderResponse.java`, `OrderService.java`, `ShipmentRepository.java`: Bổ sung `shipment` vào `SellerOrderResponse`, batch load qua `findBySellerOrderIdIn` kèm `@EntityGraph(attributePaths = {"provider"})` để tránh N+1.
  - `backend/src/main/java/com/smartshop/modules/shipment/repository/ShippingProviderRepository.java`, `ShipmentService.java`, `ShippingProviderController.java`, `SecurityConfig.java`: Bổ sung `GET /api/v1/shipping-providers` chỉ trả về `ACTIVE` và giới hạn quyền `SELLER`/`ADMIN`.
  - `backend/src/test/java/com/smartshop/modules/shipment/ShipmentIntegrationTest.java`, `docs/07-API-Documentation.md`: Bổ sung 2 integration test mới và cập nhật tài liệu API.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test` (chạy trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 116, Failures: 0, Errors: 0, Skipped: 1** (1 test skipped có sẵn tại `UserRoleIntegrationTest`; `ShipmentIntegrationTest`: 6/6 PASS).
- **Bước tiếp theo**:
  - Task 14.3: Đã hoàn thành.

### Task 14.3 – Customer Shipment Tracking UI (Frontend)

- **Mục tiêu**: Xây dựng giao diện theo dõi vận chuyển cho Customer trong `OrderDetailPage` theo dữ liệu `sellerOrders[].shipment` từ Backend Task 14.2.
- **Thay đổi**:
  - `frontend/src/features/order/components/CustomerShipmentTracking.jsx`: Tạo component hiển thị trạng thái vận chuyển cho từng `SellerOrder`:
    - Khi `shipment === null`: hiển thị trạng thái trung tính **Chưa bàn giao cho đơn vị vận chuyển**, không vẽ timeline giả.
    - Với 5 trạng thái bình thường (`PENDING`, `PICKED_UP`, `IN_TRANSIT`, `OUT_FOR_DELIVERY`, `DELIVERED`): timeline 5 mốc responsive (ngang trên desktop `md+`, dọc trên mobile), làm nổi bật mốc hiện tại, tô màu xanh các mốc đã hoàn thành, trung tính các mốc chưa đạt.
    - Với `FAILED` và `RETURNED`: hiển thị thông báo trạng thái tương ứng (**Giao hàng thất bại**, **Đã hoàn hàng**) mà không giả định bước tiếp theo hay timestamp giả.
    - Bên dưới timeline: chỉ render các trường có dữ liệu (`providerName`, `trackingCode` kèm nút sao chép, `shippedAt`, `deliveredAt`), bỏ qua trường null/rỗng.
  - `frontend/src/features/order/pages/OrderDetailPage.jsx`: Tích hợp `<CustomerShipmentTracking shipment={so.shipment} />` riêng biệt bên trong từng `SellerOrder` card.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 96 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3239 modules, `2.49s`).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử Browser E2E với dữ liệu thực từ Backend đang chạy cho 10 tình huống hiển thị (null shipment, 7 trạng thái `ShipmentStatus`, thiếu field và multi-seller order).
- **Bước tiếp theo**:
  - Task 14.4: Đã hoàn thành.

### Task 14.4 – Seller Shipment Management UI (Frontend)

- **Mục tiêu**: Thay thế ô nhập `providerId` thủ công trên `SellerOrderDetailPage` bằng dropdown chọn đơn vị vận chuyển lấy từ `GET /api/v1/shipping-providers` và hoàn thiện UX bàn giao đơn hàng cho Seller.
- **Thay đổi**:
  - `frontend/src/features/order/api/orderApi.js`: Bổ sung `getShippingProviders()` gọi `GET /api/v1/shipping-providers`.
  - `frontend/src/features/order/pages/SellerOrderDetailPage.jsx`:
    - Thêm `providersQuery` (React Query, `enabled: order?.status === 'PROCESSING'`) tải danh sách ĐVVC `ACTIVE` từ Backend (không hardcode ID/provider).
    - Thay input `providerId` bằng `<select>` hiển thị `{provider.name} ({provider.code})` kèm tùy chọn `-- Không chọn đơn vị vận chuyển --` (`null`), loading skeleton `h-10`, trạng thái lỗi có nút **Thử lại**, và thông báo khi danh sách rỗng.
    - Giữ validation qua `shipOrderSchema`, chuyển `providerId` sang `Number` hoặc `null` trước khi gửi `PUT /api/v1/seller/orders/{id}/ship`, chặn submit lặp bằng `shipMutation.isPending` / `isMutating`, và tự cập nhật cache/hiển thị Shipment card sau khi bàn giao thành công.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 96 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3239 modules, `1.84s`).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử Browser E2E với tài khoản Seller và dữ liệu thực từ Backend đang chạy cho 12 kịch bản thao tác trên `SellerOrderDetailPage`.

### Task 14.5 – Order & Shipment UI/UX Modernization (Customer + Seller + Admin)

- **Mục tiêu**: Đồng bộ và nâng cấp UI/UX toàn bộ luồng Đơn hàng – Vận chuyển cho 3 vai trò `CUSTOMER`, `SELLER`, `ADMIN` trên Frontend, giữ nguyên các thay đổi của Task 14.3/14.4 và không thay đổi Backend/DB/API.
- **Component dùng chung tạo mới**:
  - `frontend/src/features/order/components/TrackingCodeBadge.jsx`: Hiển thị mã vận đơn kèm nút sao chép một chạm.
  - `frontend/src/features/order/components/RecipientInfoCard.jsx`: Card thông tin người nhận, SĐT, địa chỉ và ghi chú khách hàng dùng chung giữa Customer và Seller.
  - `frontend/src/features/order/components/OrderAmountSummary.jsx`: Bảng tổng kết tạm tính, phí vận chuyển, giảm giá và tổng tiền dùng chung.
  - `frontend/src/features/order/components/OrderLifecycleTimeline.jsx`: Timeline 5 bước quy trình xử lý đơn của Seller (`PENDING → CONFIRMED → PROCESSING → SHIPPED → DELIVERED`) kèm trạng thái `CANCELLED`, responsive desktop/mobile.
- **Thay đổi theo vai trò**:
  - **Customer**: `OrdersPage.jsx` (nâng cấp header, hiển thị `ShipmentStatusBadge` + `TrackingCodeBadge` hoặc trạng thái `Chờ bàn giao ĐVVC` theo từng `SellerOrder`, cải thiện nút CTA mobile), `OrderDetailPage.jsx` & `CustomerShipmentTracking.jsx` (tái sử dụng `RecipientInfoCard`, `OrderAmountSummary`, `TrackingCodeBadge`).
  - **Seller**: `SellerOrdersPage.jsx` (đồng bộ header icon + pill tổng đơn), `SellerOrderDetailPage.jsx` (giữ nguyên dropdown ĐVVC từ Task 14.4, thay lưới 4 ô cũ bằng `OrderLifecycleTimeline`, bổ sung `PaymentStatusBadge` ở header, dùng `TrackingCodeBadge`, `RecipientInfoCard`, `OrderAmountSummary`).
  - **Admin**: `AdminShipmentsPage.jsx` (đồng bộ header, hiển thị badge `Shipment #id`, `TrackingCodeBadge` sao chép nhanh và ghi chú nếu có), `AdminCodPaymentsPage.jsx` (đồng bộ header icon).
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 100 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3243 modules, `1.88s`).
- **Chưa xác minh / Lưu ý**:
  - Browser E2E với dữ liệu Backend thực cho 17 tình huống Customer/Seller/Admin: **NOT RUN** (chưa chạy kiểm thử trình duyệt trực tiếp).

### Task 15.1 & 15.2 – Return & Refund Design and Backend Implementation

- **Mục tiêu**: Thiết kế (Task 15.1) và triển khai Backend Return & Refund (Task 15.2) áp dụng cho toàn bộ `SellerOrder` đã `DELIVERED` trong 15 ngày, hỗ trợ khiếu nại 48 giờ, quy trình hàng hoàn `APPROVED → RETURN_SHIPPED → RETURN_RECEIVED → REFUNDED`, hoàn kho có điều kiện và đối soát COD `PAID → REFUNDED`.
- **Thay đổi**:
  - `backend/src/main/resources/db/migration/V4__add_return_requests_table.sql`: Tạo bảng `return_requests` với FK, indexes, check constraint `refund_amount >= 0`.
  - `backend/src/main/java/com/smartshop/modules/returns/entity/*`: `ReturnRequest`, `ReturnRequestStatus`, `ReturnReasonType`.
  - `backend/src/main/java/com/smartshop/modules/returns/repository/ReturnRequestRepository.java`, `SellerOrderRepository.java` (`lockByIdForUpdate` native `FOR UPDATE`), `PaymentRepository.java` (`markRefundedIfPaid`).
  - `backend/src/main/java/com/smartshop/modules/returns/dto/*`, `service/ReturnService.java`, `controller/{CustomerReturnController,SellerReturnController,AdminReturnController}.java`, `SecurityConfig.java`: Đầy đủ API Customer/Seller/Admin, kiểm tra thời hạn 15 ngày / 48 giờ theo `Asia/Ho_Chi_Minh`, che thông tin ngân hàng đối với Seller, chỉ Admin được duyệt hoàn phí ship cho lỗi Shop/vận chuyển, chống trùng lặp và race condition khi nhận hàng hoàn (`restock`) & hoàn tiền (`REFUNDED`).
  - `backend/src/test/java/com/smartshop/modules/returns/ReturnIntegrationTest.java`, `docs/07-API-Documentation.md`: Bổ sung 4 integration test (lifecycle đầy đủ + mask bank + restock, 15 ngày/48 giờ/Admin override, chặn hoàn tiền khi COD chưa `PAID` + multi-store isolation + ownership, concurrency test chống cộng kho/hoàn tiền trùng).
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test` (chạy trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 120, Failures: 0, Errors: 0, Skipped: 1** (1 test skipped có sẵn ở `UserRoleIntegrationTest`; `ReturnIntegrationTest`: 4/4 PASS).
- **Bước tiếp theo**:
  - Task 15.3: Đã hoàn thành.

### Task 15.3 – Frontend Return & Refund (Customer + Seller + Admin)

- **Mục tiêu**: Xây dựng giao diện Đổi trả / Hoàn tiền hoàn chỉnh cho 3 vai trò `CUSTOMER`, `SELLER`, `ADMIN`, tích hợp đầy đủ Backend API Task 15.2 (không gửi `returnShippedAt` từ Frontend, ẩn thông tin ngân hàng ở Seller UI).
- **Thay đổi**:
  - `frontend/src/features/returns/{api/returnApi.js,hooks/useReturns.js,schemas/returnSchema.js,utils/returnFormatters.js}`: API client, TanStack Query hooks, Zod validation và thông báo lỗi theo Backend contract.
  - `frontend/src/features/returns/components/{ReturnStatusBadge.jsx,ReturnTimeline.jsx,CreateReturnDialog.jsx}`: Badge trạng thái 8 giá trị, timeline tiến trình kèm timestamp thực tế và modal tạo yêu cầu trả hàng từ `OrderDetailPage`.
  - **Customer**: `OrderDetailPage.jsx` (nút **Yêu cầu trả hàng** cho `SellerOrder` ở `DELIVERED`), `CustomerReturnsPage.jsx` (`/returns`), `CustomerReturnDetailPage.jsx` (`/returns/:id` với hủy khi `REQUESTED`/`APPROVED` và khiếu nại 48h khi `REJECTED`).
  - **Seller**: `SellerReturnsPage.jsx` (`/seller/returns`), `SellerReturnDetailPage.jsx` (`/seller/returns/:id` với lọc trạng thái, duyệt/từ chối, chọn ĐVVC từ `/shipping-providers` và mã vận đơn chiều về, xác nhận nhận hàng kèm `restock`, không hiển thị thông tin ngân hàng).
  - **Admin**: `AdminReturnsPage.jsx` (`/admin/returns`), `AdminReturnDetailPage.jsx` (`/admin/returns/:id` với xử lý `DISPUTED`, nhận hàng thay Seller, xác nhận hoàn tiền `REFUNDED` kèm `includeShippingFee` cho lỗi Shop/vận chuyển).
  - `frontend/src/routes/AppRouter.jsx`, `frontend/src/components/layout/AppShell.jsx`: Đăng ký route phân quyền và thêm liên kết điều hướng cho cả 3 vai trò.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **PASS** (0 errors, 3 warnings có sẵn trên 113 files).
  - `npm.cmd --prefix frontend run build` (`vite build`): **PASS** (3256 modules, `1.91s`).
- **Chưa xác minh / Lưu ý**:
  - Browser E2E với dữ liệu Backend thực cho các luồng Customer/Seller/Admin: **NOT RUN** (Chrome chưa bật remote debugging để agent kiểm thử trực tiếp trên trình duyệt).

### Task 16.1 – 16.1.4 & 16.2.1 – VNPay Design & Backend Payment Initiation

- **Mục tiêu**: Thiết kế kiến trúc VNPay (`docs/16-VNPay-Integration-Design.md`, ADR-027) và triển khai nền tảng Backend + API khởi tạo giao dịch VNPay (chưa triển khai IPN/Return Verify, Retry, Admin Reconciliation, Scheduled Job và Frontend).
- **Thay đổi**:
  - `backend/src/main/resources/db/migration/V5__add_vnpay_payment_transactions.sql`: Mở rộng `payments.payment_method` (`COD`, `VNPAY`); tạo bảng `payment_transactions` (có `txn_ref` UNIQUE, `expires_at`, trường bằng chứng VNPay và đối soát Admin) và `payment_transaction_items` (snapshot phân bổ tiền theo `SellerOrder`/`Payment`).
  - `backend/src/main/java/com/smartshop/modules/order/{entity/PaymentMethod.java,dto/CheckoutRequest.java,service/CheckoutService.java,repository/OrderRepository.java}`: Thêm `PaymentMethod.VNPAY`, tùy chọn `paymentMethod` khi Checkout (mặc định `COD`), và `lockByIdForUpdate` trên `OrderRepository`.
  - `backend/src/main/java/com/smartshop/modules/payment/*`: `VnPayProperties` (đọc từ biến môi trường `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_PAY_URL`, `VNPAY_RETURN_URL`), `VnPaySigner` (`HMAC-SHA512`, UTF-8, `longValueExact()`, `MessageDigest.isEqual`), `PaymentTransaction`, `PaymentTransactionItem`, `VnPayService`, `VnPayController` (`POST /api/v1/payments/vnpay/create`), `SecurityConfig`.
  - `backend/src/test/java/com/smartshop/modules/payment/{VnPaySignerTest,VnPayInitiationIntegrationTest}.java`, `docs/07-API-Documentation.md`: Unit tests cho Signer và Integration tests cho Checkout COD/VNPAY, multi-store initiation, phân quyền, chặn lặp/đồng thời.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 125, Failures: 0, Errors: 0, Skipped: 1** (`VnPaySignerTest`: 2/2 PASS; `VnPayInitiationIntegrationTest`: 3/3 PASS; 1 test skipped có sẵn tại `UserRoleIntegrationTest`).
- **Chưa xác minh / Lưu ý**:
  - Chưa triển khai và kiểm thử IPN, Return Verify, Retry, Admin Reconciliation, Scheduled Job và kết nối VNPay Sandbox thật.
- **Bước tiếp theo**:
  - Task 16.2.2: Triển khai IPN, Return Verify, Retry, chặn hủy khi `PENDING`, Seller confirm guard, Admin Reconciliation và Scheduled Job hết hạn.

### Task 16.2.1.1 – VNPay Payment Initiation Safety Review

- **Mục tiêu**: Rà soát và khắc phục 2 vấn đề an toàn trong luồng khởi tạo thanh toán VNPay của Task 16.2.1 (phân bổ đủ tiền theo toàn bộ `SellerOrder` còn hiệu lực và xử lý Client IP an toàn, không tin cậy `X-Forwarded-For` tùy tiện).
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/payment/service/VnPayService.java`: Bắt buộc mọi `SellerOrder` chưa `CANCELLED` phải có `Payment` hợp lệ (`PAYMENT_RECORD_MISSING`, `PaymentMethod.VNPAY`, `PaymentStatus.PENDING`, `payment.amount == sellerOrder.totalAmount`), đồng thời kiểm tra tổng phân bổ khớp `PaymentTransaction.amount`; thay thế `sanitizeIp` (tự fallback `127.0.0.1`) bằng `validateClientIp` + `isValidIpLiteral` (chỉ chấp nhận IPv4/IPv6 hợp lệ tối đa 45 ký tự, trả `400 INVALID_CLIENT_IP` nếu thiếu/sai định dạng).
  - `backend/src/main/java/com/smartshop/modules/payment/controller/VnPayController.java`: Bỏ đọc `X-Forwarded-For` tùy tiện (do chưa cấu hình trusted proxy trong `application.properties`), dùng trực tiếp `servletRequest.getRemoteAddr()`.
  - `backend/src/test/java/com/smartshop/modules/payment/VnPayInitiationIntegrationTest.java`: Bổ sung test case cho thiếu `Payment`, `Payment` là `COD`, `Payment` đã `PAID`, đơn multi-store có 1 `SellerOrder` `CANCELLED` + phần còn lại phân bổ đủ tiền, và kiểm tra bỏ qua `X-Forwarded-For` giả mạo.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 126, Failures: 0, Errors: 0, Skipped: 1** (`VnPayInitiationIntegrationTest`: 4/4 PASS; `VnPaySignerTest`: 2/2 PASS; 1 test skipped có sẵn tại `UserRoleIntegrationTest`).
- **Chưa xác minh / Lưu ý**:
  - Giữ nguyên phạm vi Task 16.2.1.1: chưa triển khai IPN, Return Verify, Retry, Admin Reconciliation, Scheduled Job hoặc Frontend; không sửa các Flyway migration đã áp dụng.

### Task 16.2.2a – VNPay IPN & Return Verify (Backend)

- **Mục tiêu**: Triển khai VNPay IPN (`GET /api/v1/payments/vnpay/ipn`) và Return Verify (`GET /api/v1/payments/vnpay/return-verify`) bảo đảm xác minh chữ ký HMAC-SHA512, kiểm tra toàn bộ allocation, idempotency, concurrency safety (`Order → PaymentTransaction` lock) và xử lý IPN đến muộn/mâu thuẫn.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/payment/dto/{VnPayIpnResponse.java,VnPayReturnVerifyResponse.java}`: DTO trả chuẩn `{ "RspCode", "Message" }` cho IPN và DTO chỉ đọc trạng thái DB cho Return Verify.
  - `backend/src/main/java/com/smartshop/modules/payment/repository/PaymentTransactionRepository.java` & `backend/src/main/java/com/smartshop/modules/order/repository/PaymentRepository.java`: Bổ sung `findIdAndOrderIdByTxnRef`, `findLockedById` (`SELECT * ... FOR UPDATE` native tương thích MariaDB `REPEATABLE READ`), `findWithOrderAndUserByTxnRef`, các query cập nhật có điều kiện (`markSucceededIfPending`, `markFailedIfPending`, `markReconciliationRequiredIfStatusIn`, `markVnPayPaidIfPending`).
  - `backend/src/main/java/com/smartshop/modules/payment/service/VnPayService.java`, `VnPayController.java`, `SecurityConfig.java`: Triển khai `handleIpn` (xác minh chữ ký/merchant/currency/amount/allocation, khóa `Order → PaymentTransaction`, atomic rollback, chuyển `RECONCILIATION_REQUIRED` khi late/invalid/conflicting IPN), `verifyReturn` (`@Transactional(readOnly = true)`, kiểm tra chữ ký + quyền sở hữu, chỉ đọc DB), và cấu hình `/api/v1/payments/vnpay/ipn` (`permitAll`) + `/api/v1/payments/vnpay/return-verify` (`CUSTOMER`).
  - `backend/src/test/java/com/smartshop/modules/payment/VnPayIpnAndReturnIntegrationTest.java`: 7 integration tests cho IPN validation, multi-store confirmation, failed IPN, late/cancelled/invalid allocation -> `RECONCILIATION_REQUIRED`, idempotency & conflicting IPN, concurrency (`ExecutorService` + `CountDownLatch`), và Return Verify read-only/auth/ownership.
  - `docs/07-API-Documentation.md`: Cập nhật contract IPN và Return Verify.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 133, Failures: 0, Errors: 0, Skipped: 1** (`VnPayIpnAndReturnIntegrationTest`: 7/7 PASS; `VnPayInitiationIntegrationTest`: 4/4 PASS; `VnPaySignerTest`: 2/2 PASS; 1 test skipped có sẵn tại `UserRoleIntegrationTest`).
- **Chưa xác minh / Lưu ý**:
  - Chưa triển khai Retry payment, Admin Reconciliation API/UI, Scheduled Job hết hạn, Frontend thanh toán và VNPay Sandbox thật qua ngrok/tunnel. Không thêm Flyway migration mới (tận dụng schema V5).

### Task 16.2.2b – VNPay Payment Retry (Backend)

- **Mục tiêu**: Triển khai `POST /api/v1/payments/vnpay/retry` cho phép Customer thanh toán lại đơn hàng VNPay với `txnRef` mới, đóng giao dịch `PENDING` cũ an toàn và tính lại allocation theo các `SellerOrder` còn hiệu lực.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/payment/repository/PaymentTransactionRepository.java`: Bổ sung `findLockedPendingByOrderId` (`SELECT ... FOR UPDATE` native) và `closePendingTransaction` (conditional update `WHERE id = :id AND status = 'PENDING'`).
  - `backend/src/main/java/com/smartshop/modules/payment/service/VnPayService.java`: Tách helper dùng chung `validateAndLockOrderForInitiation`, `buildEligibleAllocations`, `createAndSignTransaction` cho `/create` và `/retry`; triển khai `retryPayment()` tuân thủ thứ tự khóa `Order → PaymentTransaction`, đóng `PENDING` cũ sang `CANCELLED`/`EXPIRED`, tạo `PaymentTransaction` + `PaymentTransactionItem` mới, không sửa snapshot cũ.
  - `backend/src/main/java/com/smartshop/modules/payment/controller/VnPayController.java` & `SecurityConfig.java`: Mở endpoint `POST /api/v1/payments/vnpay/retry` (`ROLE_CUSTOMER`).
  - `backend/src/test/java/com/smartshop/modules/payment/VnPayRetryIntegrationTest.java`: 5 integration tests bao phủ toàn bộ 15 tình huống Retry (sau `FAILED`/`EXPIRED`/`CANCELLED`/`RECONCILED` không `SETTLED_MANUALLY`, đóng `PENDING` còn hạn/hết hạn, loại `SellerOrder` `CANCELLED` khỏi allocation mới, từ chối khi `Order` hủy/quá hạn/`SUCCEEDED`/`RECONCILIATION_REQUIRED`/`SETTLED_MANUALLY`/`Payment` không hợp lệ, 2 Retry đồng thời chỉ còn 1 `PENDING`, và IPN trễ của giao dịch bị đóng đi vào `RECONCILIATION_REQUIRED`).
  - `docs/07-API-Documentation.md`: Cập nhật contract `POST /api/v1/payments/vnpay/retry`.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 139, Failures: 0, Errors: 0, Skipped: 1** (`VnPayRetryIntegrationTest`: 5/5 PASS; `VnPayIpnAndReturnIntegrationTest`: 8/8 PASS; `VnPayInitiationIntegrationTest`: 4/4 PASS; `VnPaySignerTest`: 2/2 PASS; 1 test skipped có sẵn tại `UserRoleIntegrationTest`).
- **Chưa xác minh / Lưu ý**:
  - Chưa triển khai Scheduled Job hết hạn, Admin Reconciliation API/UI, Frontend VNPay, Refund API và kết nối VNPay Sandbox thực. Không thêm Flyway migration mới.

### Task 16.2.2c – VNPay Scheduled Job: Expire Pending Transactions (Backend)

- **Mục tiêu**: Triển khai Scheduled Job tự động chuyển các `PaymentTransaction` VNPay `PENDING` đã quá `expiresAt` (`expiresAt <= now`) sang `EXPIRED`, tuân thủ thứ tự khóa `Order → PaymentTransaction` và đảm bảo idempotency.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/payment/repository/PaymentTransactionRepository.java`: Bổ sung `findDistinctOrderIdsWithExpiredPendingTransactions` (truy vấn `orderId` theo batch) và `expirePendingByOrderId` (conditional update `WHERE order.id = :orderId AND status = 'PENDING' AND expiresAt <= :now`).
  - `backend/src/main/java/com/smartshop/modules/payment/config/VnPaySchedulingConfig.java`, `application.properties`, `src/test/resources/application.properties`: Cấu hình `Clock` bean (`Asia/Ho_Chi_Minh`), `@EnableScheduling` có điều kiện (`app.vnpay.expiration-job.enabled`), `fixed-delay-ms=60000`, `batch-size=100` (tắt auto-tick trong test profile để test chủ động điều khiển bằng `Clock`).
  - `backend/src/main/java/com/smartshop/modules/payment/job/VnPayTransactionExpirationJob.java`: Job định kỳ xử lý từng `Order` trong `TransactionTemplate` độc lập, khóa `Order` trước (`lockByIdForUpdate`) rồi mới cập nhật có điều kiện `PaymentTransaction` (`PENDING → EXPIRED`), không đụng `Order`/`SellerOrder`/`Payment`/`PaymentTransactionItem`.
  - `backend/src/test/java/com/smartshop/modules/payment/VnPayExpirationJobIntegrationTest.java`: 2 integration tests với `Clock.fixed(...)` bao phủ 10 kịch bản (quá hạn, biên `expiresAt == now`, tương lai, `SUCCEEDED`/`FAILED`/`CANCELLED`/`RECONCILIATION_REQUIRED`/`RECONCILED`, chạy lặp 2 lần, không ghi đè giao dịch vừa IPN `SUCCEEDED` hoặc Retry `CANCELLED`, và giữ nguyên `Payment`/`SellerOrder`/`Order`/`PaymentTransactionItem`).
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 141, Failures: 0, Errors: 0, Skipped: 1** (`VnPayExpirationJobIntegrationTest`: 2/2 PASS; `VnPayRetryIntegrationTest`: 5/5 PASS; `VnPayIpnAndReturnIntegrationTest`: 8/8 PASS; `VnPayInitiationIntegrationTest`: 4/4 PASS; `VnPaySignerTest`: 2/2 PASS; 1 test skipped có sẵn tại `UserRoleIntegrationTest`).
- **Chưa xác minh / Lưu ý**:
  - Đúng phạm vi Task 16.2.2c: chưa triển khai Job tự động hủy `Order`/`SellerOrder` sau 30 phút (hoàn kho/hoàn voucher), Admin Reconciliation API/UI, Frontend VNPay, hoặc Refund API. Không thêm Flyway migration mới.

### Task 16.2.2d – VNPay Order Expiration: Auto Cancel Unpaid SellerOrders (Backend)

- **Mục tiêu**: Triển khai Scheduled Job tự động hủy các `SellerOrder` VNPay `PENDING` khi `Order` cha vượt quá `order_payment_deadline` (`Order.createdAt + 30 phút`), hoàn tồn kho, hủy `Payment` `PENDING`, giải phóng voucher `STORE`/`PLATFORM` và đồng bộ trạng thái `Order` cha.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/order/repository/OrderRepository.java`: Bổ sung `findExpiredVnPayOrderIds` lọc `Order` VNPay quá hạn có `SellerOrder` `PENDING` và `Payment` `VNPAY`/`PENDING` (không động tới `COD`).
  - `backend/src/main/java/com/smartshop/modules/order/service/OrderService.java`: Bổ sung `cancelExpiredUnpaidSellerOrders()` tái sử dụng logic hoàn tồn kho tăng dần theo `variantId`, `paymentRepository.cancelPendingPayment`, `releaseVoucherUsages` (`STORE` theo từng `SellerOrder`, `PLATFORM` chỉ khi toàn bộ `SellerOrder` đã `CANCELLED`) và `recalculateParentOrderStatus`.
  - `backend/src/main/java/com/smartshop/modules/payment/job/VnPayOrderExpirationJob.java`, `application.properties`, `src/test/resources/application.properties`: Job độc lập chạy theo `Clock` (`Asia/Ho_Chi_Minh`), xử lý từng `Order` trong `TransactionTemplate` riêng theo thứ tự khóa `Order → PaymentTransaction → SellerOrder/Payment`, đóng `PENDING` đã quá `expiresAt` sang `EXPIRED` trước khi kiểm tra chặn (`PENDING` còn hạn, `SUCCEEDED`, `RECONCILIATION_REQUIRED`, `RECONCILED/SETTLED_MANUALLY`, `Payment PAID`).
  - `backend/src/test/java/com/smartshop/modules/payment/VnPayOrderExpirationJobIntegrationTest.java`: 5 integration tests bao phủ 20 kịch bản (quá hạn 30p, chưa quá hạn, bỏ qua COD, chặn `SUCCEEDED`/`RECONCILIATION_REQUIRED`/`SETTLED_MANUALLY`/`PENDING` còn hạn/`Payment PAID`, cho phép sau `REFUNDED_TO_CUSTOMER`/`DUPLICATE_OR_INVALID`, đóng `PENDING` quá hạn + IPN trễ vào `RECONCILIATION_REQUIRED`, hủy một phần `SellerOrder`, giải phóng voucher `STORE` & `PLATFORM` đúng 1 lần, hoàn kho 1 lần, 2 worker đồng thời và cô lập lỗi batch).
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 146, Failures: 0, Errors: 0, Skipped: 1** (`VnPayOrderExpirationJobIntegrationTest`: 5/5 PASS; toàn bộ test VNPay, Order, Voucher, Return đều PASS; 1 test skipped có sẵn tại `UserRoleIntegrationTest`).
- **Chưa xác minh / Lưu ý**:
  - Chưa triển khai Admin Reconciliation API/UI, Frontend VNPay, Refund API hoặc kết nối VNPay Sandbox thực. Không thêm Flyway migration mới.

### Task 16.2.3 – Admin Reconciliation MVP (Backend)

- **Mục tiêu**: Triển khai 3 Backend API cho `ROLE_ADMIN` xem danh sách, xem chi tiết và đối soát các giao dịch VNPay `RECONCILIATION_REQUIRED` theo 3 outcome `SETTLED_MANUALLY`, `REFUNDED_TO_CUSTOMER`, `DUPLICATE_OR_INVALID`.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/payment/dto/{AdminReconcileTransactionRequest,AdminReconciliationSummaryResponse,AdminReconciliationAllocationResponse,AdminReconciliationDetailResponse}.java`: DTO request/response đối soát Admin (không trả Entity trực tiếp).
  - `backend/src/main/java/com/smartshop/modules/payment/repository/{PaymentTransactionRepository,PaymentTransactionItemRepository}.java`: Bổ sung `findOrderIdById`, `findDetailedById`, `findForAdminReconciliation` (phân trang, lọc `status`/`orderId`/`keyword`), `reconcileIfReconciliationRequired` (conditional update `WHERE status = 'RECONCILIATION_REQUIRED'`), và `findDetailedByTransactionId` (JOIN FETCH `SellerOrder`, `Store`, `Payment`).
  - `backend/src/main/java/com/smartshop/modules/payment/service/AdminPaymentReconciliationService.java` & `controller/AdminPaymentReconciliationController.java`: Triển khai `GET /api/v1/admin/payments/reconciliation`, `GET /api/v1/admin/payments/transactions/{id}`, `PUT /api/v1/admin/payments/transactions/{id}/reconcile`; khóa theo thứ tự `Order → PaymentTransaction → SellerOrder/Payment`, lấy Admin ID từ `SecurityContext`, xác minh toàn bộ allocation khi `SETTLED_MANUALLY` (`SellerOrder == PENDING`, `Payment == VNPAY + PENDING`, khớp số tiền) và giữ nguyên bằng chứng VNPay + `SellerOrder = PENDING`.
  - `backend/src/test/java/com/smartshop/modules/payment/AdminPaymentReconciliationIntegrationTest.java`: 6 integration tests cho phân quyền (`ADMIN` vs `CUSTOMER`/`SELLER`/anonymous), danh sách/lọc/chi tiết, `SETTLED_MANUALLY`, từ chối & rollback khi `SellerOrder CANCELLED` / `Payment` không `PENDING` / lệch allocation, `REFUNDED_TO_CUSTOMER` & `DUPLICATE_OR_INVALID` không đánh dấu `PAID`, chặn đối soát lại, và 2 Admin xử lý đồng thời.
  - `docs/07-API-Documentation.md`: Cập nhật 3 endpoint Admin Reconciliation.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 152, Failures: 0, Errors: 0, Skipped: 1** (`AdminPaymentReconciliationIntegrationTest`: 6/6 PASS; toàn bộ các test VNPay/Order/Return/Voucher khác đều PASS; 1 test skipped có sẵn tại `UserRoleIntegrationTest`).
- **Chưa xác minh / Lưu ý**:
  - Chưa triển khai Frontend Admin Reconciliation, Refund API hoặc kết nối VNPay Sandbox thực. Không thêm Flyway migration mới (dùng schema V5).

### Task FE 1 – Admin Payment Reconciliation UI (Frontend)

- **Mục tiêu**: Triển khai giao diện Admin đối soát thanh toán VNPay (`AdminReconciliationPage`, `AdminReconciliationDetailPage`, `ReconcileTransactionDialog`) tích hợp với 3 API Backend của Task 16.2.3.
- **Thay đổi**:
  - `frontend/src/features/payment/api/reconciliationApi.js`, `hooks/useReconciliation.js`, `schemas/reconciliationSchema.js`, `utils/reconciliationFormatters.js`: API client (`GET /admin/payments/reconciliation`, `GET /admin/payments/transactions/{id}`, `PUT /admin/payments/transactions/{id}/reconcile`), TanStack Query hooks, Zod validation cho 3 outcome (`SETTLED_MANUALLY`, `REFUNDED_TO_CUSTOMER`, `DUPLICATE_OR_INVALID`), và error mapping.
  - `frontend/src/features/payment/components/{ReconciliationStatusBadge,ReconcileTransactionDialog}.jsx`: Badge trạng thái/outcome, modal đối soát 2 bước xác nhận với form động theo từng outcome, cảnh báo nghiệp vụ, `useReducedMotion()`, Escape-to-close và accessibility.
  - `frontend/src/features/payment/pages/{AdminReconciliationPage,AdminReconciliationDetailPage}.jsx`: Trang danh sách (3 thẻ tóm tắt từ dữ liệu API thật, lọc theo trạng thái/tìm kiếm `txnRef`/`orderCode`/lọc `orderId`, bảng desktop + card mobile, skeleton/empty/error/retry, phân trang) và trang chi tiết (thông tin giao dịch VNPay, đơn hàng & khách hàng, kết quả đối soát, bảng phân bổ `SellerOrder`/`Store`/`Payment`).
  - `frontend/src/routes/AppRouter.jsx` & `frontend/src/components/layout/AppShell.jsx`: Đăng ký route `/admin/payments/reconciliation`, `/admin/payments/transactions/:id` (`ProtectedRoute allowedRoles={['ADMIN']}`) và link điều hướng "Đối soát VNPay" trong Admin navbar.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 3 warnings có sẵn ở file khác (0 warnings trong code mới).
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`dist/` built in 1.83s).
- **Chưa xác minh / Lưu ý**:
  - Chưa kiểm tra trực tiếp trên Chrome do Chrome remote debugging (`DevToolsActivePort`) chưa được bật tại thời điểm chạy; chưa cài thêm thư viện ngoài.

### Task FE 2 – Customer VNPay Payment UI (Frontend)

- **Mục tiêu**: Triển khai giao diện thanh toán VNPay cho Customer: chọn `COD`/`VNPAY` khi Checkout, khởi tạo giao dịch & chuyển hướng sang cổng VNPay, trang Return Verify chỉ đọc kết quả từ Backend (`/payment/vnpay-return`), thanh toán lại (Retry) và cập nhật trang Đơn mua / Chi tiết đơn hàng.
- **Thay đổi**:
  - `frontend/src/features/payment/api/vnpayApi.js`, `hooks/useVnPay.js`, `utils/vnpayFormatters.js`: Tích hợp `POST /payments/vnpay/create`, `POST /payments/vnpay/retry`, `GET /payments/vnpay/return-verify` (hỗ trợ short polling khi `pendingConfirmation` tối đa 5 lần) và mapping mã lỗi VNPay.
  - `frontend/src/features/payment/pages/VnPayReturnPage.jsx` & `routes/AppRouter.jsx`: Trang `/payment/vnpay-return` (`ROLE_CUSTOMER`) gửi toàn bộ query `vnp_*` lên Backend xác minh, hiển thị trạng thái `SUCCEEDED`, `PENDING`, `FAILED`/`EXPIRED`/`CANCELLED` (kèm nút Retry), `RECONCILIATION_REQUIRED`, `RECONCILED`; tuyệt đối không tự đánh dấu `PAID` từ query URL trình duyệt.
  - `frontend/src/features/order/pages/CheckoutPage.jsx`: Bổ sung chọn phương thức thanh toán `COD` / `VNPAY`, giữ nguyên luồng COD, gọi `createPayment` và chuyển hướng `paymentUrl` khi chọn `VNPAY` (nếu tạo URL lỗi vẫn hiển thị `placedOrder` kèm nút khởi tạo lại để không mất đơn).
  - `frontend/src/features/order/components/OrderStatusBadge.jsx`, `OrdersPage.jsx`, `OrderDetailPage.jsx`: Hiển thị đúng `COD • ...` / `VNPAY • ...` theo `paymentMethod`, bổ sung card thao tác `Thanh toán VNPay` (`/create`) và `Thanh toán lại (Retry)` (`/retry`) trên `OrderDetailPage` khi đơn có `Payment` `VNPAY` + `PENDING`.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 3 warnings có sẵn ở file khác (0 warnings trong code mới/sửa).
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`dist/` built in 1.85s).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy kiểm thử trình duyệt trực tiếp (Chrome remote debugging chưa bật) và chưa test chuyển hướng thanh toán thật với VNPay Sandbox qua Internet. Không sửa Backend hay API contract.

### MEDIA-02 – Database Migration V6 (Media Management) (01/12/2026)

- **Mục tiêu**: Tạo Flyway migration `V6__add_media_management.sql` triển khai 3 bảng `media_files`, `media_links`, `media_delete_outbox` theo thiết kế SQL V6 đã được phê duyệt của `MEDIA-01`, kiểm tra tương thích với `V1`–`V5` trên `smartshop_test` mà không tác động `smartshop_dev`.
- **Thay đổi**:
  - `backend/src/main/resources/db/migration/V6__add_media_management.sql` *(tạo mới)*: Tạo 3 bảng `InnoDB` (`media_files`, `media_links`, `media_delete_outbox`) kèm đầy đủ PK, FK (`fk_media_files_owner -> users(id)`, `fk_media_links_media -> media_files(id)`, `fk_media_outbox_media -> media_files(id)`), unique/composite indexes (`uk_media_files_storage_key`, `idx_media_files_status_expires`, `idx_media_files_owner_status_created`, `uk_media_links_target`, `idx_media_links_entity_order`, `uk_media_outbox_media`, `idx_media_outbox_pending`, `idx_media_outbox_processing_lease`) và `CHECK` constraints (`chk_media_files_size`, `chk_media_links_order`, `chk_media_outbox_retry`). Không dùng `CREATE DATABASE` hay `USE`.
  - `SMARTSHOP_MEDIA_REVIEW_ROADMAP.md` *(cập nhật)*: Ghi nhận trạng thái `MEDIA-01` và kết quả hoàn thành phần DB Migration V6 của `MEDIA-02` vào bảng nhật ký & checklist tiến độ.
  - `docs/10-Progress-Log.md` *(cập nhật)*: Ghi nhận nhật ký thực hiện `MEDIA-02 – Database Migration V6`.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 1, Failures: 0, Errors: 0, Skipped: 0**; Flyway `DbValidate` xác nhận 6 migrations hợp lệ, `DbMigrate` nâng `smartshop_test` từ v5 lên v6 (`6 - add media management`).
  - `C:\xampp\mysql\bin\mysql.exe -u root smartshop_test -e "SELECT installed_rank, version, description, success ...; SHOW CREATE TABLE ...;"`: **PASS** — `flyway_schema_history` ghi nhận các rank `1`–`6` đều `success = 1`; `SHOW CREATE TABLE` xác nhận đủ cột, FK, index, `CHECK` constraints và `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci` trên cả 3 bảng.
- **Chưa xác minh / Lưu ý**:
  - Chỉ chạy `BackendApplicationTests` để xác minh Flyway V6 và khởi động Spring context; chưa chạy toàn bộ backend test suite và chưa đụng `smartshop_dev`.
  - Đúng phạm vi DB-only của lượt này: chưa triển khai phần Java Backend Media của `MEDIA-02` (JPA entities, repositories, `StorageProvider` / Cloudflare R2 client, `MediaService`, controllers, cleanup/outbox jobs) và chưa sửa `V1`–`V5` hay thêm dependency.
- **Trạng thái task tiếp theo**: Tiếp tục phần **Java Backend Media** của `MEDIA-02` (Entities, Repositories, R2 `StorageProvider`, `MediaService`, Controllers, Tests), sau đó chuyển sang `MEDIA-03` (Xóa an toàn và cleanup).

### MEDIA-03A – Backend Media Architecture Audit (01/12/2026)

- **Mục tiêu**: Khảo sát kiến trúc Backend hiện tại (module/package, JPA mapping, Security/JWT, Exception/ApiResponse, Config/.env, Scheduling/Locking, Dependencies, Entities liên quan) để chuẩn bị triển khai Java Backend Media Foundation với Cloudflare R2 và `StorageProvider` abstraction (chỉ đọc, chưa chỉnh sửa code hay thêm dependency).
- **Kết quả khảo sát chính**:
  - **Module & Package**: Modular Monolith tại `com.smartshop.modules.<domain>.{controller,service,repository,entity,dto,config,job,exception}` và `com.smartshop.common.{exception,response,util}`, `com.smartshop.security`.
  - **JPA & Transaction**: `spring.jpa.hibernate.ddl-auto=none`, dùng explicit `@Table`/`@Column`/`@ForeignKey`/`@Enumerated(EnumType.STRING)`, `Long` cho `BIGINT`, `LocalDateTime` cho `DATETIME(3)`, `@PrePersist`/`@PreUpdate`; Service dùng `@Transactional` / `TransactionTemplate` + pessimistic lock (`lockByIdForUpdate`) + conditional JPQL/SQL update.
  - **Security & Ownership**: Stateless JWT (`JwtAuthenticationFilter`), `@EnableMethodSecurity`, `SecurityConfig` phân quyền theo path/role; Controller nhận `@AuthenticationPrincipal CustomUserDetails` (`getUserId()`); Seller scope tra qua `StoreRepository.findByUserId(userId)`.
  - **Exception, ApiResponse & Validation**: Chuẩn `ApiResponse<T>` (`ok`, `error`, `validationError`), `GlobalExceptionHandler` xử lý `BusinessException`, `MethodArgumentNotValidException`, `AccessDeniedException`, `AuthenticationException`, `Exception`.
  - **Config & Secrets**: `application.properties` import `.env` (`optional:file:.env[.properties],optional:file:../.env[.properties]`), dùng `@ConfigurationProperties(prefix = "app...")` (ví dụ `GeminiProperties` override `toString()` để không lộ secret). Chưa cấu hình `spring.servlet.multipart.max-file-size` / `max-request-size` (cần nâng lên >= 50MB cho video khi triển khai).
  - **Scheduling & Locking**: Đã có `@EnableScheduling` + `Clock` (`Asia/Ho_Chi_Minh`) + `TransactionTemplate` + conditional update + batch size trong `VnPaySchedulingConfig` / `VnPayTransactionExpirationJob`.
  - **Dependencies**: `backend/pom.xml` (Spring Boot `4.1.3`, Java `21`) chưa có AWS SDK S3 (`software.amazon.awssdk:s3`) hay HTTP client cho R2.
  - **Entities liên quan**: `User.avatarUrl`, `Store.logoUrl`, `ProductImage` (`product_images`), `OrderItem.productImage`, `ReturnRequest.evidenceUrls`. Chưa có `MediaFile`, `MediaLink`, `MediaDeleteOutbox`.
- **Trạng thái task tiếp theo**: Chờ review kiến trúc đề xuất (`com.smartshop.modules.media`, 3 JPA entities V6, `StorageProvider` + `CloudflareR2StorageProvider`, kế hoạch triển khai `MEDIA-03B` -> `MEDIA-03E`) trước khi viết code. Chưa triển khai Java Media code.

### MEDIA-03B – Dependencies, Config & Core Entities/Repositories (01/12/2026)

- **Mục tiêu**: Bổ sung AWS SDK S3 v2, cấu hình `MediaR2Properties`/`MediaUploadProperties`/multipart (5MB ảnh, 50MB video), ánh xạ 3 bảng V6 thành JPA Entities/Enums và tạo 3 Repositories cơ bản; đảm bảo Spring context khởi động khi chưa có R2 credentials và kiểm tra mapping trên `smartshop_test`.
- **Thay đổi**:
  - `backend/pom.xml`: Thêm `<dependencyManagement>` `software.amazon.awssdk:bom:2.29.52` và dependency `software.amazon.awssdk:s3`.
  - `backend/src/main/resources/application.properties`: Cấu hình `spring.servlet.multipart.max-file-size=50MB`, `max-request-size=55MB`, nhóm `app.media.r2.*` (`enabled=false`, credentials mặc định rỗng) và `app.media.upload.*`.
  - `backend/src/main/java/com/smartshop/modules/media/config/{MediaR2Properties,MediaUploadProperties}.java`: `@ConfigurationProperties` binding cho R2 (override `toString()` tránh lộ secret) và quy tắc upload/TTL/quota.
  - `backend/src/main/java/com/smartshop/modules/media/entity/{StorageProviderType,MediaVisibility,MediaPurpose,MediaType,MediaStatus,MediaEntityType,MediaDeleteOutboxStatus}.java`: 7 enums dùng `EnumType.STRING`.
  - `backend/src/main/java/com/smartshop/modules/media/entity/{MediaFile,MediaLink,MediaDeleteOutbox}.java`: Mapping chính xác 3 bảng V6 (`media_files`, `media_links`, `media_delete_outbox`), `Long` + `GenerationType.IDENTITY`, `LocalDateTime`, `uploadToken`, `claimToken`, `lockedUntil`, `lockedBy`, không thêm cascade delete.
  - `backend/src/main/java/com/smartshop/modules/media/repository/{MediaFileRepository,MediaLinkRepository,MediaDeleteOutboxRepository}.java`: Repository queries cơ bản; `findAllByIdInForUpdateOrderByIdAsc` dùng native `FOR UPDATE` để tương thích MariaDB.
  - `backend/src/test/java/com/smartshop/modules/media/MediaPersistenceIntegrationTest.java`: Kiểm tra Spring context khi không có R2 credentials, binding properties, persist/query 3 entities V6 trên `smartshop_test`.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 3, Failures: 0, Errors: 0, Skipped: 0** (`BackendApplicationTests`: 1/1 PASS; `MediaPersistenceIntegrationTest`: 2/2 PASS; Flyway validate V1–V6 PASS).
- **Chưa xác minh / Lưu ý**:
  - Chỉ chạy `BackendApplicationTests` và `MediaPersistenceIntegrationTest`; chưa chạy toàn bộ backend test suite và chưa đụng `smartshop_dev`.
  - Đúng phạm vi `MEDIA-03B`: chưa tạo `S3Client`/`S3Presigner`, `StorageProvider`, `CloudflareR2StorageProvider`, `MediaService`, `MediaController`, background jobs hay sửa `SecurityConfig`.
- **Trạng thái task tiếp theo**: Chờ review `MEDIA-03B` trước khi triển khai **MEDIA-03C** (`StorageProvider` & `CloudflareR2StorageProvider`).

### MEDIA-03C – StorageProvider & Cloudflare R2 Adapter (01/12/2026)

- **Mục tiêu**: Xây dựng abstraction `StorageProvider` độc lập AWS SDK và triển khai `CloudflareR2StorageProvider` (2 bucket Public/Private, region `auto`, path-style access, timeout 5 phút, delete idempotent) kèm cấu hình Bean fail-fast khi `app.media.r2.enabled=false`.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/storage/{StorageProvider,StoragePutRequest,StoragePutResult,StorageObjectMetadata,MediaStorageException}.java`: Interface và DTO trung lập, không lộ `S3Client`/`S3Presigner` ra tầng nghiệp vụ.
  - `backend/src/main/java/com/smartshop/modules/media/storage/CloudflareR2StorageProvider.java`: Triển khai `putObject` (đóng `InputStream` qua `try-with-resources`, timeout 5 phút, metadata/contentType), `deleteObject` (idempotent với `NoSuchKeyException` và HTTP 404), `generatePresignedGetUrl` (dùng `S3Presigner` + TTL), `buildPublicUrl` (`publicBaseUrl` + `storageKey`), `headObject`, không log credentials/query signature.
  - `backend/src/main/java/com/smartshop/modules/media/storage/UnconfiguredStorageProvider.java` & `config/MediaStorageConfig.java`: Khi `app.media.r2.enabled=true` mới khởi tạo `S3Client`/`S3Presigner`/`CloudflareR2StorageProvider`; khi `false` (mặc định test) nạp `UnconfiguredStorageProvider` để Spring context khởi động bình thường nhưng fail-fast (`503 MEDIA_STORAGE_NOT_CONFIGURED`) nếu có lời gọi storage thực tế.
  - `backend/src/test/java/com/smartshop/modules/media/storage/CloudflareR2StorageProviderTest.java` & `MediaPersistenceIntegrationTest.java`: Unit tests mock `S3Client`/`S3Presigner` (chọn bucket Public/Private, public URL, presigned URL TTL, metadata/contentType + đóng stream, delete idempotent, lỗi R2/kết nối) và kiểm tra Spring context fail-fast khi R2 disabled.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 9, Failures: 0, Errors: 0, Skipped: 0** (`BackendApplicationTests`: 1/1 PASS; `MediaPersistenceIntegrationTest`: 2/2 PASS; `CloudflareR2StorageProviderTest`: 6/6 PASS).
- **Chưa xác minh / Lưu ý**:
  - Test adapter chạy bằng Mockito mock `S3Client`/`S3Presigner`, chưa test kết nối trực tiếp tới Cloudflare R2 thật.
  - Đúng phạm vi `MEDIA-03C`: chưa tạo `MediaService`, `MediaController`, upload 2 pha, attach/detach hay cleanup/outbox jobs.
- **Trạng thái task tiếp theo**: Chờ review `MEDIA-03C` trước khi triển khai **MEDIA-03D** (`MediaValidationService`, `MediaService`, `MediaController`, `SecurityConfig` & integration tests).

### MEDIA-03C-FIX – Align Private Signed URL TTL (01/12/2026)

- **Mục tiêu**: Đồng bộ TTL mặc định cho Private signed URL về `600` giây (10 phút) theo quyết định đã duyệt trong `SMARTSHOP_MEDIA_REVIEW_ROADMAP.md`, vẫn giữ khả năng truyền TTL tường minh từ caller.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/config/MediaR2Properties.java`: Đổi mặc định `signedUrlTtlSeconds` từ `300` thành `600`.
  - `backend/src/main/resources/application.properties`: Đổi `app.media.r2.signed-url-ttl-seconds=${R2_SIGNED_URL_TTL_SECONDS:600}`. (`.env.example` hiện chưa khai báo nhóm biến `R2_*` nên không cần sửa).
  - `backend/src/test/java/com/smartshop/modules/media/storage/CloudflareR2StorageProviderTest.java`: Cập nhật test xác nhận khi truyền `ttl = null`, `S3Presigner` sử dụng `Duration.ofSeconds(600)`, đồng thời vẫn kiểm tra trường hợp truyền TTL tường minh (`120s`).
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 9, Failures: 0, Errors: 0, Skipped: 0** (`BackendApplicationTests`: 1/1 PASS; `MediaPersistenceIntegrationTest`: 2/2 PASS; `CloudflareR2StorageProviderTest`: 6/6 PASS).
- **Trạng thái task tiếp theo**: Sẵn sàng chờ review để chuyển sang **MEDIA-03D**.

### MEDIA-03D1 – Media Upload Core (01/12/2026)

- **Mục tiêu**: Triển khai luồng upload ảnh/video dùng chung (`POST /api/v1/media/upload`) với validation magic bytes/MIME/size, sinh SHA-256 khi stream, khóa `users` kiểm tra quota tạm (20 file / 150 MB), và transaction hai pha (Phase 1 `UPLOADING` -> Upload R2 ngoài DB TX -> Phase 2 `PENDING_ATTACH` + xử lý lỗi/outbox).
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/user/repository/UserRepository.java`: Bổ sung `lockByIdForUpdate` (`SELECT * FROM users WHERE id = :id FOR UPDATE`).
  - `backend/src/main/java/com/smartshop/modules/media/repository/MediaFileRepository.java`: Bổ sung `markPendingAttachIfUploading` và `markPendingDeleteIfUploading` (conditional updates theo `id`, `status = 'UPLOADING'`, `upload_token`).
  - `backend/src/main/java/com/smartshop/common/exception/GlobalExceptionHandler.java`: Bổ sung handler `MaxUploadSizeExceededException` (`413 CONTENT_TOO_LARGE`, mã `MEDIA_FILE_TOO_LARGE`).
  - `backend/src/main/java/com/smartshop/modules/media/service/{MediaValidationService,CountingDigestInputStream,MediaService}.java` & `dto/MediaUploadResponse.java` & `controller/MediaController.java`: Triển khai kiểm tra magic bytes (JPG/PNG/WebP/MP4/WebM), đối chiếu MIME khai báo, giới hạn 5MB/50MB, sanitize tên file, sinh `storageKey` bằng UUID, Backend quyết định `visibility` theo `purpose`, stream qua `CountingDigestInputStream` tính SHA-256, lease guard `now < expiresAt - 5m`, two-phase transaction via `TransactionTemplate`, best-effort delete + outbox fallback khi R2 hoặc Phase 2 lỗi.
  - `backend/src/test/java/com/smartshop/modules/media/service/MediaValidationServiceTest.java` & `MediaUploadIntegrationTest.java`: Unit & integration tests (MockMvc + `@MockitoBean StorageProvider` trên `smartshop_test`) bao phủ toàn bộ 11 kịch bản bắt buộc.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaUploadIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 18, Failures: 0, Errors: 0, Skipped: 0** (`BackendApplicationTests`: 1/1, `MediaPersistenceIntegrationTest`: 2/2, `CloudflareR2StorageProviderTest`: 6/6, `MediaValidationServiceTest`: 3/3, `MediaUploadIntegrationTest`: 6/6).
- **Chưa xác minh / Lưu ý**:
  - Chưa chạy toàn bộ backend test suite ngoài nhóm Media + `BackendApplicationTests`, và `StorageProvider` được mock trong test (chưa test upload thật lên Cloudflare R2).
  - Đúng phạm vi `MEDIA-03D1`: chưa triển khai attach/detach, private signed URL endpoint, cleanup/outbox scheduled jobs hay frontend UI.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03D1** trước khi triển khai **MEDIA-03D2 / MEDIA-03E** (attach/detach, access-url, cleanup & delete outbox jobs).

### MEDIA-03D1-FIX – Upload Core Review Fixes (01/12/2026)

- **Mục tiêu**: Khắc phục 3 điểm từ code review `MEDIA-03D1`: kiểm tra tương thích `MediaPurpose` và `MediaType`, hoàn tất vòng đời cleanup `DELETED` / `PENDING_DELETE` + outbox (bảo vệ `ATTACHED`/`RETAINED`), và xử lý HTTP 400 cho lỗi tham số request.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaValidationService.java`: Bổ sung `validatePurposeCompatibility` (`USER_AVATAR`, `STORE_LOGO`, `STORE_COVER`, `PRODUCT_IMAGE` chỉ `IMAGE`; `PRODUCT_REVIEW`, `STORE_REVIEW`, `RETURN_EVIDENCE` cho phép `IMAGE` hoặc `VIDEO`; lỗi trả `400 MEDIA_PURPOSE_TYPE_MISMATCH`). Giữ nguyên quy tắc visibility.
  - `backend/src/main/java/com/smartshop/modules/media/repository/MediaFileRepository.java` & `service/MediaService.java`: Bổ sung `markDeletedIfUploading`, `markDeletedIfPendingDelete`; hoàn tất cleanup:
    - Aborted trước R2 -> `DELETED` trực tiếp (`markUploadAbortedWithoutOutbox`).
    - R2 transfer hoặc Phase 2 lỗi: bỏ qua cleanup nếu `MediaFile` đã là `ATTACHED` hoặc `RETAINED`; ngược lại best-effort `deleteObject` -> thành công thì chuyển `DELETED`, thất bại thì chuyển `PENDING_DELETE` và tạo `MediaDeleteOutbox(PENDING)` idempotent.
  - `backend/src/main/java/com/smartshop/common/exception/GlobalExceptionHandler.java`: Bổ sung `@ExceptionHandler` cho `MissingServletRequestParameterException`, `MissingServletRequestPartException`, `MethodArgumentTypeMismatchException` trả HTTP `400 BAD_REQUEST` theo `ApiResponse`.
  - `backend/src/test/java/com/smartshop/modules/media/service/MediaValidationServiceTest.java` & `MediaUploadIntegrationTest.java`: Bổ sung tests từ chối video cho avatar/store logo/product image, cho phép video cho review/return evidence, kiểm tra R2 delete thành công -> `DELETED`, R2 delete thất bại -> `PENDING_DELETE` + outbox `PENDING`, không xóa `ATTACHED`/`RETAINED`, và HTTP 400 khi thiếu/sai `purpose`.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaUploadIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 21, Failures: 0, Errors: 0, Skipped: 0** (`BackendApplicationTests`: 1/1, `MediaPersistenceIntegrationTest`: 2/2, `CloudflareR2StorageProviderTest`: 6/6, `MediaValidationServiceTest`: 4/4, `MediaUploadIntegrationTest`: 8/8).
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03D1-FIX** trước khi triển khai **MEDIA-03D2 / MEDIA-03E**.

### MEDIA-03D1-FIX2 – Fail-safe Cleanup Protection (01/12/2026)

- **Mục tiêu**: Đảm bảo mọi đường cleanup upload failure trong `MediaService` đều fail-closed khi kiểm tra/claim trạng thái DB lỗi, dùng conditional update để tránh race condition giữa check và delete, và bảo toàn trạng thái recovery khi DB cập nhật `PENDING_DELETE -> DELETED` thất bại sau khi R2 delete thành công.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaService.java`: Thống nhất `cleanupAfterFailedTransfer()` và `bestEffortDeleteAndEnqueueIfNeeded()` qua `cleanupFailedUploadSafely()` và `claimPendingDeleteFailClosed()` (claim nguyên tử `UPLOADING` khớp `upload_token` sang `PENDING_DELETE` trước khi gọi `storageProvider.deleteObject(...)`; nếu DB lỗi thì fail-closed, tuyệt đối không gọi R2 delete; nếu trạng thái là `ATTACHED` hoặc `RETAINED` thì bỏ qua). Khi R2 delete thành công, `finalizeDeletedAfterStorageCleanup()` dùng `markDeletedIfPendingDelete`; nếu bước này lỗi DB thì giữ nguyên `PENDING_DELETE`, ghi log recovery rõ ràng và gắn suppressed exception (không tạo trạng thái `DELETED` giả).
  - `backend/src/test/java/com/smartshop/modules/media/service/MediaServiceCleanupFailSafeTest.java` *(tạo mới)*: 3 unit tests cho fail-closed khi DB lookup/claim lỗi, bảo vệ `ATTACHED`/`RETAINED` khi transfer failure, và recovery khi DB update thất bại sau R2 delete thành công.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 24, Failures: 0, Errors: 0, Skipped: 0** (`BackendApplicationTests`: 1/1, `MediaPersistenceIntegrationTest`: 2/2, `CloudflareR2StorageProviderTest`: 6/6, `MediaValidationServiceTest`: 4/4, `MediaServiceCleanupFailSafeTest`: 3/3, `MediaUploadIntegrationTest`: 8/8).
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03D1-FIX2** trước khi triển khai **MEDIA-03D2 / MEDIA-03E**.

### MEDIA-03D1-FIX3 – Persist Cleanup Intent Before R2 Delete (01/12/2026)

- **Mục tiêu**: Đóng khoảng trống crash-recovery trong `MediaService`: gộp claim `UPLOADING -> PENDING_DELETE` và tạo `MediaDeleteOutbox(PENDING)` vào cùng một DB transaction trước khi gọi `storageProvider.deleteObject(...)`, tự động vá nếu gặp `PENDING_DELETE` thiếu outbox, và cập nhật outbox nhất quán theo kết quả R2.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/repository/MediaDeleteOutboxRepository.java`: Bổ sung `markDoneIfPending` và `recordFailureIfPending` (conditional update theo `id` và `status = 'PENDING'`).
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaService.java`:
    - `claimCleanupIntentFailClosed()`: trong cùng 1 transaction, claim `UPLOADING` (khớp `upload_token`) -> `PENDING_DELETE` và lưu `MediaDeleteOutbox(PENDING)` trước khi gọi R2; sửa `PENDING_DELETE` thiếu outbox; fail-closed khi DB lỗi; bảo vệ `ATTACHED`/`RETAINED` và `DELETED`.
    - `finalizeDeletedAfterStorageCleanup()`: khi R2 delete thành công, đánh dấu `MediaFile -> DELETED` và `MediaDeleteOutbox -> DONE`; nếu bước DB finalization lỗi thì outbox `PENDING` vẫn còn để worker đối soát idempotent.
    - `recordOutboxAttemptFailure()`: khi R2 delete lỗi, cập nhật `next_retry_at` và `last_error` trên outbox `PENDING` đã persist.
  - `backend/src/test/java/com/smartshop/modules/media/service/MediaServiceCleanupFailSafeTest.java` & `MediaUploadIntegrationTest.java`: Bổ sung test chứng minh thứ tự `markPendingDeleteIfUploading -> outboxRepository.save -> storageProvider.deleteObject -> markDoneIfPending`, không gọi R2 khi persist outbox lỗi, bảo vệ `ATTACHED`/`RETAINED`, giữ outbox `PENDING` khi DB finalization lỗi sau R2 delete thành công, và outbox `DONE` khi R2 cleanup thành công.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 25, Failures: 0, Errors: 0, Skipped: 0** (`BackendApplicationTests`: 1/1, `MediaPersistenceIntegrationTest`: 2/2, `CloudflareR2StorageProviderTest`: 6/6, `MediaValidationServiceTest`: 4/4, `MediaServiceCleanupFailSafeTest`: 4/4, `MediaUploadIntegrationTest`: 8/8).
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03D1-FIX3** trước khi triển khai **MEDIA-03D2 / MEDIA-03E**.

### MEDIA-03D1-FIX4 – Verify Cleanup Transaction Rollback (01/12/2026)

- **Mục tiêu**: Xác minh bằng integration test trên DB `smartshop_test` thật rằng thao tác claim `UPLOADING -> PENDING_DELETE` và insert `MediaDeleteOutbox(PENDING)` là nguyên tử; nếu lưu outbox thất bại thì trạng thái `MediaFile` phải rollback về `UPLOADING` và tuyệt đối không gọi `StorageProvider.deleteObject()`.
- **Thay đổi**:
  - `backend/src/test/java/com/smartshop/modules/media/MediaUploadIntegrationTest.java`: Chuyển `outboxRepository` sang `@MockitoSpyBean` (bọc bean thật trên `smartshop_test`), bổ sung test `rollsBackCleanupClaimWhenOutboxPersistenceFailsAndNeverCallsR2Delete`: giả lập `StorageProvider.putObject` ném `MediaStorageException` (capture `storageKey`), cho `outboxRepository.save(...)` ném `DataAccessResourceFailureException`, kiểm tra HTTP `502 MEDIA_STORAGE_UPLOAD_FAILED`, `outboxRepository.save` đã được gọi, `storageProvider.deleteObject` không được gọi, và bản ghi `MediaFile` tìm theo `storageKey` vẫn ở `UPLOADING` (có `uploadToken`), không có row outbox nào.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 26, Failures: 0, Errors: 0, Skipped: 0** (`BackendApplicationTests`: 1/1, `MediaPersistenceIntegrationTest`: 2/2, `CloudflareR2StorageProviderTest`: 6/6, `MediaValidationServiceTest`: 4/4, `MediaServiceCleanupFailSafeTest`: 4/4, `MediaUploadIntegrationTest`: 9/9).
- **Trạng thái task tiếp theo**: Không phát hiện lỗi ở production cleanup logic. Chờ review **MEDIA-03D1-FIX4** trước khi triển khai **MEDIA-03D2 / MEDIA-03E**.

### MEDIA-03D2-B – Core Media Attach/Detach Service (01/12/2026)

- **Mục tiêu**: Triển khai internal service `MediaLinkService` cho attach/detach media dùng chung dựa trên kết quả audit `MEDIA-03D2-A`, hỗ trợ `USER`, `STORE`, `PRODUCT`, `RETURN_REQUEST`, khóa entity trước rồi khóa `media_files` theo ID tăng dần, không đồng bộ cột/bảng legacy và không gọi R2 delete trong DB transaction.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/{store/repository/StoreRepository,catalog/repository/ProductRepository,returns/repository/ReturnRequestRepository}.java`: Bổ sung `lockByIdForUpdate` (`SELECT ... FOR UPDATE`, native query).
  - `backend/src/main/java/com/smartshop/modules/media/repository/MediaLinkRepository.java`: Bổ sung `findByEntityTypeAndEntityIdAndMediaIdIn` và `countByEntityAndPurposeAndMediaType`.
  - `backend/src/main/java/com/smartshop/modules/media/dto/MediaAttachItem.java` & `service/MediaLinkService.java`:
    - `attachMedia`: Chỉ cho phép `PENDING_ATTACH`, kiểm tra `ownerUserId`, tương thích `purpose`–`entityType` (từ chối `PRODUCT_REVIEW`/`STORE_REVIEW`), quyền sở hữu entity, giới hạn số lượng theo `purpose`, chống trùng `mediaId` & tái sử dụng; khóa entity trước rồi khóa `media_files` theo ID tăng dần, tạo `MediaLink` và chuyển `PENDING_ATTACH -> ATTACHED` (`expires_at = NULL`).
    - `detachMedia`: Xác minh quyền entity, khóa entity trước rồi `media_files` theo ID tăng dần, xóa `MediaLink`; nếu còn link khác -> giữ `ATTACHED`, nếu hết link và `snapshot_protected = true` -> `RETAINED`, ngược lại -> `PENDING_DELETE` + tạo `MediaDeleteOutbox(PENDING)` trong cùng transaction (không gọi `StorageProvider.deleteObject`).
  - `backend/src/test/java/com/smartshop/modules/media/MediaLinkServiceIntegrationTest.java`: 9 integration tests trên `smartshop_test` bao phủ toàn bộ các kịch bản attach/detach, phân quyền, trạng thái, `RETAINED`, giữ `ATTACHED` khi còn link khác, tạo outbox cùng TX, rollback khi lỗi `MediaLink`/`Outbox`, và không tương tác `StorageProvider`.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest,MediaLinkServiceIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 35, Failures: 0, Errors: 0, Skipped: 0** (`BackendApplicationTests`: 1/1, `MediaPersistenceIntegrationTest`: 2/2, `CloudflareR2StorageProviderTest`: 6/6, `MediaValidationServiceTest`: 4/4, `MediaServiceCleanupFailSafeTest`: 4/4, `MediaUploadIntegrationTest`: 9/9, `MediaLinkServiceIntegrationTest`: 9/9).
- **Chưa xác minh / Lưu ý**:
  - Đúng phạm vi `MEDIA-03D2-B`: chưa tích hợp đồng bộ vào `UserService`/`StoreService`/`ProductService`/`ReturnService`, chưa hỗ trợ `PRODUCT_REVIEW`/`STORE_REVIEW`, chưa triển khai outbox worker hay scheduled cleanup job.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03D2-B** trước khi triển khai **MEDIA-03E** (Cleanup & Delete Outbox Workers / Private Signed URL endpoint).

### MEDIA-03E1 – Scheduled Cleanup, R2 Delete Outbox Worker & Bucket Reconciliation (01/12/2026)

- **Mục tiêu**: Triển khai background cleanup cho `UPLOADING` (TTL 15p + grace 2p) và `PENDING_ATTACH` (TTL 24h), worker xử lý `MediaDeleteOutbox` với `claim_token` fencing, lease 5 phút, tối đa 10 lần retry, và cơ chế đối soát bucket R2 cho object cũ hơn 24 giờ.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/storage/{StorageProvider,StorageListPage,StorageObjectSummary,CloudflareR2StorageProvider,UnconfiguredStorageProvider}.java`: Mở rộng `listObjects(visibility, continuationToken, maxKeys)` phân trang qua `ListObjectsV2Request` mà không lộ AWS SDK ra tầng nghiệp vụ.
  - `backend/src/main/java/com/smartshop/modules/media/config/{MediaCleanupProperties,MediaSchedulingConfig}.java`, `application.properties`, `src/test/resources/application.properties`: Cấu hình `app.media.cleanup.*` (tắt auto-tick trong test profile).
  - `backend/src/main/java/com/smartshop/modules/media/repository/{MediaFileRepository,MediaDeleteOutboxRepository}.java`: Bổ sung `findExpiredIdsByStatus`, `markPendingDeleteIfExpired`, `findExistingStorageKeysIn`, `findExpiredProcessingIds`, `claimForProcessing`, `markDoneIfClaimed`, `releaseForRetryIfClaimed`, `markFailedIfClaimed`.
  - `backend/src/main/java/com/smartshop/modules/media/service/{MediaCleanupService,MediaDeleteOutboxService,MediaBucketReconciliationService}.java` & `job/{MediaCleanupJob,MediaDeleteOutboxJob,MediaReconciliationJob}.java`:
    - `MediaCleanupService`: Chuyển `UPLOADING` quá `expires_at + 2m` và `PENDING_ATTACH` quá `expires_at` sang `PENDING_DELETE` + `MediaDeleteOutbox(PENDING)` trong cùng TX; không chạm `ATTACHED`/`RETAINED`/`DELETED`.
    - `MediaDeleteOutboxService`: Claim nguyên tử với `claim_token` + lease 5p (`locked_until`, `locked_by`), gọi `StorageProvider.deleteObject` ngoài DB TX; finalize `DONE` + `DELETED` theo `claim_token` fencing; hồi phục idempotent khi `MediaFile` đã `DELETED`; retry với bounded exponential backoff tới tối đa 10 lần rồi chuyển `FAILED`; fail-closed khi lỗi DB.
    - `MediaBucketReconciliationService`: Quét phân trang cả 2 bucket Public/Private, chỉ xóa object > 24h không có bản ghi trong `media_files`; abort fail-closed khi lỗi list R2 hoặc lỗi DB.
  - `backend/src/test/java/com/smartshop/modules/media/{MediaCleanupAndOutboxIntegrationTest,service/MediaBucketReconciliationTest,storage/CloudflareR2StorageProviderTest}.java`: Bổ sung tests cho expired/grace/protected cleanup, outbox success/retry/max-retry, lease reclaim, stale `claim_token` fencing, idempotent `DELETED` recovery, DB failure fail-closed, concurrent worker claims, bucket reconciliation & pagination/partial listing failure.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaBucketReconciliationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 43, Failures: 0, Errors: 0, Skipped: 0**.
- **Chưa xác minh / Lưu ý**:
  - `StorageProvider` được mock trong test (chưa test kết nối Cloudflare R2 thật); chưa triển khai endpoint Private Signed URL trong task này.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03E1** trước khi triển khai Private Signed URL endpoint / tích hợp module nghiệp vụ.

### MEDIA-03E1-FIX1 – Filter Valid Media States in Bucket Reconciliation (01/12/2026)

- **Mục tiêu**: Điều chỉnh Bucket Reconciliation để chỉ coi các `MediaFile` ở 3 trạng thái bảo vệ (`ATTACHED`, `RETAINED`, `PENDING_ATTACH`) là hợp lệ; các key chỉ tồn tại ở `DELETED`, `PENDING_DELETE`, `UPLOADING` (> 24h) không được bảo vệ khỏi dọn orphan.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/repository/MediaFileRepository.java`: Thay `findExistingStorageKeysIn` bằng `findStorageKeysByStorageKeyInAndStatusIn(storageKeys, statuses)`.
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaBucketReconciliationService.java`: Chỉ truyền `PROTECTED_STATUSES = [ATTACHED, RETAINED, PENDING_ATTACH]` khi đối soát object > 24h; giữ nguyên ngưỡng 24h, phân trang 2 bucket Public/Private và cơ chế fail-closed khi lỗi DB hoặc lỗi list R2.
  - `backend/src/test/java/com/smartshop/modules/media/service/MediaBucketReconciliationTest.java` & `MediaBucketReconciliationIntegrationTest.java` *(tạo mới)*: Unit tests và integration test trên `smartshop_test` chứng minh `ATTACHED`/`RETAINED`/`PENDING_ATTACH` được giữ lại, `DELETED`/`PENDING_DELETE`/`UPLOADING` (> 24h) bị xóa, lỗi DB/lỗi list từng phần abort an toàn không xóa.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaBucketReconciliationTest,MediaBucketReconciliationIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 45, Failures: 0, Errors: 0, Skipped: 0**.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03E1-FIX1** trước khi triển khai bước tiếp theo.

### MEDIA-03E2 – API cấp Signed URL cho bằng chứng trả hàng (01/12/2026)

- **Mục tiêu**: Triển khai endpoint `GET /api/v1/media/{mediaId}/access-url` cấp signed URL tạm thời (tối đa 600 giây / 10 phút) cho bằng chứng trả hàng (`PRIVATE`, `RETURN_EVIDENCE`, `ATTACHED`) sau khi xác minh đầy đủ liên kết `RETURN_REQUEST` và quyền sở hữu/truy cập.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/dto/MediaAccessUrlResponse.java`: Record DTO trả về `signedUrl` và `expiresAt` (không trả `storageKey`, không lưu signed URL vào DB).
  - `backend/src/main/java/com/smartshop/modules/media/repository/MediaLinkRepository.java` & `returns/repository/ReturnRequestRepository.java`: Bổ sung `findByMediaIdAndEntityType` và `findAccessScopeById` (`@EntityGraph` cho `customer`, `store`, `store.user`).
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaAccessService.java` & `controller/MediaController.java`:
    - API `GET /api/v1/media/{mediaId}/access-url` (tùy chọn `ttlSeconds`, mặc định `MediaR2Properties.signedUrlTtlSeconds = 600`, bắt buộc `1 <= ttl <= 600`).
    - Xác minh trong `readOnly` `TransactionTemplate`: media tồn tại, `visibility = PRIVATE`, `purpose = RETURN_EVIDENCE`, `status = ATTACHED`, có `MediaLink` tới `RETURN_REQUEST`, `media.owner.id == returnRequest.customer.id`, và người gọi là Customer tạo yêu cầu, Seller chủ store của yêu cầu, hoặc `ADMIN`.
    - Thoát transaction DB trước khi gọi `StorageProvider.generatePresignedGetUrl(...)`.
  - `backend/src/test/java/com/smartshop/modules/media/MediaAccessUrlIntegrationTest.java`: 4 integration tests (12+ kịch bản) trên `smartshop_test` với MockMvc + `@MockitoBean StorageProvider`.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaBucketReconciliationTest,MediaBucketReconciliationIntegrationTest,MediaAccessUrlIntegrationTest,ReturnIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 53, Failures: 0, Errors: 0, Skipped: 0**.
- **Chưa xác minh / Lưu ý**:
  - `StorageProvider` được mock trong test (chưa test ký URL thật trên Cloudflare R2); chưa tích hợp attach `MediaLink` vào API tạo `ReturnRequest` (vẫn giữ nguyên `evidence_urls` cũ theo phạm vi).
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03E2** trước khi sang bước tích hợp / Frontend.

### MEDIA-03E2-FIX1 – Hoàn thiện kiểm tra TTL và chống dò Media ID (01/12/2026)

- **Mục tiêu**: Khắc phục 2 điểm review từ `MEDIA-03E2`: luôn kiểm tra cấu hình `MediaR2Properties.signedUrlTtlSeconds` (1–600s) kể cả khi client truyền `ttlSeconds`, và trả `404 MEDIA_NOT_FOUND` thống nhất khi người dùng đã đăng nhập nhưng không có quyền truy cập để tránh dò Media ID.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaAccessService.java`:
    - `resolveAndValidateTtl`: luôn validate `r2Properties.getSignedUrlTtlSeconds()` trong khoảng `1..600` (lỗi cấu hình trả `500 MEDIA_INVALID_TTL_CONFIG` trước khi gọi `StorageProvider`), sau đó validate `ttlSeconds` từ client (`1..600`, lỗi trả `400 MEDIA_INVALID_TTL`).
    - `verifyAccessInReadOnlyTx`: trả `404 MEDIA_NOT_FOUND` ("Media not found") thống nhất khi người dùng không phải `ADMIN` và không có quyền truy cập (hoặc không khớp owner `ReturnRequest`), không tiết lộ sự tồn tại của `mediaId` và không gọi `StorageProvider`.
  - `backend/src/test/java/com/smartshop/modules/media/MediaAccessUrlIntegrationTest.java`: Bổ sung test `rejectsInvalidConfiguredTtlEvenWhenClientPassesValidTtl` (`0`, `-5`, `601` khi client truyền `ttlSeconds=120`) và cập nhật kiểm tra `otherCustomer` / `otherSeller` nhận cùng phản hồi `404 MEDIA_NOT_FOUND` như `mediaId` không tồn tại.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaBucketReconciliationTest,MediaBucketReconciliationIntegrationTest,MediaAccessUrlIntegrationTest,ReturnIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 54, Failures: 0, Errors: 0, Skipped: 0**.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03E2-FIX1** trước khi sang bước tích hợp / Frontend.

### MEDIA-03E3 – Tích hợp Media vào tạo yêu cầu trả hàng (01/12/2026)

- **Mục tiêu**: Bổ sung tùy chọn `mediaIds` vào `CreateReturnRequest` và gắn media bằng chứng trả hàng qua `MediaLinkService.attachMedia()` trong cùng transaction tạo `ReturnRequest`, giữ nguyên tương thích `evidenceUrls` cũ.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/returns/dto/CreateReturnRequest.java`: Bổ sung trường tùy chọn `List<Long> mediaIds` (giữ nguyên `evidenceUrls`).
  - `backend/src/main/java/com/smartshop/modules/returns/service/ReturnService.java`: Inject `MediaLinkService`; trong `@Transactional createReturnRequest(...)`, sau khi lưu `ReturnRequest`, nếu `mediaIds` không rỗng thì chuyển sang `List<MediaAttachItem>` và gọi `mediaLinkService.attachMedia(customerId, MediaEntityType.RETURN_REQUEST, saved.getId(), attachItems)`. Nếu attach lỗi, toàn bộ transaction tạo `ReturnRequest` rollback.
  - `backend/src/test/java/com/smartshop/modules/returns/ReturnMediaIntegrationTest.java` *(tạo mới)*: 3 integration tests (11 kịch bản) trên `smartshop_test` với MockMvc + `@MockitoBean StorageProvider` (không media + giữ `evidenceUrls`, gắn ảnh+video hợp lệ, và rollback `ReturnRequest` khi sai chủ sở hữu / sai purpose / `UPLOADING` / `ATTACHED` / trùng ID / vượt giới hạn 5 ảnh + 1 video).
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaBucketReconciliationTest,MediaBucketReconciliationIntegrationTest,MediaAccessUrlIntegrationTest,ReturnIntegrationTest,ReturnMediaIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 57, Failures: 0, Errors: 0, Skipped: 0**.
- **Chưa xác minh / Lưu ý**:
  - Đúng phạm vi `MEDIA-03E3`: `ReturnRequestResponse` chưa tự động trả danh sách `mediaIds`/signed URLs mới gắn, chưa chuyển đổi dữ liệu `evidence_urls` cũ, chưa sửa frontend.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03E3** trước khi sang bước tích hợp tiếp theo.

### MEDIA-03E3-FIX1 – Giới hạn đầu vào mediaIds (01/12/2026)

- **Mục tiêu**: Gia cố DTO `CreateReturnRequest` bằng `@Size(max = 6)` cho `mediaIds` để chặn danh sách quá lớn tại API boundary trước khi gọi `MediaLinkService`.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/returns/dto/CreateReturnRequest.java`: Thêm `@Size(max = 6, message = "Maximum 6 media attachments are allowed")` cho `mediaIds` (vẫn là trường tùy chọn, giữ nguyên `evidenceUrls`).
  - `backend/src/test/java/com/smartshop/modules/returns/ReturnMediaIntegrationTest.java`: Bổ sung `validatesMediaIdsInputBoundsAtDtoBoundary` (dùng `@MockitoSpyBean MediaLinkService`) kiểm tra: danh sách rỗng thành công; đúng 6 ID (5 ảnh + 1 video) đi qua bước attach; 7 ID trả `400 VALIDATION_ERROR` và không gọi `MediaLinkService.attachMedia()`.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=ReturnIntegrationTest,ReturnMediaIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 8, Failures: 0, Errors: 0, Skipped: 0** (`ReturnIntegrationTest`: 4/4, `ReturnMediaIntegrationTest`: 4/4).
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03E3-FIX1** trước khi sang bước tích hợp tiếp theo.

### MEDIA-03E4 – API đọc danh sách bằng chứng trả hàng (01/12/2026)

- **Mục tiêu**: Triển khai 3 API đọc danh sách metadata bằng chứng trả hàng (`ReturnEvidenceMediaResponse`) cho CUSTOMER, SELLER và ADMIN theo `displayOrder ASC, mediaId ASC`, không gọi `StorageProvider`/R2, không lộ `storageKey`/Signed URL, và dùng lại `GET /api/v1/media/{mediaId}/access-url` khi hiển thị.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/media/dto/ReturnEvidenceMediaResponse.java` *(tạo mới)*: DTO gồm `mediaId`, `mediaType`, `originalFilename`, `mimeType`, `sizeBytes`, `displayOrder`, `createdAt`.
  - `backend/src/main/java/com/smartshop/modules/media/repository/MediaLinkRepository.java`: Bổ sung `findValidReturnEvidenceLinks` (`JOIN FETCH ml.media m` tránh N+1, lọc `entityType = RETURN_REQUEST`, `entityId`, `visibility = PRIVATE`, `purpose = RETURN_EVIDENCE`, `status = ATTACHED`, `m.owner.id = customerId`, sắp xếp `ml.displayOrder ASC, m.id ASC`).
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaAccessService.java`: Bổ sung `listReturnEvidenceMedia(returnRequestId, actorUserId, ReturnAccessScope)` trong transaction `readOnly`, trả `404 RETURN_NOT_FOUND` thống nhất khi không tồn tại hoặc không có quyền (`CUSTOMER`: chủ đơn; `SELLER`: chủ store liên quan; `ADMIN`: mọi đơn).
  - `backend/src/main/java/com/smartshop/modules/returns/controller/{CustomerReturnController,SellerReturnController,AdminReturnController}.java`: Bổ sung `GET /api/v1/returns/{id}/evidence-media`, `GET /api/v1/seller/returns/{id}/evidence-media`, `GET /api/v1/admin/returns/{id}/evidence-media`.
  - `backend/src/test/java/com/smartshop/modules/returns/ReturnEvidenceMediaIntegrationTest.java` *(tạo mới)*: 4 integration tests (12 kịch bản) trên `smartshop_test`.
- **Lệnh & kết quả kiểm thử**:
  - `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=BackendApplicationTests,MediaPersistenceIntegrationTest,CloudflareR2StorageProviderTest,MediaValidationServiceTest,MediaServiceCleanupFailSafeTest,MediaUploadIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaBucketReconciliationTest,MediaBucketReconciliationIntegrationTest,MediaAccessUrlIntegrationTest,ReturnIntegrationTest,ReturnMediaIntegrationTest,ReturnEvidenceMediaIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 62, Failures: 0, Errors: 0, Skipped: 0**.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03E4** trước khi sang bước tích hợp / Frontend tiếp theo.

### MEDIA-03E5 – Frontend tích hợp bằng chứng trả hàng (Customer / Seller / Admin) (01/12/2026)

- **Mục tiêu**: Tích hợp hiển thị ảnh/video bằng chứng trả hàng vào 3 màn hình chi tiết (`/returns/:id`, `/seller/returns/:id`, `/admin/returns/:id`) sử dụng API metadata `MEDIA-03E4` và Signed URL `MEDIA-03E2`, giữ nguyên tương thích `evidenceUrls` cũ.
- **Thay đổi**:
  - `frontend/src/features/media/api/mediaApi.js` *(tạo mới)* & `hooks/useMediaAccessUrl.js` *(tạo mới)*: Gọi `GET /media/{mediaId}/access-url` qua `apiClient`, cache `staleTime: 8 phút` (< 10 phút TTL), không lưu Signed URL vào `localStorage`/`sessionStorage`.
  - `frontend/src/features/returns/api/returnApi.js` & `hooks/useReturns.js`: Bổ sung `getCustomerReturnEvidenceMedia`, `getSellerReturnEvidenceMedia`, `getAdminReturnEvidenceMedia` và 3 hooks React Query theo role + `returnRequestId`.
  - `frontend/src/features/media/components/ReturnEvidenceGallery.jsx` *(tạo mới)*: Component dùng chung hiển thị grid thumbnail ảnh/video responsive, skeleton loading, empty state, error/retry, tải Signed URL độc lập từng media, lightbox ảnh (chuyển ảnh trước/sau, phím mũi tên/Escape) và video player `<video controls playsInline>` không autoplay (dừng khi đóng modal), không lộ `mediaId`/`storageKey`/URL dài.
  - `frontend/src/features/returns/pages/{CustomerReturnDetailPage,SellerReturnDetailPage,AdminReturnDetailPage}.jsx`: Tích hợp `<ReturnEvidenceGallery />` theo đúng tiêu đề từng vai trò; giữ nguyên `evidenceUrls` legacy tách biệt với nhãn "Minh chứng URL cũ (legacy)".
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 3 warnings có sẵn ở file khác (0 warnings trong code mới/sửa).
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`dist/` built in 1.87s).
- **Chưa xác minh / Lưu ý**:
  - Chưa kiểm thử runtime trực tiếp trên trình duyệt với Backend + Cloudflare R2 thật; chưa sửa Backend, migration, hay thêm chức năng upload mới trong màn hình chi tiết.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-03E5**.

### MEDIA-04A – Reusable Media Upload Component (Frontend) (01/12/2026)

- **Mục tiêu**: Xây dựng nền tảng upload Media dùng chung trong React Frontend (`mediaApi.uploadMedia`, `mediaValidation`, `useMediaUpload`, `MediaUploader`) kết nối `POST /api/v1/media/upload`, chưa tích hợp vào các trang nghiệp vụ.
- **Thay đổi**:
  - `frontend/src/features/media/api/mediaApi.js`: Bổ sung `uploadMedia(file, purpose, { onUploadProgress, signal })` gửi `FormData` qua `apiClient` với `Content-Type: undefined` (để trình duyệt tự gắn boundary multipart thay cho default `application/json` của `apiClient`) và `timeout: 300000` (5 phút).
  - `frontend/src/features/media/utils/mediaValidation.js` *(tạo mới)*: Validate ảnh JPG/PNG/WebP (<= 5 MB), video MP4/WebM (<= 50 MB), kiểm tra tương thích `MediaPurpose` (`USER_AVATAR`/`STORE_LOGO`/`STORE_COVER`/`PRODUCT_IMAGE` chỉ ảnh; `PRODUCT_REVIEW`/`STORE_REVIEW`/`RETURN_EVIDENCE` ảnh hoặc video), map mã lỗi Backend/HTTP 400/401/413/500.
  - `frontend/src/features/media/hooks/useMediaUpload.js` *(tạo mới)*: Quản lý danh sách upload từng file độc lập, progress 0–100%, chống double-upload theo item, hỗ trợ retry file lỗi mà không làm mất kết quả các file trước đó, không tự attach hoặc gọi xóa R2.
  - `frontend/src/features/media/components/MediaUploader.jsx` *(tạo mới)*: Component dùng chung hỗ trợ nút chọn file, drag & drop, progress bar, preview ảnh `PUBLIC` (không giả lập `publicUrl` cho `PRIVATE`), badge `PENDING_ATTACH`, retry và xóa khỏi danh sách cục bộ.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 3 warnings có sẵn ở file khác (0 warnings trong code mới/sửa).
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`dist/` built in 1.94s).
  - Node assertion test trên `mediaValidation.js`: **PASS** (`MEDIA_VALIDATION_TESTS_PASS` — kiểm tra ảnh/video hợp lệ, từ chối video ở `PRODUCT_IMAGE`, quá 5 MB, định dạng không hỗ trợ, file rỗng, mapping HTTP 401/413/500).
- **Chưa xác minh / Lưu ý**:
  - Frontend chưa cài Vitest/Testing Library nên chưa chạy unit test DOM/React hook tự động cho `MediaUploader`/`useMediaUpload` và chưa test upload thật trên trình duyệt với Backend + R2.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-04A** trước khi tích hợp vào Product Form (**MEDIA-04B**) hoặc các module khác.

### MEDIA-04B – Integrate MediaUploader into Seller Product Management (02/12/2026)

- **Mục tiêu**: Tích hợp `MediaUploader` (`MEDIA-04A`) vào trang tạo/sửa sản phẩm của Seller (`/seller/products/new`, `/seller/products/:id`) và kết nối Backend qua `MediaLinkService` cho `PRODUCT_IMAGE`, giữ nguyên tương thích `product_images` legacy và không sửa `V1`–`V6` hay `order_items.product_image`.
- **Thay đổi Backend**:
  - `backend/src/main/java/com/smartshop/modules/catalog/dto/{CreateProductRequest,ProductDetailResponse,ProductMediaAttachRequest,ProductMediaResponse}.java`: Bổ sung `mediaIds` (tối đa 10) và `primaryMediaId` tùy chọn vào `CreateProductRequest`; thêm `ProductMediaAttachRequest`, `ProductMediaResponse` và trường `mediaImages` vào `ProductDetailResponse` (giữ nguyên `images` legacy).
  - `backend/src/main/java/com/smartshop/modules/media/repository/MediaLinkRepository.java` & `ProductImageRepository.java`: Bổ sung `findEntityMediaLinks` (`JOIN FETCH ml.media` tránh N+1) và `countByProductId`.
  - `backend/src/main/java/com/smartshop/modules/catalog/service/ProductService.java` & `controller/SellerProductController.java`:
    - `createProduct`: attach `mediaIds` (đưa `primaryMediaId` lên `displayOrder = 0`) cùng transaction qua `MediaLinkService.attachMedia()`; rollback toàn bộ Product/Variant nếu attach lỗi.
    - Bổ sung `POST /api/v1/seller/products/{productId}/media`, `PUT /api/v1/seller/products/{productId}/media/{mediaId}/primary`, `DELETE /api/v1/seller/products/{productId}/media/{mediaId}` kiểm tra quyền sở hữu Product, giới hạn tổng <= 10 ảnh (tính cả `product_images` legacy + `media_links`), cập nhật ảnh chính theo `displayOrder`, và detach qua `MediaLinkService.detachMedia()` (`RETAINED` nếu `snapshot_protected = true`, `PENDING_DELETE` + `MediaDeleteOutbox` nếu `false`).
  - `backend/src/test/java/com/smartshop/modules/catalog/SellerProductMediaIntegrationTest.java` *(tạo mới)*: 7 integration tests trên `smartshop_test` (dùng `@MockitoBean StorageProvider`).
- **Thay đổi Frontend**:
  - `frontend/src/features/media/components/MediaUploader.jsx`: Bổ sung prop tùy chọn `onStatusChange({ isUploading, hasErrors, items })`.
  - `frontend/src/features/catalog/api/catalogApi.js`: Bổ sung `attachSellerProductMedia`, `setPrimarySellerProductMedia`, `detachSellerProductMedia`.
  - `frontend/src/features/catalog/pages/SellerProductFormPage.jsx`: Thay input URL ảnh ở Create/Edit bằng `<MediaUploader purpose="PRODUCT_IMAGE" multiple />`, hỗ trợ preview, chọn ảnh chính, giữ ảnh đã upload khi tạo sản phẩm thất bại để retry, chặn submit khi đang upload/có lỗi, tách riêng hiển thị `mediaImages` và `images` legacy (giới hạn tổng 10 ảnh).
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=SellerProductMediaIntegrationTest,CatalogIntegrationTest,MediaLinkServiceIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 21, Failures: 0, Errors: 0, Skipped: 0**.
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 3 warnings có sẵn.
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`dist/` built in 1.85s).
- **Chưa xác minh / Lưu ý**:
  - Chưa kiểm thử E2E trực tiếp trên trình duyệt với Cloudflare R2 thật; các integration test Backend mock `StorageProvider`.
- **Trạng thái task tiếp theo**: Chờ review **MEDIA-04B**.

### MEDIA-04B-FIX1 – Public Product Media Integration & Primary Image Consistency (02/12/2026)

- **Mục tiêu**: Khắc phục hiển thị ảnh Media ở Public Product Detail, Public/Seller Product Listing, đảm bảo tính nhất quán ảnh chính khi có đồng thời ảnh legacy `product_images` và `media_links`, và đảm bảo `CheckoutService` lưu URL snapshot vào `order_items.product_image` cho sản phẩm dùng Media.
- **Các lỗi đã sửa**:
  1. **Public Product Detail**: `ProductService.getPublicProductDetail()` bổ sung tải `mediaImages` (`entityType = PRODUCT`, `visibility = PUBLIC`, `purpose = PRODUCT_IMAGE`, `status = ATTACHED`) vào `ProductDetailResponse`, giữ nguyên `images` legacy.
  2. **Public & Seller Product Listing**: Thêm batch query `MediaLinkRepository.findEntityMediaLinksByEntityIds()` (`JOIN FETCH ml.media` theo `entityId ASC, displayOrder ASC, id ASC`) và helper `ProductService.resolvePrimaryImageUrls()` dùng chung cho `toSummaryPageFromIds()` và `toSummaryPage()`, lấy URL Media chính làm `primaryImageUrl` khi sản phẩm không có ảnh chính legacy (tránh N+1 query).
  3. **Primary Image Consistency**: Đảm bảo sản phẩm có đồng thời `product_images` và `media_links` chỉ có tối đa 1 ảnh chính: nếu đã có ảnh chính legacy thì `mediaImages` trả `isPrimary = false`; khi Seller đặt ảnh Media làm ảnh chính (`setPrimaryProductMedia`, `attachProductMedia` có `primaryMediaId`, hoặc `createProduct` có `mediaIds` và `primaryMediaId != null`), gọi `clearPrimaryImageFlag()` trên `product_images` mà không xóa dữ liệu legacy.
  4. **Order Item Snapshot**: `CheckoutService` batch-lookup `MediaLinkRepository.findEntityMediaLinksByEntityIds()` cho các sản phẩm chưa có ảnh chính legacy và lưu URL đầy đủ qua `StorageProvider.buildPublicUrl()` vào `order_items.product_image` tại thời điểm đặt hàng (không lưu `mediaId`, không sửa snapshot đơn hàng cũ).
- **Kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=SellerProductMediaIntegrationTest,CatalogIntegrationTest,MediaLinkServiceIntegrationTest,CartAndCheckoutIntegrationTest,CheckoutVoucherIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 39, Failures: 0, Errors: 0, Skipped: 0**.
- **Trạng thái**: Chờ review **MEDIA-04B-FIX1** (chưa commit/push).

### MEDIA-04B-FIX3 – Primary Image Consistency (02/12/2026)

- **Nguyên nhân**: Trong `ProductService.createProduct()`, `clearPrimaryImageFlag(savedProduct.getId())` chỉ chạy khi `request.getPrimaryMediaId() != null`. Khi request có cả legacy image `isPrimary = true` và `mediaIds` không rỗng nhưng `primaryMediaId = null`, legacy image vẫn giữ `isPrimary = true` trong khi Media đầu tiên được gắn ở `displayOrder = 0`.
- **Cách sửa**:
  - `backend/src/main/java/com/smartshop/modules/catalog/service/ProductService.java`: Trong `createProduct()`, gọi `clearPrimaryImageFlag(savedProduct.getId())` ngay sau `mediaLinkService.attachMedia(...)` bất kể `primaryMediaId` có được truyền hay không (không xóa ảnh legacy; giữ nguyên hành vi khi `mediaIds` rỗng).
  - `backend/src/test/java/com/smartshop/modules/catalog/SellerProductMediaIntegrationTest.java`: Bổ sung `createProductWithLegacyPrimaryAndMediaIdsWithoutPrimaryMediaId_usesFirstMediaAsPrimary`.
- **Kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=SellerProductMediaIntegrationTest,CatalogIntegrationTest,MediaLinkServiceIntegrationTest,CartAndCheckoutIntegrationTest,CheckoutVoucherIntegrationTest"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 40, Failures: 0, Errors: 0, Skipped: 0**.
- **Trạng thái**: Chờ review **MEDIA-04B-FIX3** (chưa commit/push).

### MEDIA-04B-FIX4 – Media Image Integration Across Shopping Flow (02/12/2026)

- **Nguyên nhân theo từng màn hình**:
  1. **Product Detail (`ProductDetailPage.jsx`)**: Chỉ đọc `product.images` (legacy), bỏ qua `product.mediaImages` mà Backend đã trả về.
  2. **Cart (`CartService.java` & `CartPage.jsx`)**: `CartService.buildCartResponse()` chỉ truy vấn `product_images` nên `CartItemResponse.primaryImageUrl` trả về `null` với sản phẩm chỉ dùng Media mới.
  3. **Checkout (`CheckoutPage.jsx`)**: `storeGroups` dựng từ `selectedItems` của Cart (`item.primaryImageUrl`), nên khi Cart trả `null`, Checkout UI hiển thị placeholder dù `CheckoutService.previewCheckout()` và `checkout()` đã hỗ trợ Media.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/cart/service/CartService.java`: Bổ sung batch lookup `MediaLinkRepository.findEntityMediaLinksByEntityIds()` + `StorageProvider.buildPublicUrl()` cho các sản phẩm chưa có ảnh chính legacy trong `buildCartResponse()`.
  - `frontend/src/features/catalog/utils/productMedia.js` *(tạo mới)* & `pages/ProductDetailPage.jsx`: Gộp `images` legacy và `mediaImages` qua `getProductGalleryImages(product)` (ảnh chính đứng đầu, loại trùng URL), reset ảnh đang chọn khi đổi `id` sản phẩm.
  - `frontend/src/features/order/pages/CheckoutPage.jsx`: Ưu tiên `previewImageByCartItemId.get(item.id) || item.primaryImageUrl` khi render sản phẩm trên trang Checkout.
  - `backend/src/test/java/com/smartshop/modules/catalog/SellerProductMediaIntegrationTest.java`: Bổ sung kiểm tra `GET /api/v1/cart` + `POST /api/v1/orders/checkout-preview` cho sản phẩm Media và test `cartAndCheckoutWithLegacyImageProduct_keepsLegacyImageUrl`.
- **Kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=SellerProductMediaIntegrationTest,CatalogIntegrationTest,MediaLinkServiceIntegrationTest,CartAndCheckoutIntegrationTest,CheckoutVoucherIntegrationTest"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 41, Failures: 0, Errors: 0, Skipped: 0**.
  - Node assertion test trên `productMedia.js`: **PASS** (`PRODUCT_MEDIA_HELPER_TESTS_PASS`).
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 3 warnings có sẵn ở file khác.
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`dist/` built in 2.00s).
- **Trạng thái**: Chờ review **MEDIA-04B-FIX4** (chưa commit/push).

### RV-00 & RV-01 – Audit & Thiết kế Product Review / Store Review (Cập nhật 02/12/2026)

- **Mục tiêu**: Audit hiện trạng Review (`RV-00`, read-only) và hoàn thiện tài liệu thiết kế `RV-01` theo các quyết định nghiệp vụ cuối cùng của Project Owner (Design Only — không sửa code, không tạo/chạy migration).
- **Tài liệu đã lập/cập nhật**:
  - `docs/13-Review-Design.md`: Cập nhật đầy đủ quy tắc đã chốt: (1) Customer được Hard Delete Review kể cả khi đang `HIDDEN` và tạo lại Review mới nếu đủ điều kiện, bảo toàn `review_moderation_logs`; (2) `ReturnRequest = REFUNDED` khóa `CREATE`/`EDIT` nhưng vẫn cho phép `DELETE`; (3) Seller Reply tối đa 1 phản hồi/Review, cho phép tạo/sửa không giới hạn khi `VISIBLE` (chặn tạo/sửa khi `HIDDEN`), cho phép Seller xóa Reply của Store mình **kể cả khi Review đang `HIDDEN`**, xóa cùng transaction khi Review bị Hard Delete.
  - `docs/12-Decision-Log.md` & `SMARTSHOP_MEDIA_REVIEW_ROADMAP.md`: Đồng bộ các quyết định đã xác nhận, tách biệt phần đề xuất kỹ thuật V7/API Contract đang chờ Project Owner duyệt cuối.
- **Trạng thái**: **RV-01 – DESIGN UPDATED, READY FOR FINAL OWNER REVIEW.**

### RV-01-FIX1 – Tách trạng thái Review/Report trong Moderation Log (02/12/2026)

- **Quyết định Project Owner**: Chốt phương án A — tách riêng trạng thái Review và Report trong Moderation Log để một hành động có thể ghi nhận đầy đủ cả hai chuyển trạng thái.
- **Thay đổi tài liệu**:
  - `docs/13-Review-Design.md`: Bổ sung bốn trường nullable `review_status_before`, `review_status_after`, `report_status_before`, `report_status_after`; cập nhật SQL dự kiến V7 và quy ước ghi log: `HIDE`/`UNHIDE` ghi cặp Review, `RESOLVE_REPORT_HIDE` ghi cả hai cặp, `DISMISS_REPORT` chỉ ghi cặp Report; cặp không thay đổi để `NULL`.
  - `docs/12-Decision-Log.md`: Ghi nhận Quyết định 6.
  - Đồng bộ Test Plan/metadata audit, không còn dùng cặp trường chung `previous_status`/`new_status`.
- **Phạm vi**: Documentation only. **Không** tạo/chạy Migration V7, không sửa Backend/Frontend, không chạy test vì không có thay đổi code.
- **Trạng thái tiếp theo**: RV-01 vẫn chờ Project Owner phê duyệt cuối Schema V7 và API Contract trước khi bắt đầu RV-02.


### RV-02-FIX2 – Đồng bộ tài liệu Schema V7–V8 sau phê duyệt/triển khai (02/12/2026)

- **Mục tiêu**: Đồng bộ trạng thái thiết kế Review, Decision Log và Progress Log theo quyết định đã được Project Owner phê duyệt và các migration V7–V8 đã push lên `main`.
- **Thay đổi tài liệu**:
  - `docs/13-Review-Design.md`: Chuyển trạng thái RV-01 sang đã duyệt; đánh dấu Schema V7–V8 đã triển khai; bổ sung SQL V8 và ghi nhận bốn cột trạng thái Moderation Log đều nullable; đồng bộ `report_status_before/after` thành `VARCHAR(20)` theo schema thực tế.
  - `docs/12-Decision-Log.md`: Ghi nhận Schema V7–V8 và API Contract đã được duyệt; cập nhật mô tả migration và kết quả kiểm thử theo báo cáo Agent.
- **Phạm vi**: Documentation only. Không sửa migration, Java, React hoặc database; không chạy lại test trong task đồng bộ tài liệu này.
- **Kiểm thử được ghi nhận**: Theo báo cáo Agent RV-02-FIX1 trên `smartshop_test`: Flyway validate/migrate đến V8 thành công; `BackendApplicationTests` 1/1 PASS; xác minh nullable, index/FK và INSERT/ROLLBACK thành công.
- **Trạng thái tiếp theo**: Chuyển sang RV-03 – Backend Review, bắt đầu bằng rà soát hiện trạng Entity/Repository và kế hoạch triển khai theo từng phần.

### RV-03A – Backend Review: Read-only Audit & Implementation Plan (02/12/2026)

- **Mục tiêu**: Rà soát hiện trạng Backend (`Entity`, `Repository`, `MediaLinkService`, `SecurityConfig`, `OrderItem`/`SellerOrder`/`ReturnRequest`) và lập kế hoạch triển khai `RV-03B` → `RV-03F` (Read-only audit, không sửa file hay DB).
- **Kết quả chính**:
  - Xác nhận module `review` chưa tồn tại; cần tạo `ProductReview`, `StoreReview`, `ReviewReply`, `ReviewReport`, `ReviewModerationLog`, bổ sung `OrderItemRepository.findWithOrderContextById`, mở khóa `PRODUCT_REVIEW`/`STORE_REVIEW` trong `MediaLinkService`, và cấu hình `SecurityConfig` cho các endpoint Review (`permitAll` public GET và `hasRole("CUSTOMER")`).
  - Lộ trình triển khai được xác nhận: `RV-03B` (Entities/Repositories) → `RV-03C` (DTOs/Mappers) → `RV-03D` (Eligibility/CRUD/Public API/Statistics) → `RV-03E` (Seller Reply) → `RV-03F` (Customer Report & Admin Moderation).

### RV-03B – Backend Review Entities, Enums & Repositories (02/12/2026)

- **Mục tiêu**: Triển khai lớp persistence cho Product Review & Store Review khớp DDL `V1` + `V7` + `V8`, và mở khóa `MediaLinkService` cho `PRODUCT_REVIEW` / `STORE_REVIEW`.
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/review/entity/`: Tạo 5 enum (`ReviewType`, `ReviewStatus`, `ReviewReportReason`, `ReviewReportStatus`, `ReviewModerationAction`) và 5 entity (`ProductReview` map `reviews`, `StoreReview` map `store_reviews`, `ReviewReply`, `ReviewReport`, `ReviewModerationLog` với 4 trường nullable `reviewStatusBefore`, `reviewStatusAfter`, `reportStatusBefore`, `reportStatusAfter`).
  - `backend/src/main/java/com/smartshop/modules/review/repository/`: Tạo 5 repository (`ProductReviewRepository`, `StoreReviewRepository`, `ReviewReplyRepository`, `ReviewReportRepository`, `ReviewModerationLogRepository`) với `lockByIdForUpdate`, batch lookup (`In`), kiểm tra tồn tại/ownership và `deleteByReviewTypeAndReviewId`.
  - `backend/src/main/java/com/smartshop/modules/order/repository/OrderItemRepository.java`: Bổ sung `findWithOrderContextById(Long id)`.
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java`: Mở hỗ trợ `PRODUCT_REVIEW` và `STORE_REVIEW` (lock `FOR UPDATE` trên Review, kiểm tra `review.user.id == actorUserId`, khớp `MediaPurpose`, giữ nguyên giới hạn 5 ảnh + 1 video và `MediaDeleteOutbox`).
  - `backend/src/test/java/com/smartshop/modules/review/ReviewPersistenceAndMediaIntegrationTest.java` *(tạo mới)* & `MediaLinkServiceIntegrationTest.java`: Kiểm thử mapping `V1`+`V7`+`V8`, `ON DELETE SET NULL` trên `ReviewModerationLog`, khóa `FOR UPDATE`, `findWithOrderContextById`, và `MediaLinkService` attach/detach/ownership cho Review.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=ReviewPersistenceAndMediaIntegrationTest,MediaLinkServiceIntegrationTest,BackendApplicationTests"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 12, Failures: 0, Errors: 0, Skipped: 0**.
- **Trạng thái tiếp theo**: Chờ review **RV-03B** (chưa commit/push) trước khi sang **RV-03C** (DTO và Mapper).

### RV-03C – Review DTO & Mapper (02/12/2026)

- **Mục tiêu**: Triển khai Request/Response DTO và `ReviewMapper` cho module Review (chưa triển khai Service, Controller hay REST API).
- **Thay đổi**:
  - `backend/src/main/java/com/smartshop/modules/review/dto/`: Tạo 4 Request DTO (`ProductReviewRequest`, `StoreReviewRequest`, `ReviewReplyRequest`, `ReviewReportRequest` với Jakarta Validation `rating 1..5`, `comment/replyText <= 2000`, `reasonDetail <= 1000`, `mediaIds <= 6`) và 7 Response DTO (`ProductReviewResponse`, `StoreReviewResponse`, `ReviewReplyResponse`, `ReviewMediaResponse`, `ReviewSummaryResponse`, `ReviewReportResponse`, `ReviewModerationLogResponse`).
  - `backend/src/main/java/com/smartshop/modules/review/mapper/ReviewMapper.java` *(tạo mới)*: Stateless `@Component` map Entity → Response DTO (`edited = editedAt != null`, giữ 4 trường status nullable của `ReviewModerationLog`, nhận sẵn `media` và `sellerReply`, không tự query Repository).
  - `backend/src/test/java/com/smartshop/modules/review/ReviewDtoAndMapperTest.java` *(tạo mới)*: Unit test mapping & validation.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=ReviewDtoAndMapperTest,BackendApplicationTests"` (trên `smartshop_test`): **BUILD SUCCESS** — **Tests run: 5, Failures: 0, Errors: 0, Skipped: 0**.
- **Trạng thái tiếp theo**: Chờ review **RV-03C** (chưa commit/push) trước khi sang **RV-03D** (Eligibility, Customer CRUD, Public API & Statistics).

### RV-03D1 – Product Review Service (02/12/2026)

- **Mục tiêu**: Triển khai `ProductReviewService` cho nghiệp vụ **Product Review CRUD** (CREATE, EDIT, HARD DELETE), kiểm tra ownership, `DELIVERED`, khóa `ReturnRequest` và tích hợp `MediaLinkService` (chưa triển khai Store Review, Seller Reply, Report, Moderation, Statistics, Controller hay Frontend).
- **File tạo/sửa**:
  - `backend/src/main/java/com/smartshop/modules/review/service/ProductReviewService.java` *(tạo mới)*:
    - **CREATE**: Kiểm tra sở hữu `OrderItem`, khóa `SellerOrder` bằng `lockByIdForUpdate()`, xác minh `DELIVERED`, khóa tạo khi `ReturnRequest` thuộc `REQUESTED|APPROVED|DISPUTED|RETURN_SHIPPED|RETURN_RECEIVED|REFUNDED`, chặn trùng `OrderItem` (bắt `DataIntegrityViolationException` → `409 REVIEW_ALREADY_EXISTS`), tạo `VISIBLE`, attach media (tối đa 5 ảnh + 1 video) qua `MediaLinkService.attachMedia()`.
    - **EDIT**: Khóa `ProductReview` `FOR UPDATE`, kiểm tra tác giả, chặn khi `HIDDEN` (`409 REVIEW_HIDDEN`), khóa `SellerOrder` & chặn khi `ReturnRequest` thuộc nhóm khóa, cập nhật bản ghi hiện có + `editedAt`, reconcile diff `mediaIds` (detach/attach + giữ thứ tự `displayOrder`).
    - **HARD DELETE**: Cho phép cả `VISIBLE` và `HIDDEN`, vẫn cho phép khi `ReturnRequest` đang xử lý hoặc `REFUNDED`; thực hiện đúng thứ tự trong transaction: khóa Review `FOR UPDATE` → `MediaLinkService.detachMedia()` khi Review còn tồn tại → xóa `ReviewReply` → xóa `ReviewReport` (giữ nguyên `review_moderation_logs` với `report_id = NULL`) → xóa vĩnh viễn Review.
  - `backend/src/test/java/com/smartshop/modules/review/ProductReviewServiceIntegrationTest.java` *(tạo mới)*: 6 integration tests (valid create+media, ownership/non-DELIVERED/duplicate/ReturnRequest lock, edit+media diff/HIDDEN/ReturnRequest lock, Hard Delete `VISIBLE`/`HIDDEN` khi `REFUNDED` + bảo toàn moderation log + tạo lại Review, media ownership/limit rollback, concurrent create).
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 13, Failures: 0, Errors: 0, Skipped: 0**.
- **Phần chưa triển khai**: Store Review, Seller Reply, Report, Admin Moderation, Statistics, Public/Customer Controller và Frontend.
- **Trạng thái**: Đã commit trên `main` (`3329759`).

### RV-03D2 – Store Review Service (02/12/2026)

- **Mục tiêu**: Triển khai `StoreReviewService` cho nghiệp vụ **Store Review CRUD** (CREATE, EDIT, HARD DELETE), kiểm tra quyền sở hữu `SellerOrder`, trạng thái `DELIVERED`, khóa `ReturnRequest` và tích hợp `MediaLinkService` (chưa triển khai Seller Reply, Report, Moderation, Statistics, Controller hay Frontend).
- **File tạo mới**:
  - `backend/src/main/java/com/smartshop/modules/review/service/StoreReviewService.java`:
    - **CREATE (`createStoreReview`)**: Khóa `SellerOrder` bằng `lockByIdForUpdate()`, kiểm tra sở hữu `sellerOrder.order.user.id == customerId`, xác minh `DELIVERED`, khóa khi `ReturnRequest` thuộc `REQUESTED|APPROVED|DISPUTED|RETURN_SHIPPED|RETURN_RECEIVED|REFUNDED`, chặn trùng `SellerOrder` (bắt `DataIntegrityViolationException` → `409 REVIEW_ALREADY_EXISTS`), gắn đúng `Store` của `SellerOrder`, tạo `VISIBLE`, attach media (tối đa 5 ảnh + 1 video) qua `MediaLinkService.attachMedia()`.
    - **EDIT (`updateStoreReview`)**: Khóa `StoreReview` `FOR UPDATE`, kiểm tra tác giả, chặn khi `HIDDEN` (`409 REVIEW_HIDDEN`), khóa `SellerOrder` & chặn khi `ReturnRequest` thuộc nhóm khóa, cập nhật bản ghi hiện có + `editedAt`, reconcile diff `mediaIds` (detach/attach + giữ thứ tự `displayOrder`).
    - **HARD DELETE (`deleteStoreReview`)**: Cho phép cả `VISIBLE` và `HIDDEN`, vẫn cho phép khi `ReturnRequest` đang xử lý hoặc `REFUNDED`; thực hiện đúng thứ tự trong transaction: khóa `StoreReview` `FOR UPDATE` → `MediaLinkService.detachMedia()` khi Review còn tồn tại → xóa `ReviewReply` (`ReviewType.STORE`) → xóa `ReviewReport` (`ReviewType.STORE`, bảo toàn `review_moderation_logs` với `report_id = NULL`) → xóa vĩnh viễn `StoreReview`.
  - `backend/src/test/java/com/smartshop/modules/review/StoreReviewServiceIntegrationTest.java`: 5 integration tests bao phủ đầy đủ CREATE, EDIT, HARD DELETE, ReturnRequest locking, Media attach/detach/rollback, concurrency và tạo lại Review sau Hard Delete.
- **File chỉnh sửa**: Không có file Java/React nào bị chỉnh sửa ngoài `docs/10-Progress-Log.md`.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 18, Failures: 0, Errors: 0, Skipped: 0** (`StoreReviewServiceIntegrationTest`: 5/5, `ProductReviewServiceIntegrationTest`: 6/6, `ReviewPersistenceAndMediaIntegrationTest`: 2/2, `ReviewDtoAndMapperTest`: 4/4, `BackendApplicationTests`: 1/1).
- **Vấn đề còn tồn tại / Phần chưa triển khai**: Seller Reply (`RV-03E`), Customer Report & Admin Moderation (`RV-03F`), Public List/Filter/Statistics, Controller/SecurityConfig và Frontend; chưa kiểm thử E2E với Cloudflare R2 thật.
- **Trạng thái tiếp theo**: Đã commit trên `main` (`7a3b0a5`).

### RV-03E – Seller Reply Service (02/12/2026)

- **Mục tiêu**: Triển khai `ReviewReplyService` cho nghiệp vụ **Seller Reply** (CREATE, EDIT, DELETE) trên cả `PRODUCT` và `STORE` Review (chưa triển khai Controller, SecurityConfig, Report, Moderation, Statistics hay Frontend).
- **File tạo mới**:
  - `backend/src/main/java/com/smartshop/modules/review/service/ReviewReplyService.java`:
    - **CREATE (`createReply`)**: Khóa Review cha (`ProductReview` hoặc `StoreReview`) bằng `lockByIdForUpdate()`, kiểm tra Store sở hữu (`product.store.user.id` với `PRODUCT`, `store.user.id` với `STORE` — trả `403 ACCESS_DENIED` nếu khác Seller), chặn `HIDDEN` (`409 REVIEW_HIDDEN`), kiểm tra Reply trùng và bắt `DataIntegrityViolationException` (`409 REVIEW_REPLY_ALREADY_EXISTS`), validate `replyText` (blank / > 2000 ký tự → `400`).
    - **EDIT (`updateReply`)**: Khóa Review cha `FOR UPDATE`, kiểm tra Store sở hữu, chặn `HIDDEN` (`409 REVIEW_HIDDEN`), khóa `ReviewReply` (`lockByReviewTypeAndReviewIdForUpdate`), cho phép sửa không giới hạn số lần, giữ nguyên `createdAt` và cập nhật `updatedAt`, không thay đổi rating/comment của Customer.
    - **DELETE (`deleteReply`)**: Khóa Review cha `FOR UPDATE`, kiểm tra Store sở hữu, cho phép xóa cứng Reply trên cả Review `VISIBLE` và `HIDDEN`, bảo toàn Review gốc, Media, Report và Moderation Log.
  - `backend/src/test/java/com/smartshop/modules/review/ReviewReplyServiceIntegrationTest.java`: 4 integration tests bao phủ CREATE (`PRODUCT`/`STORE`, trùng `409`, cross-seller `403`, missing `404`, invalid `400`, `HIDDEN` `409`, concurrent create), EDIT (multi-edit, giữ `createdAt`, cập nhật `updatedAt`, cross-seller `403`, `HIDDEN` `409`, missing `404`) và DELETE (`VISIBLE` & `HIDDEN`, cross-seller `403`, missing `404`, bảo toàn Review/Media/ModerationLog).
- **File chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/modules/review/repository/ReviewReplyRepository.java`: Bổ sung `lockByReviewTypeAndReviewIdForUpdate(String reviewType, Long reviewId)`.
- **Kiểm tra bổ sung**:
  - Xác nhận RV-03D2 đã commit trên `main` (`7a3b0a5`).
  - Rà soát thứ tự khóa `StoreReviewService.updateStoreReview()` (`StoreReview FOR UPDATE` → `SellerOrder FOR UPDATE` → `MediaLinkService`): không tạo chu trình deadlock với `createStoreReview()`, `deleteStoreReview()`, `ReviewReplyService` hay `ReturnService.createReturnRequest()`.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=ReviewReplyServiceIntegrationTest,StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 22, Failures: 0, Errors: 0, Skipped: 0**.
- **Phần chưa triển khai**: Customer Report & Admin Moderation (`RV-03F`), Public List/Filter/Statistics, Controller/SecurityConfig và Frontend; chưa kiểm thử E2E với Cloudflare R2 thật.
- **Trạng thái tiếp theo**: Đã commit trên `main` (`191f6b0`).

### RV-03F – Customer Report & Admin Moderation Service (02/12/2026)

- **Mục tiêu**: Triển khai `ReviewReportService` (Customer Report) và `ReviewModerationService` (Admin `HIDE`, `UNHIDE`, `RESOLVE_REPORT_HIDE`, `DISMISS_REPORT`) cùng `ReviewModerationLog` 4 trường trạng thái nullable và bộ Integration Test đầy đủ (chưa triển khai Controller, SecurityConfig, Public Listing/Filter/Statistics hay Frontend).
- **File tạo mới**:
  - `backend/src/main/java/com/smartshop/modules/review/service/ReviewReportService.java`:
    - `createReport(customerUserId, reviewType, reviewId, request)`: xác thực người dùng đăng nhập (`401`), validate `reasonCode` và `reasonDetail` (≤ 1000 ký tự), khóa Review mục tiêu `FOR UPDATE` (`404 REVIEW_NOT_FOUND`), chặn báo cáo trùng kể cả sau `DISMISSED` (`409 REVIEW_REPORT_ALREADY_EXISTS`), bắt riêng constraint `uk_review_reports_unique_reporter`, giữ nguyên trạng thái Review.
  - `backend/src/main/java/com/smartshop/modules/review/service/ReviewModerationService.java`:
    - Kiểm tra quyền `ADMIN` qua `UserRoleRepository.findWithRoleByUserId()` (`401 UNAUTHORIZED` / `403 ACCESS_DENIED`).
    - `hideReview(adminUserId, reviewType, reviewId, reason)`: khóa Review `FOR UPDATE`, chuyển `VISIBLE → HIDDEN`, ghi log (`review: VISIBLE→HIDDEN`, `report: NULL/NULL`); no-op không ghi log nếu đã `HIDDEN`; giữ nguyên Media, Reply, Report.
    - `unhideReview(adminUserId, reviewType, reviewId, reason)`: khóa Review `FOR UPDATE`, chuyển `HIDDEN → VISIBLE`, ghi log (`review: HIDDEN→VISIBLE`, `report: NULL/NULL`); no-op không ghi log nếu đã `VISIBLE`.
    - `resolveReportAndHideReview(adminUserId, reportId, resolutionNote)`: đọc `findTargetById(reportId)` (scalar projection tránh stale L1 cache) → khóa Review cha `FOR UPDATE` → khóa `ReviewReport` `FOR UPDATE`; chỉ xử lý `PENDING → RESOLVED_HIDDEN` (`409 REVIEW_REPORT_ALREADY_HANDLED` nếu đã kết thúc); ẩn Review nếu đang `VISIBLE` (ghi cả 2 cặp trạng thái) hoặc giữ nguyên nếu đã `HIDDEN` (cặp Review để `NULL`).
    - `dismissReport(adminUserId, reportId, resolutionNote)`: khóa Review cha `FOR UPDATE` → khóa `ReviewReport` `FOR UPDATE`; chuyển `PENDING → DISMISSED`, không đổi trạng thái Review, ghi cặp `report: PENDING→DISMISSED` và `review: NULL/NULL`.
  - `backend/src/test/java/com/smartshop/modules/review/ReviewReportServiceIntegrationTest.java`: 3 integration tests bao phủ `PRODUCT`/`STORE` report, 404, 401, 400 (`reasonCode`/`reasonDetail`), 409 trùng lặp kể cả sau `DISMISSED`, nhiều customer báo cáo cùng review, concurrency và transaction rollback.
  - `backend/src/test/java/com/smartshop/modules/review/ReviewModerationServiceIntegrationTest.java`: 4 integration tests bao phủ `HIDE`/`UNHIDE` + no-op, `RESOLVE_REPORT_HIDE` (khi `VISIBLE` và khi đã `HIDDEN`), `DISMISS_REPORT`, kiểm tra đủ 4 trường trạng thái nullable, phân quyền Admin/Customer/Seller/no-role, 404/409 terminal report, concurrency giữa 2 Admin, transaction rollback và bảo toàn `ReviewModerationLog` (`report_id = NULL`) sau Hard Delete Review.
- **File chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/modules/review/repository/ReviewReportRepository.java`: Bổ sung `ReviewTargetProjection` và `findTargetById(Long id)` để lấy `(reviewType, reviewId)` không nạp entity `ReviewReport` vào Hibernate L1 cache trước khi khóa `FOR UPDATE`.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=ReviewReportServiceIntegrationTest,ReviewModerationServiceIntegrationTest,ReviewReplyServiceIntegrationTest,StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 29, Failures: 0, Errors: 0, Skipped: 0**.
- **Phần chưa triển khai**: Public Review Listing, Filter & Statistics (`RV-03G`), Controller/SecurityConfig và Frontend; chưa kiểm thử E2E với Cloudflare R2 thật.
- **Trạng thái tiếp theo**: Đã commit/push trên `main` (`adf8904b9ef5e85661fa243479120eb97576787e`).

### RV-03F-FIX1 & RV-03G Audit (02/12/2026)

- **Mục tiêu**: Thu hẹp phạm vi bắt lỗi duplicate constraint trong `ReviewReportService` và audit kế hoạch triển khai **RV-03G – Public Review Listing, Filter & Statistics** trước cổng phê duyệt.
- **File chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/modules/review/service/ReviewReportService.java`: Bỏ điều kiện `"duplicate entry"` quá rộng trong `isDuplicateReportConstraint(DataIntegrityViolationException ex)`; chỉ chuyển sang `409 REVIEW_REPORT_ALREADY_EXISTS` khi phát hiện đúng constraint `uk_review_reports_unique_reporter` trong `ConstraintViolationException.getConstraintName()` hoặc chuỗi cause message, các lỗi `DataIntegrityViolationException` khác được ném lại để rollback.
  - `backend/src/test/java/com/smartshop/modules/review/ReviewReportServiceIntegrationTest.java`: Bổ sung `duplicateConstraintDetection_matchesOnlyUniqueReporterConstraint` xác minh khớp đúng `uk_review_reports_unique_reporter` và không bắt nhầm constraint khác.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=ReviewReportServiceIntegrationTest,ReviewModerationServiceIntegrationTest,ReviewReplyServiceIntegrationTest,StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 30, Failures: 0, Errors: 0, Skipped: 0**.
- **Audit RV-03G**: Phát hiện mục `5. API Contract` (`5.1`) và `7. Review Statistics Design` trong `docs/13-Review-Design.md` vẫn gắn nhãn `[ĐỀ XUẤT KỸ THUẬT – CHỜ DUYỆT]` (chưa đồng bộ với dòng tóm tắt ở `docs/12-Decision-Log.md` mục 162); **dừng chưa triển khai RV-03G**, chờ Project Owner xác nhận.

### RV-03G1 – Public Review Query Service & Repository (02/12/2026)

- **Mục tiêu**: Triển khai Repository queries, batch loading chống N+1, `PublicReviewQueryService` và Integration Tests cho Public Review Listing, Filter, Pagination và Statistics (chưa tạo Controller, SecurityConfig hay Frontend).
- **File tạo mới**:
  - `backend/src/main/java/com/smartshop/modules/review/service/PublicReviewQueryService.java`:
    - `getProductReviews(...)` & `getStoreReviews(...)`: xác minh `Product` tồn tại (`404 PRODUCT_NOT_FOUND`) / `Store` tồn tại và `ACTIVE` (`404 STORE_NOT_FOUND`), validate `rating` (1–5), `mediaFilter` (`ALL`/`IMAGE`/`VIDEO`/`IMAGE_AND_VIDEO`), `hasComment`, `sort=newest`, `page >= 0`, `size` (`1..50`, cap tối đa `50`), chỉ lấy Review `VISIBLE`, sắp xếp `created_at DESC, id DESC`, batch-load media (`MediaLinkRepository.findEntityMediaLinksByEntityIds`) và reply (`ReviewReplyRepository.findWithStoreByReviewTypeAndReviewIdIn`), map qua `ReviewMapper`.
    - `getProductReviewSummary(productId)` & `getStoreReviewSummary(storeId)`: tính thống kê động từ aggregate queries (`VISIBLE` only), `averageRating` làm tròn `HALF_UP` 1 chữ số thập phân (`0.0` nếu rỗng), `ratingCounts` đủ key `1..5`, cùng `withImageCount`, `withVideoCount`, `withImageAndVideoCount`.
  - `backend/src/test/java/com/smartshop/modules/review/PublicReviewQueryServiceIntegrationTest.java`: 3 integration tests (sử dụng Hibernate `Statistics` và `@MockitoBean StorageProvider`) bao phủ visibility `VISIBLE`/`HIDDEN`, `404 PRODUCT_NOT_FOUND`/`STORE_NOT_FOUND`, filters (`rating`, `mediaFilter`, `hasComment`), pagination/size cap `50`, stable sort `created_at DESC, id DESC`, chống N+1 (`<= 5` prepared statements), và statistics độc lập cho Product/Store.
- **File chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/modules/review/repository/ProductReviewRepository.java`: Bổ sung `findPublicVisibleReviews(...)` (`@EntityGraph({"user", "orderItem"})` + `EXISTS` subquery cho `mediaFilter`), `findVisibleRatingCountsByProductId(...)` và `findVisibleMediaStatsByProductId(...)`.
  - `backend/src/main/java/com/smartshop/modules/review/repository/StoreReviewRepository.java`: Bổ sung `findPublicVisibleReviews(...)` (`@EntityGraph({"user"})` + `EXISTS` subquery cho `mediaFilter`), `findVisibleRatingCountsByStoreId(...)` và `findVisibleMediaStatsByStoreId(...)`.
  - `backend/src/main/java/com/smartshop/modules/review/repository/ReviewReplyRepository.java`: Bổ sung `findWithStoreByReviewTypeAndReviewIdIn(...)` (`@EntityGraph({"store"})`).
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=PublicReviewQueryServiceIntegrationTest,ReviewReportServiceIntegrationTest,ReviewModerationServiceIntegrationTest,ReviewReplyServiceIntegrationTest,StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 33, Failures: 0, Errors: 0, Skipped: 0**.
- **Phần chưa triển khai**: Public/Customer/Seller/Admin Controllers & `SecurityConfig` (`RV-04`), Frontend (`RV-05`–`RV-07`); chưa kiểm thử E2E với Cloudflare R2 thật.
- **Trạng thái tiếp theo**: Chờ review **RV-03G1** (chưa commit/push).

### RV-04A – Public Review Controller (02/12/2026)

- **Mục tiêu**: Triển khai 4 endpoint Public Review API tái sử dụng hoàn toàn `PublicReviewQueryService` và mở quyền truy cập công khai trong `SecurityConfig`.
- **API đã triển khai**:
  - `GET /api/v1/products/{productId}/reviews` (`PUBLIC`) → `ApiResponse<Page<ProductReviewResponse>>`
  - `GET /api/v1/products/{productId}/reviews/summary` (`PUBLIC`) → `ApiResponse<ReviewSummaryResponse>`
  - `GET /api/v1/stores/{storeId}/reviews` (`PUBLIC`) → `ApiResponse<Page<StoreReviewResponse>>`
  - `GET /api/v1/stores/{storeId}/reviews/summary` (`PUBLIC`) → `ApiResponse<ReviewSummaryResponse>`
- **File tạo mới**:
  - `backend/src/main/java/com/smartshop/modules/review/controller/PublicReviewController.java`
  - `backend/src/test/java/com/smartshop/modules/review/PublicReviewControllerIntegrationTest.java`: 2 MockMvc integration tests (với Spring Security filter chain đầy đủ) bao phủ guest access (không token), `VISIBLE`/`HIDDEN`, filter (`rating`, `mediaFilter`, `hasComment`), pagination & cap `size <= 50`, `404 PRODUCT_NOT_FOUND` / `STORE_NOT_FOUND`, `400` invalid query params, wrapper `ApiResponse<T>`, và không lộ `email`/`passwordHash`.
- **File chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/security/SecurityConfig.java`: Chỉ bổ sung `HttpMethod.GET` `.permitAll()` cho 4 route Public Review nêu trên; không thay đổi JWT authentication hoặc quyền `CUSTOMER`, `SELLER`, `ADMIN`.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=PublicReviewControllerIntegrationTest,PublicReviewQueryServiceIntegrationTest,ReviewReportServiceIntegrationTest,ReviewModerationServiceIntegrationTest,ReviewReplyServiceIntegrationTest,StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,AuthControllerIntegrationTest,UserRoleIntegrationTest,JwtServiceTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 50, Failures: 0, Errors: 0, Skipped: 1** (1 test skipped sẵn có trong `UserRoleIntegrationTest`; toàn bộ Review tests và `PublicReviewControllerIntegrationTest` pass 100%).
- **Phần chưa triển khai**: Customer Review Controller, Seller Reply Controller, Customer Report Controller, Admin Moderation Controller và Frontend (`RV-05`–`RV-07`); chưa kiểm thử E2E với Cloudflare R2 thật.
- **Trạng thái tiếp theo**: Chờ review **RV-04A** (chưa commit/push).

### RV-04B – Customer Review Controller (02/12/2026)

- **Mục tiêu**: Triển khai REST Controller cho Customer Product/Store Review CRUD và Customer Report, tái sử dụng `ProductReviewService`, `StoreReviewService` và `ReviewReportService`.
- **API đã triển khai**:
  - `POST /api/v1/reviews/products` (`CUSTOMER`, `201 Created`) → `ApiResponse<ProductReviewResponse>`
  - `PUT /api/v1/reviews/products/{reviewId}` (`CUSTOMER`, `200 OK`) → `ApiResponse<ProductReviewResponse>` (dùng `ReviewUpdateRequest` chỉ gồm `rating`, `comment`, `mediaIds`)
  - `DELETE /api/v1/reviews/products/{reviewId}` (`CUSTOMER`, `200 OK`) → `ApiResponse.ok("Product review deleted", null)`
  - `POST /api/v1/reviews/stores` (`CUSTOMER`, `201 Created`) → `ApiResponse<StoreReviewResponse>`
  - `PUT /api/v1/reviews/stores/{reviewId}` (`CUSTOMER`, `200 OK`) → `ApiResponse<StoreReviewResponse>` (dùng `ReviewUpdateRequest`)
  - `DELETE /api/v1/reviews/stores/{reviewId}` (`CUSTOMER`, `200 OK`) → `ApiResponse.ok("Store review deleted", null)`
  - `POST /api/v1/reviews/{reviewType}/{reviewId}/reports` (`CUSTOMER`, `201 Created`) → `ApiResponse<ReviewReportResponse>`
- **File tạo mới**:
  - `backend/src/main/java/com/smartshop/modules/review/controller/CustomerReviewController.java`: Gắn `@PreAuthorize("hasRole('CUSTOMER')")`, lấy `userId` từ `@AuthenticationPrincipal CustomUserDetails`.
  - `backend/src/main/java/com/smartshop/modules/review/dto/ReviewUpdateRequest.java`: DTO cho `PUT` cập nhật Product/Store Review không bắt buộc `orderItemId`/`sellerOrderId`.
  - `backend/src/test/java/com/smartshop/modules/review/CustomerReviewControllerIntegrationTest.java`: 4 MockMvc integration tests (Spring Security filter chain đầy đủ trên `smartshop_test`) bao phủ Guest `401`, Seller/Admin `403`, principal `userId`, Product/Store Review CRUD, `ReturnRequest` lock, `HIDDEN` edit/delete, self-report `403`, report `HIDDEN` `404`, duplicate report `409` (kể cả sau `DISMISSED`), Hard Delete xóa Reply/Reports + giữ Moderation Log + `MediaDeleteOutbox` và rollback.
- **File chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/security/SecurityConfig.java`: Bổ sung `.requestMatchers("/api/v1/reviews", "/api/v1/reviews/**").hasRole("CUSTOMER")`.
  - `backend/src/main/java/com/smartshop/modules/review/service/ReviewReportService.java`: Bổ sung kiểm tra `status == ReviewStatus.VISIBLE` (`404 REVIEW_NOT_FOUND` nếu không `VISIBLE`) và chặn tự report Review của chính mình (`403 ACCESS_DENIED`); giữ nguyên mã lỗi `REVIEW_REPORT_ALREADY_EXISTS` chờ Project Owner quyết định đồng bộ với `REPORT_ALREADY_EXISTS` trong `docs/13-Review-Design.md` mục 5.4.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=CustomerReviewControllerIntegrationTest,PublicReviewControllerIntegrationTest,PublicReviewQueryServiceIntegrationTest,ReviewReportServiceIntegrationTest,ReviewModerationServiceIntegrationTest,ReviewReplyServiceIntegrationTest,StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,AuthControllerIntegrationTest,UserRoleIntegrationTest,JwtServiceTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 54, Failures: 0, Errors: 0, Skipped: 1** (1 test skipped sẵn có trong `UserRoleIntegrationTest`; toàn bộ `CustomerReviewControllerIntegrationTest` 4/4 và các Review tests pass 100%).
- **Phần chưa triển khai**: Seller Reply Controller, Admin Moderation Controller, Order Review Eligibility API (`GET /api/v1/orders/{orderId}/review-status`) và Frontend (`RV-05`–`RV-07`); chưa đồng bộ mã lỗi `REVIEW_REPORT_ALREADY_EXISTS` ↔ `REPORT_ALREADY_EXISTS`; chưa kiểm thử E2E với Cloudflare R2 thật.
- **Trạng thái tiếp theo**: Chờ review **RV-04B** (chưa commit/push).

### RV-04C – Seller Reply Controller (02/12/2026)

- **Mục tiêu**: Triển khai REST Controller quản lý Seller Reply cho Product Review và Store Review theo mục 5.3 của `docs/13-Review-Design.md`.
- **API đã triển khai**:
  - `PUT /api/v1/seller/reviews/{reviewType}/{reviewId}/reply` (`SELLER`, `200 OK`) → `ApiResponse<ReviewReplyResponse>` (upsert: tạo mới nếu chưa có, cập nhật nếu đã tồn tại).
  - `DELETE /api/v1/seller/reviews/{reviewType}/{reviewId}/reply` (`SELLER`, `200 OK`) → `ApiResponse.ok("Seller reply deleted", null)`.
- **File tạo mới**:
  - `backend/src/main/java/com/smartshop/modules/review/controller/SellerReviewReplyController.java`: Gắn `@PreAuthorize("hasRole('SELLER')")`, lấy `sellerUserId` từ `@AuthenticationPrincipal CustomUserDetails`.
  - `backend/src/test/java/com/smartshop/modules/review/SellerReviewReplyControllerIntegrationTest.java`: 3 MockMvc integration tests (Spring Security filter chain đầy đủ trên `smartshop_test`) bao phủ Guest `401`, Customer/Admin `403`, bỏ qua spoofed IDs trong body, validation `replyText`, Product & Store Reply upsert/update (giữ `createdAt`, cập nhật `updatedAt`, không đổi rating/comment/media của Customer), ownership `403`, `HIDDEN` chặn `PUT` (`409 REVIEW_HIDDEN`) nhưng cho `DELETE` (`200`), và concurrency (`PUT` song song không tạo duplicate, `DELETE` song song trả `200` + `404`, `PUT` song song với Customer Hard Delete không lỗi `500`).
- **File chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/modules/review/service/ReviewReplyService.java`: Bổ sung `upsertReply(sellerUserId, reviewType, reviewId, request)` giữ nguyên thứ tự khóa (Review cha `FOR UPDATE` → kiểm tra ownership & `VISIBLE` → `lockByReviewTypeAndReviewIdForUpdate` → cập nhật hoặc insert mới với guard `DataIntegrityViolationException`).
- **Quy tắc Security**: Giữ nguyên rule `.requestMatchers("/api/v1/seller/**").hasRole("SELLER")` trong `SecurityConfig.java`, kết hợp `@PreAuthorize("hasRole('SELLER')")` trên Controller; không sửa `SecurityConfig.java`.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=SellerReviewReplyControllerIntegrationTest,ReviewReplyServiceIntegrationTest,CustomerReviewControllerIntegrationTest,PublicReviewControllerIntegrationTest,PublicReviewQueryServiceIntegrationTest,ReviewReportServiceIntegrationTest,ReviewModerationServiceIntegrationTest,StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,AuthControllerIntegrationTest,UserRoleIntegrationTest,JwtServiceTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 57, Failures: 0, Errors: 0, Skipped: 1** (1 test skipped sẵn có trong `UserRoleIntegrationTest`; `SellerReviewReplyControllerIntegrationTest` 3/3 và toàn bộ Review tests pass 100%).
- **Phần chưa triển khai**: Admin Moderation Controller, Order Review Eligibility API (`GET /api/v1/orders/{orderId}/review-status`) và Frontend (`RV-05`–`RV-07`); chưa kiểm thử E2E với Cloudflare R2 thật.
- **Trạng thái tiếp theo**: Đã commit trên `main` (`474ad3c`).

### RV-04D – Admin Moderation Controller (02/12/2026)

- **Mục tiêu**: Triển khai 3 API quản trị Report và Moderation Review theo mục 5.4 của `docs/13-Review-Design.md`, tái sử dụng `ReviewModerationService`, `ReviewReportRepository` và `ReviewMapper`.
- **API đã triển khai**:
  - `GET /api/v1/admin/reviews/reports` (`ADMIN`, `200 OK`) → `ApiResponse<Page<ReviewReportResponse>>` (lọc `status` tùy chọn `PENDING|RESOLVED_HIDDEN|DISMISSED`, phân trang `page=0`, `size=10`, tối đa `50`, sắp xếp `createdAt DESC, id DESC`).
  - `PUT /api/v1/admin/reviews/reports/{reportId}` (`ADMIN`, `200 OK`) → `ApiResponse<ReviewReportResponse>` (`action`: `RESOLVE_HIDE | DISMISS`, `resolutionNote` ≤ 1000 ký tự).
  - `PUT /api/v1/admin/reviews/{reviewType}/{reviewId}/moderation` (`ADMIN`, `200 OK`) → `ApiResponse<ReviewModerationLogResponse>` (`action`: `HIDE | UNHIDE`, `reason` ≤ 1000 ký tự).
- **File tạo mới**:
  - `backend/src/main/java/com/smartshop/modules/review/controller/AdminReviewModerationController.java`: Gắn `@PreAuthorize("hasRole('ADMIN')")`, lấy `adminUserId` từ `@AuthenticationPrincipal CustomUserDetails`.
  - `backend/src/main/java/com/smartshop/modules/review/dto/AdminReviewReportHandleRequest.java`
  - `backend/src/main/java/com/smartshop/modules/review/dto/AdminReviewModerationRequest.java`
  - `backend/src/test/java/com/smartshop/modules/review/AdminReviewModerationControllerIntegrationTest.java`: 4 MockMvc integration tests (Spring Security filter chain đầy đủ + Hibernate `Statistics` trên `smartshop_test`) bao phủ Guest `401`, Customer/Seller `403`, bỏ qua spoofed IDs, GET Reports filter/pagination/cap `50`/no N+1 (`<= 6` queries), `RESOLVE_HIDE` (`VISIBLE` & đã `HIDDEN`), `DISMISS`, `HIDE`/`UNHIDE` + no-op, validation `400`, `404`/`409`, concurrency giữa 2 Admin, bảo toàn `ReviewModerationLog` (`report_id = NULL`) sau Hard Delete Review, và rollback transaction.
- **File chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/modules/review/service/ReviewModerationService.java`: Bổ sung `getReportsForAdmin(adminUserId, status, page, size)` tái sử dụng `findByStatusOrderByCreatedAtDescIdDesc` / `findAllByOrderByCreatedAtDescIdDesc` (với `@EntityGraph({"reporterUser", "handledByUser"})`) để Controller không gọi Repository trực tiếp.
- **Quy tắc Security**: Giữ nguyên rule `.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")` trong `SecurityConfig.java`, kết hợp `@PreAuthorize("hasRole('ADMIN')")` trên Controller; không sửa `SecurityConfig.java`.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=AdminReviewModerationControllerIntegrationTest,ReviewModerationServiceIntegrationTest,ReviewReportServiceIntegrationTest,CustomerReviewControllerIntegrationTest,PublicReviewControllerIntegrationTest,SellerReviewReplyControllerIntegrationTest,PublicReviewQueryServiceIntegrationTest,ReviewReplyServiceIntegrationTest,StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,AuthControllerIntegrationTest,UserRoleIntegrationTest,JwtServiceTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 61, Failures: 0, Errors: 0, Skipped: 1** (1 test skipped sẵn có trong `UserRoleIntegrationTest`; `AdminReviewModerationControllerIntegrationTest` 4/4 và toàn bộ Review tests pass 100%).
- **Phần chưa triển khai**: Order Review Eligibility API (`GET /api/v1/orders/{orderId}/review-status`) và Frontend (`RV-05`–`RV-07`); chưa đồng bộ mã lỗi `REVIEW_REPORT_ALREADY_EXISTS` ↔ `REPORT_ALREADY_EXISTS` trong `docs/13-Review-Design.md` mục 5.4; chưa kiểm thử E2E với Cloudflare R2 thật.
- **Trạng thái tiếp theo**: Đã commit trên `main` (`05d0225`).

### RV-04E – Order Review Eligibility API (02/12/2026)

- **Mục tiêu**: Triển khai `GET /api/v1/orders/{orderId}/review-status` (`CUSTOMER`) trả về trạng thái đủ điều kiện tạo/sửa/xóa Store Review (cấp `SellerOrder`) và Product Review (cấp `OrderItem`) theo mục 5.2 của `docs/13-Review-Design.md`.
- **API đã triển khai**:
  - `GET /api/v1/orders/{orderId}/review-status` (`CUSTOMER`, `200 OK`) → `ApiResponse<OrderReviewStatusResponse>`.
- **File tạo mới**:
  - `backend/src/main/java/com/smartshop/modules/review/controller/OrderReviewEligibilityController.java`: Gắn `@PreAuthorize("hasRole('CUSTOMER')")`, lấy `customerUserId` từ `@AuthenticationPrincipal CustomUserDetails`.
  - `backend/src/main/java/com/smartshop/modules/review/service/OrderReviewEligibilityService.java`: Kiểm tra ownership qua `OrderRepository.findByIdAndUserId(...)` (`404 ORDER_NOT_FOUND`), batch-load `SellerOrder`, `OrderItem` (kèm `variant`/`product`), `StoreReview`, `ProductReview` và `ReturnRequest` locking status (`REQUESTED|APPROVED|DISPUTED|RETURN_SHIPPED|RETURN_RECEIVED|REFUNDED`), tính `canCreate`, `canEdit`, `canDelete`, `lockReason` (`ORDER_NOT_DELIVERED`, `REVIEW_HIDDEN`, `REVIEW_LOCKED_BY_RETURN`, hoặc `null`), `reviewId`, `reviewStatus`.
  - `backend/src/main/java/com/smartshop/modules/review/dto/OrderReviewStatusResponse.java`
  - `backend/src/main/java/com/smartshop/modules/review/dto/SellerOrderReviewStatusResponse.java`
  - `backend/src/main/java/com/smartshop/modules/review/dto/OrderItemReviewStatusResponse.java`
  - `backend/src/main/java/com/smartshop/modules/review/dto/ReviewEligibilityResponse.java`
  - `backend/src/test/java/com/smartshop/modules/review/OrderReviewEligibilityControllerIntegrationTest.java`: 3 MockMvc integration tests (Spring Security filter chain đầy đủ + Hibernate `Statistics` trên `smartshop_test`) bao phủ Guest `401`, Seller/Admin `403`, Customer khác `404`, missing order `404`, đa `SellerOrder` & đa `OrderItem`, `VISIBLE`/`HIDDEN`/non-`DELIVERED`, toàn bộ 8 trạng thái `ReturnRequestStatus` (`REQUESTED..REFUNDED` khóa CREATE/EDIT nhưng giữ DELETE; `REJECTED`/`CANCELLED` mở lại), không lộ `email`/`passwordHash`, và query count cố định (`<= 9` statements).
- **File chỉnh sửa**:
  - `backend/src/main/java/com/smartshop/modules/order/repository/OrderItemRepository.java`: Bổ sung `findWithVariantAndProductBySellerOrderIdInOrderByIdAsc(...)` (`@EntityGraph({"variant", "variant.product"})`).
  - `backend/src/main/java/com/smartshop/modules/returns/repository/ReturnRequestRepository.java`: Bổ sung `findLockedSellerOrderIds(...)` batch query theo `Collection<Long> sellerOrderIds`.
  - `backend/src/main/java/com/smartshop/security/SecurityConfig.java`: Bổ sung `.requestMatchers(HttpMethod.GET, "/api/v1/orders/{orderId}/review-status").hasRole("CUSTOMER")`.
- **Lệnh & kết quả kiểm thử**:
  - `backend\mvnw.cmd -f backend\pom.xml test "-Dtest=OrderReviewEligibilityControllerIntegrationTest,AdminReviewModerationControllerIntegrationTest,CustomerReviewControllerIntegrationTest,PublicReviewControllerIntegrationTest,SellerReviewReplyControllerIntegrationTest,PublicReviewQueryServiceIntegrationTest,ReviewModerationServiceIntegrationTest,ReviewReportServiceIntegrationTest,ReviewReplyServiceIntegrationTest,StoreReviewServiceIntegrationTest,ProductReviewServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest,ReviewDtoAndMapperTest,OrderHistoryIntegrationTest,ReturnIntegrationTest,AuthControllerIntegrationTest,UserRoleIntegrationTest,JwtServiceTest,BackendApplicationTests"` (trên `smartshop_test`, mock `StorageProvider`): **BUILD SUCCESS** — **Tests run: 70, Failures: 0, Errors: 0, Skipped: 1** (1 test skipped sẵn có trong `UserRoleIntegrationTest`; `OrderReviewEligibilityControllerIntegrationTest` 3/3 và toàn bộ Review/Order/Return/Security tests pass 100%).
- **Phần chưa triển khai**: Frontend (`RV-05`–`RV-07`); chưa đồng bộ mã lỗi `REVIEW_REPORT_ALREADY_EXISTS` ↔ `REPORT_ALREADY_EXISTS` trong `docs/13-Review-Design.md` mục 5.4; chưa kiểm thử E2E với Cloudflare R2 thật.
- **Trạng thái tiếp theo**: Chờ review **RV-04E** (chưa commit/push).

### RV-05A – Frontend Design System Foundation & Public Review Experience (02/12/2026)

- **Mục tiêu**: Chuẩn hóa Design System (`design-system/smartshop/MASTER.md` + semantic CSS tokens trong `frontend/src/index.css`) theo hướng dẫn UI/UX Pro Max và triển khai trải nghiệm Public Product/Store Review trên `ProductDetailPage` và `StoreDetailPage`.
- **File tạo mới**:
  - `design-system/smartshop/MASTER.md`: Tài liệu Design System kế thừa bảng màu Blue/Slate & Geist Variable Font hiện có, bổ sung semantic tokens (`--success`, `--warning`, `--info`, `--star-filled`, `--star-empty`), typography, spacing/radius, breakpoints, touch target `44×44px`, accessibility và motion guidelines.
  - `frontend/src/components/ui/badge.jsx`: Component `Badge` tái sử dụng theo chuẩn shadcn/ui + CVA.
  - `frontend/src/features/review/api/publicReviewApi.js`: Client gọi 4 endpoint Public Review (`/products/{id}/reviews`, `/products/{id}/reviews/summary`, `/stores/{id}/reviews`, `/stores/{id}/reviews/summary`).
  - `frontend/src/features/review/hooks/usePublicReviews.js`: TanStack Query hooks (`usePublicReviewSummary`, `usePublicReviewList` với `keepPreviousData` khi chuyển trang/bộ lọc).
  - `frontend/src/features/review/utils/reviewFormatters.js`: Formatter ngày tháng, initials avatar, average rating và danh sách `REVIEW_MEDIA_FILTERS`.
  - `frontend/src/features/review/components/`: `StarRating.jsx`, `ReviewSummary.jsx`, `ReviewFilterBar.jsx`, `ReviewMediaGallery.jsx` (kèm Lightbox ảnh/video hỗ trợ bàn phím ESC/Left/Right), `SellerReplyCard.jsx`, `ReviewCard.jsx` (expand/collapse bình luận dài), `ReviewPagination.jsx`, `ReviewSection.jsx` (đầy đủ Skeleton, Empty, Filtered Empty, Error + Retry).
- **File chỉnh sửa**:
  - `frontend/src/index.css`: Bổ sung CSS variables semantic (`--success`, `--warning`, `--info`, `--star-filled`, `--star-empty`) vào `:root` và `@theme inline`.
  - `frontend/src/features/catalog/pages/ProductDetailPage.jsx`: Tích hợp `<ReviewSection targetType="PRODUCT" targetId={product.id} />`.
  - `frontend/src/features/store/pages/StoreDetailPage.jsx`: Tích hợp `<ReviewSection targetType="STORE" targetId={store.id} />`.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 3 warnings sẵn có ở các file cũ (`button.jsx`, `StoreStatusBadge.jsx`, `SellerProductFormPage.jsx`), 0 warnings trong các file RV-05A.
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`dist/assets/index-*.js`, `built in 3.17s`), 0 errors.
- **Phần chưa triển khai**: Form Customer tạo/sửa/xóa Review & Report, Seller Reply Management, Admin Moderation UI (`RV-05B`–`RV-07`); chưa kiểm thử trực tiếp trên trình duyệt sống trong phiên này (chỉ kiểm tra tĩnh qua `oxlint` và `vite build`).
- **Trạng thái tiếp theo**: Chờ review **RV-05A** (chưa commit/push).

### RV-05A-FIX1 – Fix Product Review Section Desktop Grid Layout (02/12/2026)

- **Nguyên nhân gốc**: Trong `ProductDetailPage.jsx`, container cha dùng `grid gap-6 lg:grid-cols-12` (gallery `lg:col-span-5`, thông tin sản phẩm `lg:col-span-7`), còn `<ReviewSection />` là phần tử con trực tiếp chưa có `lg:col-span-12` nên bị CSS Grid xếp vào 1/12 cột trên desktop.
- **File chỉnh sửa**:
  - `frontend/src/features/review/components/ReviewSection.jsx`: Cập nhật `className` của `<section>` thành `min-w-0 w-full lg:col-span-12 space-y-4 border-t border-border/60 pt-6`; giữ nguyên cấu trúc `ProductDetailPage.jsx` và không ảnh hưởng `StoreDetailPage.jsx`.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors** (3 warnings sẵn có ở file cũ).
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`built in 1.95s`, 0 errors).
- **Trạng thái tiếp theo**: Chờ review **RV-05A-FIX1** (chưa commit/push).

### RV-05B – Customer Review UI (Product Review & Store Review) (02/12/2026)

- **Mục tiêu**: Triển khai giao diện Customer xem trạng thái đánh giá đơn hàng, tạo/sửa/xóa Product Review & Store Review kèm upload ảnh/video và gửi báo cáo vi phạm (`FRONTEND ONLY`).
- **API đã tích hợp**:
  - `GET /api/v1/orders/{orderId}/review-status`
  - `POST /api/v1/reviews/products`, `PUT /api/v1/reviews/products/{reviewId}`, `DELETE /api/v1/reviews/products/{reviewId}`
  - `POST /api/v1/reviews/stores`, `PUT /api/v1/reviews/stores/{reviewId}`, `DELETE /api/v1/reviews/stores/{reviewId}`
  - `POST /api/v1/reviews/{reviewType}/{reviewId}/reports`
  - Tái sử dụng `mediaApi.uploadMedia` (`PRODUCT_REVIEW` / `STORE_REVIEW`) và `publicReviewApi`.
- **File tạo mới**:
  - `frontend/src/features/review/api/customerReviewApi.js`
  - `frontend/src/features/review/hooks/useCustomerReviews.js`
  - `frontend/src/features/review/schemas/reviewSchemas.js`
  - `frontend/src/features/review/components/ReviewMediaPicker.jsx`: Chọn/upload tối đa 5 ảnh + 1 video, preview, tiến trình %, retry, xóa media và giữ media cũ khi Edit.
  - `frontend/src/features/review/components/ReviewFormDialog.jsx`: Form Create/Edit dùng chung cho Product & Store Review (1–5 sao, 4 gợi ý viết nhận xét không chấm điểm riêng, comment ≤ 2000 ký tự, `ReviewMediaPicker`).
  - `frontend/src/features/review/components/DeleteReviewDialog.jsx`: Hộp thoại xác nhận xóa vĩnh viễn Review.
  - `frontend/src/features/review/components/ReviewReportDialog.jsx`: Hộp thoại báo cáo đánh giá (`SPAM`, `OFFENSIVE`, `FAKE_REVIEW`, `INAPPROPRIATE_MEDIA`, `OTHER`, `reasonDetail` ≤ 1000 ký tự, bước xác nhận và xử lý 403/409).
  - `frontend/src/features/review/components/OrderReviewEligibilityBar.jsx`: Hiển thị trạng thái đánh giá, `lockReason` (`ORDER_NOT_DELIVERED`, `REVIEW_HIDDEN`, `REVIEW_LOCKED_BY_RETURN`) và nút thao tác theo đúng cờ `canCreate`/`canEdit`/`canDelete` từ Backend.
- **File chỉnh sửa**:
  - `frontend/src/features/review/utils/reviewFormatters.js`: Bổ sung `getReviewLockReasonMessage` và `mapReviewErrorMessage`.
  - `frontend/src/features/review/components/ReviewCard.jsx` & `ReviewSection.jsx`: Bổ sung nút `Báo cáo` chỉ hiển thị cho `CUSTOMER` và `ReviewReportDialog`.
  - `frontend/src/features/order/pages/OrderDetailPage.jsx`: Tích hợp `useOrderReviewStatus`, `OrderReviewEligibilityBar` ở cấp `SellerOrder` (Store Review) và `OrderItem` (Product Review), cùng `ReviewFormDialog` và `DeleteReviewDialog`.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 5 warnings (3 warnings sẵn có + 2 warning `set-state-in-effect` khi reset state trong modal open effect).
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`built in 1.88s`, 0 errors).
- **Phần chưa triển khai / chưa kiểm tra**: Seller Reply Management UI, Admin Moderation UI (`RV-05C`+); chưa chạy test trên trình duyệt sống với Backend/R2 thật trong phiên này.
- **Trạng thái tiếp theo**: Chờ review **RV-05B** (chưa commit/push).

### RV-05B-FIX1 – Stabilize Review Form State During Media Upload (02/12/2026)

- **Nguyên nhân gốc**: `useEffect` trong `ReviewFormDialog.jsx` vừa reset form/media vừa đăng ký phím `Escape`, lại phụ thuộc vào `onClose`, `isSubmitting` và `mediaState.isUploading`, khiến form và danh sách `mediaIds` bị reset khi đang upload ảnh/video hoặc khi component cha re-render.
- **File chỉnh sửa**:
  - `frontend/src/features/review/components/ReviewFormDialog.jsx`: Tách phần nội dung form thành `ReviewFormContent` gắn `key={`${mode}-${targetType}-${initialReview?.id ?? 'new'}`}` để chỉ khởi tạo form/media khi mở dialog hoặc đổi đối tượng đánh giá; tách listener phím `Escape` sang `useEffect([open])` đọc `escapeStateRef` (`blocked: isSubmitting || isUploadingMedia`, `onClose`) để tránh stale closure và không reset state khi upload/submit; đồng thời loại bỏ hoàn toàn cảnh báo `set-state-in-effect` tại `ReviewFormDialog.jsx`.
- **Rà soát `ReviewMediaPicker.jsx`**: Giữ nguyên API/validation/giới hạn (5 ảnh + 1 video), cleanup `URL.revokeObjectURL` khi unmount/xóa item, đồng bộ `mediaIds`/`isUploading`/`hasErrors` qua callback `useCallback` ổn định.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 4 warnings (3 warnings sẵn có ở file cũ + 1 warning ở `ReviewReportDialog.jsx`, **0 warnings ở `ReviewFormDialog.jsx`**).
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`built in 1.87s`, 0 errors).
  - *Lưu ý*: Chưa có automated frontend test framework và chưa chạy kiểm thử runtime trực tiếp trên trình duyệt sống trong phiên này.
- **Trạng thái tiếp theo**: Chờ review **RV-05B-FIX1** (chưa commit/push).

### RV-05C – Seller Reply Management UI (02/12/2026)

- **Mục tiêu**: Triển khai giao diện Seller quản lý phản hồi đánh giá (`SellerReply`) cho Store Review và Product Review tại `/seller/reviews` (`FRONTEND ONLY`).
- **File tạo mới**:
  - `frontend/src/features/review/api/sellerReviewApi.js`: Client cho `PUT /api/v1/seller/reviews/{reviewType}/{reviewId}/reply` và `DELETE /api/v1/seller/reviews/{reviewType}/{reviewId}/reply`.
  - `frontend/src/features/review/hooks/useSellerReplies.js`: `useSellerMyStore`, `useSellerProductsForReview` (phân trang), `useUpsertSellerReplyMutation` và `useDeleteSellerReplyMutation` (invalidate đúng query Public Review tương ứng).
  - `frontend/src/features/review/components/SellerReplyFormDialog.jsx`: Form tạo/sửa phản hồi (bắt buộc, trim khi submit, tối đa 2000 ký tự, bộ đếm ký tự, tách `SellerReplyFormContent` tránh reset form khi re-render, chặn `Escape` khi đang submit).
  - `frontend/src/features/review/components/DeleteSellerReplyDialog.jsx`: Hộp thoại xác nhận xóa phản hồi của cửa hàng (giữ nguyên đánh giá của khách hàng).
  - `frontend/src/features/review/pages/SellerReviewsPage.jsx`: Trang `/seller/reviews` gồm 2 tab `Đánh giá cửa hàng` và `Đánh giá sản phẩm` (chọn sản phẩm phân trang, chỉ tải Review khi chọn sản phẩm hợp lệ, giữ nguyên đánh giá của Customer, hỗ trợ tạo/sửa/xóa Reply, Skeleton/Empty/Error+Retry).
- **File chỉnh sửa**:
  - `frontend/src/features/review/schemas/reviewSchemas.js`: Bổ sung `sellerReplySchema`.
  - `frontend/src/features/review/utils/reviewFormatters.js`: Bổ sung thông báo lỗi `REVIEW_NOT_FOUND`, `REVIEW_REPLY_NOT_FOUND`, `UNAUTHORIZED` (401).
  - `frontend/src/features/review/hooks/usePublicReviews.js`: Giới hạn `placeholderData` chỉ giữ dữ liệu cũ khi cùng `targetId` (tránh nháy dữ liệu sản phẩm cũ khi đổi sản phẩm).
  - `frontend/src/features/review/components/ReviewCard.jsx`: Bổ sung prop `footer` để gắn thanh thao tác Seller Reply.
  - `frontend/src/routes/AppRouter.jsx`: Thêm route `/seller/reviews` dưới `ProtectedRoute` (`allowedRoles={['SELLER']}`).
  - `frontend/src/components/layout/AppShell.jsx`: Thêm mục `Đánh giá` (`/seller/reviews`) vào điều hướng Seller.
- **Lệnh & kết quả kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 4 warnings sẵn có từ trước (**0 warnings ở toàn bộ file RV-05C**).
  - `npm.cmd --prefix frontend run build` (`vite build`): **Thành công** (`built in 2.77s`, 0 errors).
  - *Lưu ý*: Chưa kiểm thử runtime trên trình duyệt sống với Backend thật trong phiên này.
- **Giới hạn kỹ thuật**: Public Review API chỉ trả Review `VISIBLE`; do đó giao diện chưa thể liệt kê/xóa Reply thuộc Review `HIDDEN` nếu chưa có Seller Review Listing API riêng ở phase sau.
- **Trạng thái tiếp theo**: Chờ review **RV-05C** (chưa commit/push) trước khi chuyển sang Admin Moderation UI (`RV-05D`).

### RV-05D – Admin Review Moderation UI (02/12/2026)

- **Phạm vi**: Frontend only (`frontend/`). Không thay đổi Backend, Database, API Contract hoặc Business Rules.
- **Route & Navigation**:
  - Thêm route `/admin/reviews` trong `frontend/src/routes/AppRouter.jsx` với `ProtectedRoute allowedRoles={['ADMIN']}`.
  - Thêm mục điều hướng `Kiểm duyệt đánh giá` (icon `ShieldAlert`) trong `frontend/src/components/layout/AppShell.jsx` cho role `ADMIN`.
- **Tích hợp API Admin Moderation**:
  - `frontend/src/features/review/api/adminReviewApi.js`: tích hợp `GET /api/v1/admin/reviews/reports` (`status`, `page`, `size`), `PUT /api/v1/admin/reviews/reports/{reportId}` (`RESOLVE_HIDE` | `DISMISS`, `resolutionNote`), và `PUT /api/v1/admin/reviews/{reviewType}/{reviewId}/moderation` (`HIDE` | `UNHIDE`, `reason`).
  - `frontend/src/features/review/hooks/useAdminReviewModeration.js`: `adminReviewKeys`, `useAdminReviewReports` (`keepPreviousData`), `useHandleReviewReportMutation`, `useModerateReviewMutation` (invalidate cả `adminReviewKeys.all` và `publicReviewKeys.all`).
- **UI/UX Components, Validation & Formatters**:
  - `frontend/src/features/review/schemas/reviewSchemas.js`: thêm `adminModerationNoteSchema` (optional note tối đa 1000 ký tự).
  - `frontend/src/features/review/utils/reviewFormatters.js`: thêm `REVIEW_REPORT_NOT_FOUND`, `REVIEW_REPORT_ALREADY_HANDLED`, `REPORT_REASON_LABELS`, `getReportReasonLabel`.
  - `frontend/src/features/review/components/AdminReviewReportStatusBadge.jsx`: badge trạng thái `PENDING`, `RESOLVED_HIDDEN`, `DISMISSED`.
  - `frontend/src/features/review/components/AdminReviewReportDialog.jsx`: modal xác nhận `RESOLVE_HIDE` / `DISMISS` kèm `resolutionNote` (≤ 1000 ký tự).
  - `frontend/src/features/review/components/AdminReviewModerationDialog.jsx`: modal xác nhận `UNHIDE` / `HIDE` trực tiếp theo `reviewType` và `reviewId` kèm `reason` (≤ 1000 ký tự).
  - `frontend/src/features/review/components/AdminReviewReportCard.jsx`: hiển thị đầy đủ dữ liệu `ReviewReportResponse`, thao tác `Ẩn đánh giá` / `Bác bỏ báo cáo` cho `PENDING` và `Khôi phục đánh giá` (`UNHIDE`) cho `RESOLVED_HIDDEN`.
  - `frontend/src/features/review/pages/AdminReviewModerationPage.jsx`: bộ lọc trạng thái (`Tất cả`, `Chờ xử lý`, `Đã ẩn đánh giá`, `Đã bác bỏ`), phân trang `ReviewPagination`, Skeleton/Empty/Error+Retry states.
- **Giới hạn API được xử lý minh bạch**:
  - Backend chưa có API lấy danh sách toàn bộ Review cho Admin, API lấy chi tiết nội dung Review đang `HIDDEN`, hoặc API lấy Moderation Logs. `ReviewReportResponse` cũng không trả `productId`/`storeId` nên UI hiển thị thông báo rõ ràng về giới hạn API thay vì suy đoán dữ liệu.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, 4 pre-existing warnings ngoài phạm vi RV-05D (`button.jsx`, `ReviewReportDialog.jsx`, `StoreStatusBadge.jsx`, `SellerProductFormPage.jsx`), **0 warnings** trong các file RV-05D.
  - `npm.cmd --prefix frontend run build` (`vite build`): **✓ built in 1.91s**, 0 errors (`dist/assets/index-A3oFQS3L.js`, `dist/assets/index-O7Ht9rdD.css`).
  - **Chưa kiểm tra**: Chưa chạy kiểm thử trình duyệt thực tế với Backend đang chạy trong phiên này.
- **Trạng thái tiếp theo**: đã xong module

---

## Video Shopping MVP (VD)

### VD-00 – Video Shopping Technical Audit & VD-01 Readiness Check (02/12/2026)

- **Phạm vi**: Read-only technical audit toàn bộ codebase (Media, User/Auth, Product/Store, Database/Flyway, Backend API/Exceptions, Frontend) đối chiếu với `docs/14-Video-Shopping-Design.md` và `docs/15-Video-Shopping-Technical-Design.md`.
- **Kết quả chính**:
  - Media module đã hỗ trợ thực tế upload `MP4`/`WebM` tối đa 50 MB qua Cloudflare R2, có `MediaDeleteOutboxJob` và `MediaBucketReconciliationService`.
  - Chốt phạm vi MVP được chủ dự án duyệt (v1.3): `CUSTOMER` và `SELLER` đăng video, Guest xem feed/detail/comment công khai, gắn tối đa 1 sản phẩm tùy chọn (cho phép cross-store), không Report/Admin Moderation, không sửa video/comment, không giới hạn cứng thời lượng, hard-delete Video kèm dọn `video_likes`/`video_comments` và detach Media (xóa vật lý R2 qua Outbox khi hết tham chiếu).

### VD-02 (Slice 1) – Media Extension, Product Eligibility & VD-01 Doc Alignment (02/12/2026)

- **Tài liệu**:
  - Giữ nguyên tài liệu gốc `docs/14-Video-Shopping-Design.md` (Version 0.1).
  - Chuẩn hóa tài liệu thiết kế chi tiết tại `docs/15-Video-Shopping-Technical-Design.md` (`Version: 1.3 — VD-01 Approved Technical Design`, `Status: Approved by owner on 02/12/2026`, sửa đánh số 15.1–15.2 và xóa Section 15 bị trùng).
- **Mở rộng Media (`backend/`)**:
  - `MediaEntityType`: thêm `VIDEO`.
  - `MediaPurpose`: thêm `VIDEO_SHOPPING`.
  - `MediaValidationService`: cấu hình `VIDEO_SHOPPING` là `PUBLIC` và chỉ chấp nhận `MediaType.VIDEO` (`video/mp4`, `video/webm`, tối đa 50 MB).
  - `MediaLinkService`: hỗ trợ `MediaEntityType.VIDEO` ↔ `MediaPurpose.VIDEO_SHOPPING` (tối đa `1` video/entity; giữ nguyên toàn bộ luồng attach/detach/outbox dùng chung; phần khóa dòng `videos` `FOR UPDATE` sẽ nối với `VideoRepository` ở Slice 3).
- **Kiểm tra điều kiện gắn sản phẩm (`backend/`)**:
  - `ProductRepository.findActivePublicById`: bổ sung kiểm tra `p.store.deletedAt IS NULL` (cùng `p.deletedAt IS NULL`, `p.status = 'ACTIVE'`, `p.store.status = 'ACTIVE'`, `p.category.status = 'ACTIVE'`).
  - `ProductService.getEligiblePublicProduct`: cung cấp điểm kiểm tra sản phẩm công khai hợp lệ cho cả `CUSTOMER` và `SELLER` gắn sản phẩm thuộc bất kỳ Store nào.
- **Chuẩn bị Slice 2 (chưa triển khai)**:
  - Đã đề xuất SQL `V9__add_video_shopping.sql` (`videos`, `video_likes` với unique `(video_id, user_id)`, `video_comments`) cùng kế hoạch Entity/Repository.
- **Kiểm thử thực tế**:
  - `mvn -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" -Dtest=MediaValidationServiceTest test`: **5/5 passed** (`0 failures`, `0 errors`, `0 skipped`).
  - `mvn -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" "-Dtest=MediaLinkServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest" test` (với MariaDB thực tế): **13/13 passed** (`MediaLinkServiceIntegrationTest`: 11 tests, `ReviewPersistenceAndMediaIntegrationTest`: 2 tests, `0 failures`, `0 errors`, `0 skipped`), xác nhận Media Review hoạt động bình thường.
- **Trạng thái tiếp theo**: **Slice 1 hoàn thành – Slice 2 (`V9__add_video_shopping.sql`, Entity, Repository) chờ duyệt** 
(đã push commit )

### VD-02 (Slice 2) – Database Migration V9, Video Entities & Repositories (02/12/2026)

- **Phạm vi**: Triển khai schema migration, JPA Entity và Repository cho module `video` (chưa triển khai Service, Controller, DTO hoặc Frontend).
- **Database Migration**:
  - `backend/src/main/resources/db/migration/V9__add_video_shopping.sql`: tạo 3 bảng `videos`, `video_likes` (unique constraint `uk_video_likes_video_user` trên `(video_id, user_id)`), `video_comments` (`DATETIME(3)`, `InnoDB`, không `deleted_at`, không `ON DELETE CASCADE` ngoài ý muốn).
- **Entity & Repository (`com.smartshop.modules.video`)**:
  - Entities: `Video`, `VideoLike`, `VideoComment`.
  - Repositories: `VideoRepository` (`lockByIdForUpdate`, `findWithDetailsById`, `findFeedFirstPage`, `findFeedAfterCursor`, `findByUserIdOrderByCreatedAtDescIdDesc`), `VideoLikeRepository` (`existsByVideoIdAndUserId`, `deleteByVideoIdAndUserId`, `deleteByVideoId`, `countByVideoIdIn`, `findLikedVideoIdsByUserIdAndVideoIdIn`), `VideoCommentRepository` (`lockByIdForUpdate`, `findByVideoIdOrderByCreatedAtAscIdAsc`, `deleteByVideoId`, `countByVideoIdIn`).
- **Kiểm thử thực tế**:
  - `mvn -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" "-Dtest=VideoPersistenceIntegrationTest,MediaLinkServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest" test` (với MariaDB thực tế): **15/15 passed** (`VideoPersistenceIntegrationTest`: 2 tests, `MediaLinkServiceIntegrationTest`: 11 tests, `ReviewPersistenceAndMediaIntegrationTest`: 2 tests, `0 failures`, `0 errors`, `0 skipped`).
- **Tồn đọng / Bước tiếp theo**: Cần nối `MediaLinkService.lockAndAuthorizeTargetEntity` (`case VIDEO`) với `VideoRepository.lockByIdForUpdate` trong Slice 3. **Slice 2 hoàn thành – chờ duyệt để chuyển sang Slice 3 (Service & Controller)**.

### VD-02 (Slice 3) – Backend Service, Controller, MediaLinkService Ownership & Security (02/12/2026)

- **Phạm vi**: Triển khai đầy đủ tầng Service, Controller, DTO và phân quyền cho module `video` (chưa triển khai Frontend).
- **MediaLinkService ownership**:
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java`: inject `VideoRepository`, hoàn thiện `case VIDEO` trong `lockAndAuthorizeTargetEntity` bằng `videoRepository.lockByIdForUpdate(entityId)` và kiểm tra `video.getUser().getId().equals(actorUserId)` (trả `403 ACCESS_DENIED` nếu không phải publisher).
- **API & Nghiệp vụ (`com.smartshop.modules.video`)**:
  - `POST /api/v1/videos`: `CUSTOMER` và `SELLER` publish video (`mediaId`, optional `caption` ≤ 2000 ký tự, optional `productId` cross-store qua `ProductService.getEligiblePublicProduct`), flush để lấy `videoId` rồi gắn Media qua `MediaLinkService.attachMedia`.
  - `GET /api/v1/videos/feed` & `GET /api/v1/videos/{videoId}`: Guest và user đăng nhập truy cập; cursor pagination (`createdAt DESC, id DESC`) chống trùng/sót khi trùng timestamp, giới hạn `size` tối đa 20, batch-load Media/Likes/Comments/Product để tránh N+1, ẩn product summary nếu sản phẩm không còn khả dụng.
  - `GET /api/v1/users/me/videos`: danh sách video cá nhân của publisher (phân trang, mới nhất trước).
  - `POST /api/v1/videos/{videoId}/likes` & `DELETE /api/v1/videos/{videoId}/likes`: khóa `videos` `FOR UPDATE` + `VideoLikeRepository.insertIgnore` idempotent theo unique constraint `(video_id, user_id)`.
  - `GET /api/v1/videos/{videoId}/comments`, `POST /api/v1/videos/{videoId}/comments`, `DELETE /api/v1/videos/{videoId}/comments/{commentId}`: Guest đọc công khai, `CUSTOMER`/`SELLER` tạo comment plain-text (trim, ≤ 1000 ký tự), chỉ tác giả xóa được comment.
  - `DELETE /api/v1/videos/{videoId}`: chỉ publisher được hard-delete; thực hiện `lockByIdForUpdate` -> kiểm tra owner -> `MediaLinkService.detachMedia` (khi row `videos` còn tồn tại) -> `deleteByVideoId` Likes & Comments -> xóa `videos` trong cùng transaction; Media hết tham chiếu tự động qua `MediaDeleteOutbox`.
- **Security & Exception Handling**:
  - `backend/src/main/java/com/smartshop/security/SecurityConfig.java`: mở `permitAll` cho `GET` feed/detail/comments; khóa `POST/DELETE` và `/api/v1/users/me/videos` theo role.
  - `backend/src/main/java/com/smartshop/common/exception/GlobalExceptionHandler.java`: xử lý `HttpRequestMethodNotSupportedException` trả `405 METHOD_NOT_ALLOWED`.
- **Kiểm thử thực tế**:
  - `mvn -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" "-Dtest=VideoShoppingIntegrationTest,VideoPersistenceIntegrationTest,MediaValidationServiceTest,MediaLinkServiceIntegrationTest,ReviewPersistenceAndMediaIntegrationTest" test` (với MariaDB thực tế): **25/25 passed** (`VideoShoppingIntegrationTest`: 5, `VideoPersistenceIntegrationTest`: 2, `MediaValidationServiceTest`: 5, `MediaLinkServiceIntegrationTest`: 11, `ReviewPersistenceAndMediaIntegrationTest`: 2; `0 failures`, `0 errors`, `0 skipped`).
- **Tồn đọng / Bước tiếp theo**: **Slice 3 hoàn thành – chờ duyệt để chuyển sang VD-03 / Frontend**.

### VD-03 – Frontend Video Shopping UI (Feed, Player, Likes, Comments, Product Card & My Videos) (02/12/2026)

- **Phạm vi**: Frontend (`frontend/`) tích hợp trực tiếp Backend API từ VD-02 Slice 3; không thay đổi Backend hoặc Database.
- **API & Hooks**:
  - `frontend/src/features/video/api/videoApi.js`: `getFeed`, `getVideoDetail`, `getMyVideos`, `deleteVideo`, `likeVideo`, `unlikeVideo`, `getComments`, `createComment`, `deleteComment`.
  - `frontend/src/features/video/hooks/useVideos.js`: `useVideoFeed` (`useInfiniteQuery` với `nextCursor`), `useVideoDetail`, `useMyVideosQuery`, `useToggleLikeMutation` (optimistic update + rollback), `useVideoCommentsQuery`, `useCreateCommentMutation`, `useDeleteCommentMutation`, `useDeleteVideoMutation`.
- **UI/UX Components & Pages**:
  - `VideoPlayerStage.jsx`: khung dọc 9:16 lấy cảm hứng TikTok trên nền tối tương phản cao, tự động phát duy nhất 1 video active theo `IntersectionObserver` và tạm dừng video ngoài viewport, giới hạn preload trong cửa sổ `±2`, nút Mute toàn cục, nút Play/Pause, loading/error retry, Action Rail bên phải (`44x44px`+) và Product Card gọn liên kết `/products/:id`.
  - `VideoCommentsPanel.jsx`: panel bình luận cố định bên phải trên desktop và bottom sheet trên mobile/tablet; hỗ trợ Guest đọc, `CUSTOMER`/`SELLER` bình luận (≤ 1000 ký tự), phân trang và xóa bình luận của chính mình.
  - `GuestLoginPromptDialog.jsx`, `DeleteVideoDialog.jsx`, `VideoFeedSkeleton.jsx`, `videoFormatters.js`.
  - `VideoFeedPage.jsx` (`/videos`), `VideoDetailPage.jsx` (`/videos/:videoId`), `MyVideosPage.jsx` (`/videos/me`).
  - `AppRouter.jsx` & `AppShell.jsx`: mở route `/videos` và `/videos/:videoId` cho cả Guest và user đăng nhập; hỗ trợ header Guest ("Đăng nhập" / "Đăng ký") và link điều hướng `Video`.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, **0 warnings trong các file VD-03** (chỉ còn 4 warnings sẵn có từ trước).
  - `npm.cmd --prefix frontend run build` (`vite build`): **✓ built**, 0 errors.
  - *Lưu ý*: Chưa chạy kiểm thử trình duyệt sống với Backend đang chạy trong phiên này.
- **Trạng thái tiếp theo**: **VD-03 hoàn thành – chờ duyệt / chuyển sang VD-04 (Upload & Product Tagging UI)** (chưa commit/push).

### VD-04A – Video Publishing Experience (Frontend) (02/12/2026)

- **Phạm vi**: Frontend (`frontend/`) triển khai luồng đăng Video Shopping cho `CUSTOMER` và `SELLER`; không thay đổi Backend hoặc Database.
- **Media & API tích hợp**:
  - `frontend/src/features/media/utils/mediaValidation.js`: bổ sung `VIDEO_SHOPPING` (chỉ nhận `MP4`/`WebM`, tối đa `50 MB`).
  - `frontend/src/features/video/api/videoApi.js` & `useVideos.js`: bổ sung `publishVideo` (`POST /api/v1/videos`) và `usePublishVideoMutation`.
  - Tái sử dụng `mediaApi.uploadMedia` (với `onUploadProgress` thực tế) và `catalogApi.searchPublicProducts` (`GET /api/v1/products/search`).
- **UI/UX Components & Routing**:
  - `frontend/src/features/video/components/VideoProductPicker.jsx`: tìm kiếm sản phẩm công khai SmartShop (không giới hạn Store), hiển thị ảnh, tên, Store, giá và nút bỏ chọn.
  - `frontend/src/features/video/pages/VideoCreatePage.jsx` (`/videos/create`): dropzone & preview dọc 9:16 (Play/Pause, Mute, giải phóng `ObjectURL` khi đổi file/unmount), tiến trình upload thực tế, caption ≤ 2.000 ký tự, chống submit trùng, giữ `mediaId` để retry khi bước tạo Video lỗi.
  - `AppRouter.jsx`, `VideoFeedPage.jsx`, `MyVideosPage.jsx`: bảo vệ `/videos/create` cho `CUSTOMER`/`SELLER` và thêm nút `Đăng video`.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, **0 warnings trong các file VD-04A** (chỉ còn 4 warnings sẵn có từ trước).
  - `npm.cmd --prefix frontend run build` (`vite build`): **✓ built**, 0 errors.
  - *Lưu ý*: Chưa chạy kiểm thử trình duyệt sống với Backend và Cloudflare R2 thật trong phiên này.
- **Trạng thái tiếp theo**: **VD-04A hoàn thành – chờ duyệt** (chưa commit/push).

### VD-04B – Publisher Experience Polish (Frontend) (02/12/2026)

- **Phạm vi**: Rà soát và hoàn thiện UI/UX cho luồng đăng video & quản lý video cá nhân (`frontend/`), đồng bộ giữa `VideoCreatePage.jsx`, `MyVideosPage.jsx`, `VideoFeedPage.jsx`, `VideoDetailPage.jsx`.
- **Cải tiến chính**:
  - `VideoCreatePage.jsx`: thêm chỉ báo 2 bước (`1. Tải video lên` → `2. Xuất bản video`), nhãn nút retry phân biệt rõ lỗi upload (`Thử tải lên lại`) và lỗi tạo video (`Thử đăng lại` giữ nguyên `mediaId`), xử lý cắt tên file dài (`min-w-0 flex-1 truncate`) và `break-words`, nút `Đăng thêm video khác` sau khi xuất bản thành công.
  - `MyVideosPage.jsx`: bổ sung CTA `Đăng video ngay` trong Empty state, thông báo xác nhận sau khi xóa video thành công, tự động lùi trang khi xóa item cuối ở `page > 0`, hiển thị giá sản phẩm trên tag và `break-words` cho caption.
  - `VideoFeedPage.jsx`: bổ sung thông báo xác nhận khi xóa video của chính mình từ Feed.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, **0 warnings trong tất cả file Video Shopping** (chỉ còn 4 warnings sẵn có từ trước).
  - `npm.cmd --prefix frontend run build` (`vite build`): **✓ built**, 0 errors.
  - *Lưu ý*: Chưa chạy kiểm thử E2E trên trình duyệt sống với dữ liệu video thực tế trong phiên này.
- **Trạng thái tiếp theo**: **VD-04B hoàn thành – chờ duyệt trước khi chuyển sang VD-05** (chưa commit/push).

### VD-04C – Video Display & Fullscreen Experience (Frontend) (03/12/2026)

- **Phạm vi**: Chuẩn hóa hiển thị tỷ lệ gốc của video và bổ sung chế độ toàn màn hình (`frontend/` + cập nhật `docs/15-Video-Shopping-Technical-Design.md`); không thay đổi Backend, Database hoặc Media API.
- **Thay đổi chính**:
  - `frontend/src/features/video/components/VideoPlayerStage.jsx`: giữ khung Feed `aspect-[9/16]` trên nền đen `bg-black`, chuyển `<video>` sang `object-contain` để hiển thị đầy đủ video dọc (`9:16`), vuông (`1:1`) và ngang (`16:9`) không bị crop/stretch; bổ sung nút Toàn màn hình (`Fullscreen API` + fallback `webkitEnterFullscreen`), tự động nhận diện video ngang (`videoWidth > videoHeight`) để yêu cầu `screen.orientation.lock('landscape')` best-effort và `unlock()` an toàn khi thoát (nút thoát, `Escape`, nút Back hoặc unmount).
  - `frontend/src/features/video/pages/VideoCreatePage.jsx`: chuyển preview `<video>` sang `object-contain` trên nền đen `bg-black`.
  - `docs/15-Video-Shopping-Technical-Design.md`: ghi nhận quy tắc hiển thị `9:16` frame + `object-fit: contain` + Fullscreen Experience ở mục 9.3.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, **0 warnings trong tất cả file Video Shopping** (chỉ còn 4 warnings sẵn có từ trước).
  - `npm.cmd --prefix frontend run build` (`vite build`): **✓ built**, 0 errors.
  - *Lưu ý*: Chưa chạy kiểm thử tương tác trực tiếp trên thiết bị/trình duyệt thật trong phiên này (đã chuẩn bị checklist kiểm thử thủ công cho người dùng).
- **Trạng thái tiếp theo**: **VD-04C hoàn thành – chờ kiểm thử thủ công / VD-05** (chưa commit/push).

### VD-04D – Video Interaction Experience (Frontend) (03/12/2026)

- **Phạm vi**: Nâng cấp tương tác xem video (`frontend/` + cập nhật `docs/15-Video-Shopping-Technical-Design.md`); không thay đổi Backend, Database hoặc Media API.
- **Thay đổi chính**:
  - `VideoFeedPage.jsx` & `VideoDetailPage.jsx`: ưu tiên âm thanh bật mặc định (`isMuted = false`) dùng chung toàn Feed, giữ trạng thái âm thanh người dùng chọn khi cuộn chuyển video; khi trình duyệt chặn autoplay có âm thanh thì tự động fallback sang muted autoplay và hiển thị nút `Nhấn để bật âm thanh`.
  - `VideoPlayerStage.jsx`: loại bỏ nút Play/Pause dư thừa phía trên nút Like trong Action Rail (giữ Play/Pause trung tâm & chạm video); bổ sung tương tác double-tap / double-click lên vùng video để Like (chỉ Like nếu chưa Like, không gọi trùng và không Unlike nếu đã Like) kèm hiệu ứng tim phóng to/mờ dần tại vị trí nhấn mà không kích hoạt nhầm Play/Pause.
  - `docs/15-Video-Shopping-Technical-Design.md`: cập nhật mục 9.3 ghi nhận quy tắc ưu tiên bật âm thanh + muted fallback và double-tap to Like.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, **0 warnings trong tất cả file Video Shopping** (chỉ còn 4 warnings sẵn có từ trước).
  - `npm.cmd --prefix frontend run build` (`vite build`): **✓ built**, 0 errors.
  - *Lưu ý*: Chưa chạy kiểm thử tương tác trực tiếp trên trình duyệt/thiết bị thật trong phiên này.
- **Trạng thái tiếp theo**: **VD-04D hoàn thành – chờ kiểm thử thủ công / VD-05** (chưa commit/push).

### VD-04E – Responsive Navigation Redesign (Frontend) (03/12/2026)

- **Phạm vi**: Thiết kế lại hệ thống điều hướng `AppShell` để thu gọn header 1 hàng (`56px`) và bổ sung Mobile Side Drawer (`frontend/`); không thay đổi Backend, API hoặc quyền truy cập.
- **Thay đổi chính**:
  - `frontend/src/components/layout/navigationConfig.js`: chuẩn hóa phân nhóm chức năng theo vai trò (`Guest`, `CUSTOMER`, `SELLER`, `ADMIN`) và danh sách primary links cho Desktop.
  - `frontend/src/components/layout/MobileNavDrawer.jsx`: Side Drawer trượt từ cạnh trái trên mobile/tablet (`< lg`), nền trắng, overlay tối nhẹ, khóa cuộn body khi mở, hỗ trợ đóng bằng nút đóng, nhấn ngoài Drawer, `Escape` và tự đóng khi chuyển route.
  - `frontend/src/components/layout/AppShell.jsx`: Header 1 hàng (`h-14`), nút hamburger bên trái trên mobile, menu chính + dropdown `Chức năng` phân nhóm trên desktop, giữ đầy đủ `Giỏ hàng`, `Tài khoản`, `Đăng xuất` (hoặc `Đăng nhập` / `Đăng ký` cho Guest); tự động ẩn header khi cuộn xuống và hiện lại khi cuộn lên.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, **0 warnings trong tất cả file điều hướng mới/sửa** (chỉ còn 4 warnings sẵn có từ trước).
  - `npm.cmd --prefix frontend run build` (`vite build`): **✓ built**, 0 errors.
  - *Lưu ý*: Chưa chạy kiểm thử responsive trực tiếp trên trình duyệt ở các kích thước `375px`, `390px`, `768px`, `1366px`, `1920px` trong phiên này.
- **Trạng thái tiếp theo**: **VD-04E hoàn thành – chờ kiểm thử thủ công / VD-05** (chưa commit/push).

---

## Account Profile & Avatar Management (AC-01A)

### AC-01A (Slice 1) – Backend Profile & Avatar Management (03/12/2026)

- **Phạm vi**: Backend (`backend/`) triển khai API cập nhật hồ sơ (`fullName`, `phone`) và ảnh đại diện (`avatarUrl` qua `MediaLinkService`); không thay đổi Database schema, chưa triển khai Frontend.
- **DTO, Service, Controller & Security**:
  - `UpdateProfileRequest.java`: `fullName` (`@NotBlank`, tối đa 150 ký tự), `phone` (tùy chọn, tối đa 20 ký tự, chuỗi rỗng chuẩn hóa thành `null`).
  - `UpdateAvatarRequest.java`: `mediaId` (`@NotNull`).
  - `UserService.java`: thêm `updateProfile(userId, request)` và `updateAvatar(userId, mediaId)` (`@Transactional`, `lockByIdForUpdate`, kiểm tra `ACTIVE` & `deletedAt == null`, idempotent nếu trùng `mediaId`, detach avatar cũ trước khi attach avatar mới qua `MediaLinkService`, cập nhật `users.avatar_url` từ `StorageProvider.buildPublicUrl`, rollback toàn bộ nếu attach lỗi).
  - `UserController.java`: thêm `PUT /api/v1/users/me` và `PUT /api/v1/users/me/avatar`.
  - `SecurityConfig.java`: phân quyền `/api/v1/users/me`, `/api/v1/users/me/avatar` cho `CUSTOMER`, `SELLER`, `ADMIN`.
- **Kiểm thử thực tế**:
  - `mvn -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" "-Dtest=UserProfileIntegrationTest,MediaLinkServiceIntegrationTest" test` (với MariaDB thực tế): **13/13 passed** (`UserProfileIntegrationTest`: 2, `MediaLinkServiceIntegrationTest`: 11; `0 failures`, `0 errors`, `0 skipped`), **BUILD SUCCESS** (24.893 s).
- **Trạng thái tiếp theo**: **AC-01A Slice 1 hoàn thành – chờ duyệt để chuyển sang Slice 2 (Frontend Profile & Crop 1:1 UI)** (chưa commit/push).

### AC-01A (Slice 2) – Frontend Profile & Avatar Management (03/12/2026)

- **Phạm vi**: Frontend (`frontend/`) triển khai giao diện quản lý hồ sơ cá nhân, crop ảnh đại diện 1:1 và đồng bộ avatar toàn hệ thống; không thay đổi Backend hoặc Database.
- **API & Auth State Sync**:
  - `frontend/src/features/auth/api/authApi.js`: thêm `updateProfile` (`PUT /api/v1/users/me`) và `updateAvatar` (`PUT /api/v1/users/me/avatar`).
  - `frontend/src/features/auth/schemas/authSchemas.js`: thêm `profileUpdateSchema` (`fullName` ≤ 150, `phone` ≤ 20).
  - `frontend/src/stores/authContext.jsx`: thêm `updateCurrentUser` cập nhật trực tiếp React Query cache `['auth', 'me', token]`.
- **Components & UI**:
  - `frontend/src/features/auth/components/AvatarCropDialog.jsx`: modal crop tỷ lệ 1:1 dùng HTML5 Canvas & Pointer Events (không thêm dependency), hỗ trợ kéo di chuyển, phóng to/thu nhỏ (`1x–3x`), live preview 1:1 khớp pixel với ảnh xuất (`512×512` WebP hoặc JPEG fallback), upload `USER_AVATAR` với progress thực tế rồi gọi `PUT /api/v1/users/me/avatar`.
  - `frontend/src/features/auth/pages/AccountPage.jsx`: bố cục sidebar trái (`Hồ sơ cá nhân` + mục `Đổi mật khẩu` chờ AC-01B) / tab gọn trên mobile, chỉnh sửa `fullName` & `phone`, `email` read-only, chọn & crop avatar.
  - `AppShell.jsx` & `MobileNavDrawer.jsx`: hiển thị `user.avatarUrl` đồng bộ ngay khi cập nhật, đồng thời invalidate cache `videos` và `reviews`.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, **0 warnings trong tất cả file AC-01A** (chỉ còn 4 warnings sẵn có từ trước).
  - `npm.cmd --prefix frontend run build` (`vite build`): **✓ built**, 0 errors.
  - *Lưu ý*: Chưa chạy kiểm thử tương tác trực tiếp trên trình duyệt trong phiên này.
- **Trạng thái tiếp theo**: **AC-01A hoàn thành – chờ nghiệm thu trước khi chuyển sang AC-01B (Đổi mật khẩu)** (chưa commit/push).

### AC-01B (Slice 1) – Backend Change Password (03/12/2026)

- **Phạm vi**: Backend (`backend/`) triển khai API đổi mật khẩu cho `CUSTOMER`, `SELLER`, `ADMIN`; không thay đổi Database schema, không thêm Refresh Token/blacklist, chưa triển khai Frontend.
- **DTO, Service, Controller & Security**:
  - `ChangePasswordRequest.java`: `currentPassword`, `newPassword` (`8–72` ký tự, `@NotBlank`), `confirmPassword` (`@NotBlank`).
  - `UserService.changePassword(userId, request)`: `@Transactional`, khóa `User` `FOR UPDATE`, kiểm tra `ACTIVE` & chưa bị xóa, xác thực `currentPassword` bằng `passwordEncoder.matches` (`400 INVALID_CURRENT_PASSWORD` nếu sai), kiểm tra khớp `confirmPassword` (`400 PASSWORD_CONFIRMATION_MISMATCH`), từ chối mật khẩu mới trùng mật khẩu cũ (`400 PASSWORD_UNCHANGED`), mã hóa mật khẩu mới bằng `PasswordEncoder` (không trim/thay đổi mật khẩu).
  - `UserController.java`: thêm `PUT /api/v1/users/me/password`.
  - `SecurityConfig.java`: phân quyền `/api/v1/users/me/password` cho `CUSTOMER`, `SELLER`, `ADMIN`.
- **Kiểm thử thực tế**:
  - `mvn -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" "-Dtest=UserPasswordIntegrationTest,UserProfileIntegrationTest,AuthControllerIntegrationTest" test` (với MariaDB thực tế): **11/11 passed** (`0 failures`, `0 errors`, `0 skipped`), **BUILD SUCCESS** (53.341 s).
- **Trạng thái tiếp theo**: **AC-01B Slice 1 hoàn thành – chờ duyệt để chuyển sang Slice 2 (Frontend Change Password UI)** (chưa commit/push).

### AC-01B (Slice 2) – Frontend Change Password (03/12/2026)

- **Phạm vi**: Frontend (`frontend/`) tích hợp API `PUT /api/v1/users/me/password` từ Slice 1; không thay đổi Backend, Database hoặc luồng Login/Register/Avatar.
- **Files & Tích hợp**:
  - `frontend/src/features/auth/api/authApi.js`: thêm `changePassword(payload)` gọi `PUT /api/v1/users/me/password`.
  - `frontend/src/features/auth/schemas/authSchemas.js`: thêm `changePasswordSchema` (giữ nguyên giá trị mật khẩu không trim, `8–72` ký tự, khớp `confirmPassword`, khác `currentPassword`).
  - `frontend/src/features/auth/components/ChangePasswordForm.jsx`: tái sử dụng `PasswordInput`, React Hook Form + Zod, chống submit trùng, map các lỗi Backend (`INVALID_CURRENT_PASSWORD`, `PASSWORD_CONFIRMATION_MISMATCH`, `PASSWORD_UNCHANGED`, `fieldErrors`), giữ nguyên phiên đăng nhập hiện tại và reset 3 ô mật khẩu khi thành công.
  - `frontend/src/features/auth/pages/AccountPage.jsx`: kích hoạt mục điều hướng `Đổi mật khẩu` (gỡ trạng thái `Sắp có` / `disabled`), chuyển đổi mượt giữa `Hồ sơ cá nhân` và `Đổi mật khẩu` trên cả desktop và mobile.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): **0 errors**, **0 warnings trong tất cả file AC-01B** (chỉ còn 4 warnings sẵn có từ trước).
  - `npm.cmd --prefix frontend run build` (`vite build`): **✓ built**, 0 errors.
  - *Lưu ý*: Chưa chạy kiểm thử tương tác trực tiếp trên trình duyệt trong phiên này.
- **Trạng thái tiếp theo**: **AC-01B hoàn thành – chờ nghiệm thu** (chưa commit/push).

---

### Seller Store Profile UI Improvement (03/12/2026)

- **Phạm vi**: Cải thiện giao diện và UX trang `Cửa hàng của tôi` (`/seller/store`) theo bố cục Seller Center, chỉ thay đổi Frontend (không thay đổi Backend, Database, API contract hay `AppShell`).
- **Thay đổi chính**:
  - Tạo [StorePreviewCard.jsx](file:///c:/Projects/SmartShop/frontend/src/features/store/components/StorePreviewCard.jsx): cột xem trước cửa hàng dạng sticky (`lg:col-span-4`) cập nhật trực tiếp theo giá trị form (`useWatch`), hiển thị logo hoặc fallback icon `<Store />`, tên cửa hàng, `slug`, `StoreStatusBadge`, mô tả, thông tin liên hệ và trạng thái `Đang chỉnh sửa` / `Đã lưu`.
  - Cập nhật [SellerStorePage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/store/pages/SellerStorePage.jsx):
    - **Store Header**: logo thực tế (fallback `<Store />`), tên cửa hàng, `slug` read-only, `createdAt`, `StoreStatusBadge`, badge `Chưa lưu thay đổi` khi `isDirty`, liên kết xem trang cửa hàng công khai.
    - **Bố cục 2 cột responsive**: `lg:grid-cols-12` (form 8 cột + preview 4 cột trên desktop, 1 cột trên mobile).
    - **Nhóm form rõ ràng**: `Thông tin cơ bản` (`storeName`, `slug` read-only, `description` kèm bộ đếm ký tự), `Thông tin liên hệ` (`contactEmail`, `contactPhone`), `Hình ảnh cửa hàng` (`logoUrl` + xem trước logo nội tuyến; giữ cơ chế URL do Backend `SellerStoreController` hiện chỉ nhận `UpdateStoreRequest` với `logoUrl` và chưa có endpoint upload file cho Store Logo).
    - **UX Form**: khóa nút `Lưu thay đổi` khi `!isDirty || isPending`, thêm nút `Hoàn tác` khi `isDirty`, hiển thị trạng thái loading khi lưu, map `fieldErrors` từ Backend mà vẫn giữ nguyên dữ liệu người dùng đang nhập, cảnh báo `beforeunload` khi rời/tải lại trang có thay đổi chưa lưu.
- **Kiểm tra chất lượng**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): pass với **0 errors** (4 warnings có sẵn từ các file khác, không có warning ở các file mới/đã sửa).
  - `npm.cmd --prefix frontend run build` (`vite build`): pass (`dist/index.html`, built in 2.91s).
  - Chưa chạy kiểm thử tương tác trực tiếp trên trình duyệt (live browser runtime testing).
- **Trạng thái tiếp theo**: **Hoàn thành cải thiện UI `/seller/store` – chờ nghiệm thu** (chưa commit/push).

---

### Store Logo Upload & Crop Integration (03/12/2026)

- **Phạm vi**: Tích hợp tải lên, cắt ảnh 1:1 và liên kết Media (`STORE_LOGO`) cho logo cửa hàng trên `/seller/store` theo phương án đã được phê duyệt (không thay đổi DDL/migration, không thêm `MediaPurpose`/`MediaEntityType`, không ảnh hưởng Account Avatar).
- **Backend**:
  - Tạo [UpdateStoreLogoRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/store/dto/UpdateStoreLogoRequest.java) (`@NotNull Long mediaId`).
  - Thêm `PUT /api/v1/seller/stores/me/logo` trong [SellerStoreController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/store/controller/SellerStoreController.java) (lấy `sellerUserId` từ `@AuthenticationPrincipal CustomUserDetails`).
  - Thêm `StoreService.updateMyStoreLogo(sellerUserId, mediaId)` trong [StoreService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/store/service/StoreService.java): lock `Store`, chỉ detach `MediaLink` cũ thuộc `MediaPurpose.STORE_LOGO` (giữ nguyên purpose khác như `STORE_COVER`), attach `mediaId` mới qua `MediaLinkService` (`MediaEntityType.STORE`), đồng bộ `store.logoUrl` và rollback toàn bộ transaction nếu có lỗi.
  - Tạo [SellerStoreLogoIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/store/SellerStoreLogoIntegrationTest.java) kiểm thử: attach thành công, idempotent cùng `mediaId`, từ chối media không thuộc sở hữu (`403`), từ chối sai purpose (`400 MEDIA_PURPOSE_ENTITY_MISMATCH`), rollback giữ nguyên logo cũ khi lỗi, thay thế logo cũ → detach + enqueue `MediaDeleteOutbox`, và không ảnh hưởng `STORE_COVER`.
- **Frontend**:
  - Thêm `storeApi.updateMyStoreLogo(mediaId)` trong [storeApi.js](file:///c:/Projects/SmartShop/frontend/src/features/store/api/storeApi.js).
  - Tạo [StoreLogoCropDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/store/components/StoreLogoCropDialog.jsx): tái sử dụng pattern Canvas + Pointer Events 1:1 từ `AvatarCropDialog.jsx`, kéo ảnh, zoom (`1.0x`–`3.0x`), xem trước 1:1, export WebP/JPEG, upload với `purpose = 'STORE_LOGO'` và `onUploadProgress`, gọi `updateMyStoreLogo(mediaId)`, giữ nguyên logo cũ và hỗ trợ thử lại khi có lỗi.
  - Cập nhật [SellerStorePage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/store/pages/SellerStorePage.jsx): thay ô nhập `Logo URL` bằng khu vực xem trước & nút `Tải logo lên` / `Thay đổi logo` (validate JPG/PNG/WebP tối đa 5 MB), đồng bộ logo mới vào Store Header, `StorePreviewCard` và cache query sau khi Backend xác nhận thành công, giữ fallback `<Store />` và khả năng hiển thị `logoUrl` cũ.
- **Kiểm tra thực tế**:
  - Backend: `.\backend\mvnw.cmd -o -f backend\pom.xml test "-Dtest=SellerStoreLogoIntegrationTest,StoreAndSellerIntegrationTest" "-Daether.syncContext.named.factory=noop"` → **25 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)** (chạy ngoài sandbox để kết nối MariaDB; `StorageProvider` được mock URL trong test).
  - Frontend lint: `npm.cmd --prefix frontend run lint` (`oxlint`) → **0 errors** (4 warnings có sẵn từ các file khác).
  - Frontend build: `npm.cmd --prefix frontend run build` (`vite build`) → **Pass** (`dist/index.html`, built in 1.95s).
  - **Chưa kiểm chứng**: kiểm thử tương tác trực tiếp trên trình duyệt (live browser runtime testing) cho thao tác kéo/zoom/upload/mobile.
- **Trạng thái tiếp theo**: **Hoàn thành Store Logo Upload & Crop Integration – chờ nghiệm thu** (chưa commit/push).

---

### Navigation Reorganization & Product Display Enhancement (03/12/2026)

- **Phạm vi**:
  - **Part A (Navigation)**: Sắp xếp lại thứ tự menu Desktop & Mobile trên [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js) và [AppShell.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/AppShell.jsx), không thêm/xóa chức năng, không đổi route hoặc phân quyền (`CUSTOMER`, `SELLER`, `ADMIN`).
  - **Part B & C (Backend Aggregation + Product Detail + Product Card)**: Bổ sung `averageRating`, `reviewCount` (`ReviewStatus.VISIBLE`) và `soldCount` (số lượng bán ròng theo `SellerOrderStatus.DELIVERED` loại trừ `SellerOrder` có `ReturnRequestStatus.REFUNDED`, giữ `RETURN_RECEIVED` và các trạng thái đổi trả chưa hoàn tiền) vào [ProductSummaryResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/catalog/dto/ProductSummaryResponse.java) và [ProductDetailResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/catalog/dto/ProductDetailResponse.java) bằng batch aggregation theo `productIds` (không thêm cột DB hay migration).
- **Thay đổi chính**:
  - **Backend**:
    - [ProductReviewRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/review/repository/ProductReviewRepository.java): thêm `findVisibleRatingStatsByProductIdIn(...)`.
    - [OrderItemRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/order/repository/OrderItemRepository.java): thêm `findNetDeliveredSoldCountsByProductIdIn(...)`.
    - [ProductService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/catalog/service/ProductService.java): thêm `loadProductMetrics(List<Long> productIds)` dùng chung cho listing (`toSummaryPageFromIds`, `toSummaryPage`) và detail (`getPublicProductDetail`).
    - [ProductMetricsIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/catalog/ProductMetricsIntegrationTest.java): kiểm thử `DELIVERED`, `RETURN_RECEIVED`, `REQUESTED`, `REFUNDED`, `SHIPPED`/`PENDING`/`CANCELLED`, `VISIBLE` vs `HIDDEN` review, trên cả `GET /api/v1/products/{id}` và `GET /api/v1/products/search`.
  - **Frontend**:
    - [ProductDetailPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/pages/ProductDetailPage.jsx): hiển thị `averageRating` (sao trực quan), `reviewCount`, `soldCount`; mô tả sản phẩm thu gọn/mở rộng (`Xem thêm` / `Thu gọn`, tự đo overflow không hiện nút khi mô tả ngắn); khu vực thông tin Shop phía trên phần đánh giá (dùng `storeApi.getPublicStore(product.storeId)` hiển thị logo/fallback, tên Shop, `StoreStatusBadge`, nút `Xem Shop` và `Chat với Shop`).
    - [ProductsPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/pages/ProductsPage.jsx): bổ sung `averageRating` (`reviewCount`) và `soldCount` gọn gàng trên Product Card.
- **Giới hạn nghiệp vụ đã ghi nhận**: `ReturnRequest` gắn ở cấp `SellerOrder` (không có `return_items`), nên khi một `SellerOrder` có `ReturnRequest.status = REFUNDED`, toàn bộ số lượng sản phẩm thuộc `SellerOrder` đó được loại trừ khỏi `soldCount`.
- **Kiểm tra thực tế**:
  - Backend: `.\backend\mvnw.cmd -o -f backend\pom.xml test "-Dtest=ProductMetricsIntegrationTest,CatalogIntegrationTest" "-Daether.syncContext.named.factory=noop"` (chạy ngoài sandbox để kết nối MariaDB; `StorageProvider` mock URL trong `ProductMetricsIntegrationTest`) → **6 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)**.
  - Frontend lint: `npm.cmd --prefix frontend run lint` (`oxlint`) → **Pass** (0 errors; 4 warnings có sẵn từ các file khác).
  - Frontend build: `npm.cmd --prefix frontend run build` (`vite build`) → **Pass** (`dist/index.html`, built in 1.99s).
  - **Chưa kiểm chứng**: kiểm thử tương tác trực tiếp trên trình duyệt (live browser runtime testing) cho responsive Desktop/Mobile, Drawer scroll và `Xem thêm` / `Thu gọn`.
- **Trạng thái tiếp theo**: **Hoàn thành Navigation Reorganization & Product Display Enhancement – chờ nghiệm thu** (chưa commit/push).

---

### MSG-01 – Fix Chat Avatar Synchronization (03/12/2026)

- **Phạm vi**: Sửa triệt để đồng bộ avatar User và logo Store trong hệ thống Tin nhắn hiện tại (chỉ triển khai MSG-01; không thêm migration, không sửa Database/Entity, không thêm API mới, không triển khai MSG-02..MSG-05).
- **Root cause đã xử lý**:
  - Backend DTO `ConversationResponse` thiếu `customerAvatarUrl` và `MessageResponse` thiếu `senderAvatarUrl`.
  - Frontend `ConversationList.jsx` và `ChatThread.jsx` chỉ render ảnh khi `isCustomerSide && storeLogoUrl`, và chưa hiển thị avatar cạnh tin nhắn đối phương.
  - `AccountPage.jsx` và `SellerStorePage.jsx` chưa invalidate cache `['chat', 'conversations']` và `['chat', 'messages']` sau khi cập nhật avatar/logo.
- **Thay đổi chính**:
  - **Backend**:
    - [ConversationResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/ConversationResponse.java): bổ sung `customerAvatarUrl` ánh xạ live từ `conversation.getCustomer().getAvatarUrl()` (tận dụng `@EntityGraph` hiện có, không phát sinh N+1).
    - [MessageResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/MessageResponse.java): bổ sung `senderAvatarUrl` ánh xạ live từ `message.getSender().getAvatarUrl()`.
    - [ChatIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/chat/ChatIntegrationTest.java): thêm `shouldReturnLiveCustomerAvatarStoreLogoAndSenderAvatars()` kiểm tra `storeLogoUrl`, `customerAvatarUrl`, `senderAvatarUrl` và đồng bộ live sau khi cập nhật avatar/logo.
  - **Frontend**:
    - [ConversationList.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ConversationList.jsx): thêm `ConversationAvatar` hiển thị `storeLogoUrl` hoặc `customerAvatarUrl` theo phía đối phương, có `onError` fallback về initials.
    - [ChatThread.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatThread.jsx): thêm `ParticipantAvatar` đồng bộ avatar ở header cho cả 2 phía và hiển thị avatar cạnh tin nhắn đối phương (`!isOwn`), có `onError` fallback về `<Store />` / `<User />`.
    - [AccountPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/auth/pages/AccountPage.jsx) & [SellerStorePage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/store/pages/SellerStorePage.jsx): invalidate `CONVERSATIONS_QUERY_KEY` (`['chat', 'conversations']`) và `['chat', 'messages']` khi cập nhật avatar/logo thành công.
- **Kiểm tra thực tế**:
  - Backend: `.\backend\mvnw.cmd -o -f backend\pom.xml test "-Dtest=ChatIntegrationTest" "-Daether.syncContext.named.factory=noop"` (chạy ngoài sandbox để kết nối MariaDB) → **5 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)**.
  - Frontend lint: `npm.cmd --prefix frontend run lint` (`oxlint`) → **Pass** (0 errors; 4 warnings có sẵn từ các file khác).
  - Frontend build: `npm.cmd --prefix frontend run build` (`vite build`) → **Pass** (`dist/index.html`, built in 2.36s).
  - **Chưa kiểm chứng**: kiểm thử tương tác trực tiếp trên trình duyệt (live browser runtime testing).
- **Trạng thái tiếp theo**: **Hoàn thành MSG-01 – chờ nghiệm thu** (chưa commit/push).

---

### MSG-02B – Backend & Database: Free Chat + Identity-aware Participants (03/12/2026)

- **Phạm vi**: Triển khai Backend và Database cho hệ thống nhắn tin đa danh tính (`USER ↔ USER`, `USER ↔ STORE`, `STORE ↔ STORE`, mở quyền cho `ADMIN`, Seller chọn `USER`/`STORE` độc lập, giữ tương thích ngược `{ storeId }`) theo thiết kế [16-Messaging-System-Upgrade-Design.md](file:///c:/Projects/SmartShop/docs/16-Messaging-System-Upgrade-Design.md). Chưa triển khai Frontend `NewConversationDialog`, Media chat, Delete/Recall hay WebSocket.
- **Migration**:
  - [V10__upgrade_chat_participant_identity.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V10__upgrade_chat_participant_identity.sql): tạo bảng `conversation_participants` (`participant_slot IN (1, 2)`, `participant_key`, `UNIQUE(conversation_id, participant_slot)`, `UNIQUE(conversation_id, participant_key)`), thêm `participant_pair_key` (`NOT NULL`, `UNIQUE`) vào `conversations`, nới lỏng `conversations.customer_id`/`store_id` sang `NULL`, thêm `sender_identity_type` và `sender_store_id` vào `messages`, backfill tường minh toàn bộ hội thoại & tin nhắn hiện có (không fallback `DEFAULT 'USER'`).
- **Backend Components**:
  - **Entities**: [ChatIdentityType.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/ChatIdentityType.java), [MessageSenderIdentityType.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/MessageSenderIdentityType.java), [ConversationParticipant.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/ConversationParticipant.java), cập nhật [Conversation.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/Conversation.java), [Message.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/Message.java).
  - **Repositories**: [ConversationParticipantRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/repository/ConversationParticipantRepository.java), cập nhật [ConversationRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/repository/ConversationRepository.java), [MessageRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/repository/MessageRepository.java), [UserRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/user/repository/UserRepository.java), [UserRoleRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/user/repository/UserRoleRepository.java), [StoreRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/store/repository/StoreRepository.java).
  - **DTOs, Service, Controller, Security**: [ConversationParticipantDto.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/ConversationParticipantDto.java), [ChatTargetResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/ChatTargetResponse.java), [CreateConversationRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/CreateConversationRequest.java), [ConversationResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/ConversationResponse.java), [MessageResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/MessageResponse.java), [ChatService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/service/ChatService.java), [ConversationController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/controller/ConversationController.java), [SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java).
- **Kiểm tra thực tế**:
  - Integration Tests (`.\backend\mvnw.cmd -o -f backend\pom.xml test "-Dtest=ChatIntegrationTest" "-Daether.syncContext.named.factory=noop"`): **7 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)** (bao gồm `shouldEnforceActiveStoreIdentityWhenSendingMessages` kiểm tra chặn gửi tin bằng `STORE` identity khi Store `SUSPENDED` / soft-deleted, vẫn giữ quyền gửi bằng `USER` identity và bảo toàn tin nhắn lịch sử).
  - Migration V10 & Post-Migration Validation trên `smartshop_dev` (`10.4.32-MariaDB`): `flyway_schema_history` version `10` (`success = 1`), `A1 = 0` dòng, `A2 = 0` dòng, `B1 (null_pair_keys) = 0`, `B2 = 0` dòng, `C (unclassified/system/user/store errors) = 0`, đối chiếu sau backfill: `5` conversations, `43` messages (`9` `USER`, `34` `STORE`, `0` `SYSTEM`).
- **Trạng thái tiếp theo**: **Hoàn thành MSG-02B Backend & Database – chờ nghiệm thu và phê duyệt triển khai Frontend MSG-02C** (chưa commit/push).

---

### MSG-02C1 – Frontend: New Conversation Dialog & Target Selection (03/12/2026)

- **Phạm vi**: Xây dựng chức năng **Cuộc trò chuyện mới** trên Frontend cho `CUSTOMER` và `ADMIN` (sử dụng danh tính `USER`, không tự áp dụng ngầm danh tính cho `SELLER` — phần chọn danh tính `USER`/`STORE` của `SELLER` thuộc MSG-02C2). Không sửa Backend, Database hay API.
- **Thay đổi chính**:
  - [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx), [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js), [AppShell.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/AppShell.jsx): mở quyền `/messages` và hiển thị menu `Tin nhắn` cho `ADMIN` bên cạnh `CUSTOMER` và `SELLER`.
  - [chatApi.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/api/chatApi.js) & [useChat.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/hooks/useChat.js): thêm `getTargets` (`GET /api/v1/conversations/targets`) và `useChatTargetsQuery`; cập nhật `openOrCreateConversation` hỗ trợ `{ senderIdentityType, targetIdentityType, targetId }` trong khi vẫn tương thích ngược `{ storeId }` cho `ProductDetailPage.jsx` và `StoreDetailPage.jsx`.
  - [NewConversationDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/NewConversationDialog.jsx) *(mới)*: dialog `"Cuộc trò chuyện mới"` có ô tìm kiếm debounce 250ms, bộ lọc `Tất cả` / `Người dùng` / `Cửa hàng`, hiển thị avatar/logo + fallback, nhãn tách biệt `identityLabel` (`Cá nhân` / `Cửa hàng`) và `roleLabel` (`Khách hàng` / `Người bán` / `Quản trị viên`), trạng thái loading/empty/error, chống nhấn đúp (`inFlightRef` + `isPending`), chỉ tạo khi người dùng chọn đối tượng và bấm `"Bắt đầu trò chuyện"`.
  - [ConversationList.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ConversationList.jsx), [ChatThread.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatThread.jsx), [MessagesPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/pages/MessagesPage.jsx): tích hợp nút `"Cuộc trò chuyện mới"` chỉ cho `(isCustomer || isAdmin) && !isSeller`, mở ngay conversation được Backend trả về (kể cả conversation đã tồn tại) và hỗ trợ `counterparty` / `senderDisplayName` / `senderIdentityAvatarUrl` cùng fallback dữ liệu legacy & avatar sync MSG-01.
- **Kiểm tra thực tế**:
  - Frontend lint: `npm.cmd --prefix frontend run lint` (`oxlint`) → **Pass** (0 errors; 4 warnings có sẵn từ các file khác).
  - Frontend build: `npm.cmd --prefix frontend run build` (`vite build`) → **Pass** (`dist/index.html`, built in 2.00s).
  - **Chưa kiểm chứng**: kiểm thử tương tác trực tiếp trên trình duyệt (live browser runtime testing) cho các luồng CUSTOMER/ADMIN/SELLER trên UI.
- **Trạng thái tiếp theo**: **Hoàn thành MSG-02C1 – chờ nghiệm thu** (chưa commit/push).

---

### MSG-02C2 – Frontend: Seller Sender Identity Selection (03/12/2026)

- **Phạm vi**: Bổ sung cho `SELLER` khả năng chọn danh tính gửi (`USER` = Cá nhân hoặc `STORE` = Cửa hàng) khi tạo cuộc trò chuyện mới trong `NewConversationDialog.jsx` và `MessagesPage.jsx`; đồng thời reset `selectedTarget` & `submitError` khi thay đổi sender identity, bộ lọc hoặc từ khóa tìm kiếm. Không sửa Backend, Database hay API.
- **Thay đổi chính**:
  - [MessagesPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/pages/MessagesPage.jsx): cập nhật `canCreateNewConversation = isCustomer || isSeller || isAdmin` (bỏ `!isSeller`), truyền `user` và `isSeller` vào `NewConversationDialog`.
  - [NewConversationDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/NewConversationDialog.jsx):
    - Khi `isSeller`: tải `storeApi.getMyStore()` (`['seller', 'store', 'me']`) và hiển thị 2 lựa chọn danh tính **Cá nhân (`USER`)** (tên + avatar User) và **Cửa hàng (`STORE`)** (tên + logo Store; khóa chọn `STORE` nếu Store chưa tải xong, lỗi hoặc không ở trạng thái `ACTIVE`, kèm thông báo rõ ràng).
    - Khi `!isSeller` (`CUSTOMER` / `ADMIN`): ẩn bước chọn danh tính, mặc định `senderIdentityType = 'USER'`.
    - Truyền `effectiveSenderIdentityType` vào cả `useChatTargetsQuery` (`GET /api/v1/conversations/targets`) và `openMutation.mutate` (`POST /api/v1/conversations`).
    - Xóa `selectedTarget` và `submitError` ngay trong các handler thay đổi `senderIdentityType`, `targetType` hoặc `keyword` (không dùng `useEffect` dư thừa).
- **Kiểm tra thực tế**:
  - Frontend lint: `npm.cmd --prefix frontend run lint` (`oxlint`) → **Pass** (0 errors; 4 warnings có sẵn từ các file khác).
  - Frontend build: `npm.cmd --prefix frontend run build` (`vite build`) → **Pass** (`dist/index.html`, built in 1.98s).
  - **Chưa kiểm chứng**: kiểm thử tương tác trực tiếp trên trình duyệt (live browser runtime testing) cho các luồng SELLER chọn `USER`/`STORE`, Store `SUSPENDED`, và tạo 2 hội thoại độc lập với cùng đối tượng.
- **Cập nhật UI Fix (03/12/2026)**: Sửa layout responsive của [NewConversationDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/NewConversationDialog.jsx) (`shrink-0` cho Header, Sender Identity và Footer; bỏ `min-h-[200px]` và dùng `min-h-0 flex-1 overflow-y-auto` cho danh sách kết quả; tối ưu 2 cột cho lựa chọn danh tính và nút Footer trên mobile kèm safe-area padding). Kiểm tra lại `oxlint` (0 errors) và `vite build` (pass, built in 1.90s).
- **Trạng thái tiếp theo**: **Hoàn thành MSG-02C2 – chờ nghiệm thu** (chưa commit/push).

### MSG-02C3 – Frontend: Participant Identity & Role Display (03/12/2026)
- **Trạng thái**: Hoàn thành – chờ nghiệm thu (chưa commit/push).
- **Audit Backend DTO thực tế**:
  - Đối chiếu [ConversationResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/ConversationResponse.java) và [ConversationParticipantDto.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/ConversationParticipantDto.java).
  - `ConversationResponse` cung cấp `myParticipant` và `counterparty` (`ConversationParticipantDto` gồm `identityType`, `userId`, `storeId`, `displayName`, `avatarUrl`, `identityLabel`).
  - Ghi nhận: `ConversationParticipantDto` hiện chưa có `roleLabel` (chỉ `ChatTargetResponse` có `roleLabel`); Frontend chỉ render `roleLabel` có điều kiện khi API cung cấp, không suy đoán role từ `identityType`.
- **Thay đổi Frontend**:
  - [ConversationList.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ConversationList.jsx): ưu tiên `conv.counterparty` và `conv.myParticipant` khi `hasParticipantModel` đúng (chỉ fallback legacy khi thiếu metadata), hiển thị badge danh tính đối phương (`Cá nhân` / `Cửa hàng`), badge `roleLabel` có điều kiện nếu API trả về, và badge `Bạn: Cá nhân` / `Bạn: Cửa hàng`.
  - [ChatThread.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatThread.jsx): ưu tiên `conversation.counterparty` và `conversation.myParticipant` trong header (fallback legacy chỉ khi thiếu metadata), hiển thị tên/avatar đối phương (gắn link `/stores/${counterpartyStoreId}` khi là `STORE`), badge danh tính đối phương (`Cá nhân` / `Cửa hàng`), badge `roleLabel` có điều kiện, và dòng trạng thái danh tính bản thân `Bạn đang nhắn với tư cách: Cá nhân/Cửa hàng` (kèm tên cửa hàng khi là `STORE`).
- **Kiểm tra**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): PASS (0 errors, 4 warnings có sẵn ở file khác).
  - `npm.cmd --prefix frontend run build` (`vite build`): PASS (built in 1.92s).
  - Chưa chạy kiểm thử trình duyệt trực tiếp (live browser E2E).

### MSG-02C4 – Frontend: Chat Access, Role Navigation & Legacy Compatibility (04/12/2026)
- **Trạng thái**: Hoàn thành – chờ nghiệm thu (chưa commit/push).
- **Kết quả Audit (không cần sửa source code)**:
  - **Route Guard & Access**: [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx) bảo vệ `/messages` bằng `<ProtectedRoute allowedRoles={['CUSTOMER', 'SELLER', 'ADMIN']} />`; [ProtectedRoute.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/ProtectedRoute.jsx) kiểm tra `allowedRoles.some((role) => userRoles.includes(role))`, hỗ trợ đúng cả tài khoản đơn role và đa role (`CUSTOMER + SELLER`, `ADMIN + SELLER`), đồng thời redirect tài khoản không hợp lệ về `/account` và chưa đăng nhập về `/login`.
  - **Navigation (Desktop & Mobile)**: [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js), [AppShell.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/AppShell.jsx) và [MobileNavDrawer.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/MobileNavDrawer.jsx) hiển thị mục `Tin nhắn` (`/messages`) đúng một lần cho `isCustomer || isSeller || isAdmin`, loại trừ khỏi dropdown `Chức năng` trên Desktop để tránh trùng lặp, tự đóng drawer khi click trên Mobile và kích hoạt active state qua `NavLink`.
  - **MessagesPage & Role Identity**: [MessagesPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/pages/MessagesPage.jsx) và [NewConversationDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/NewConversationDialog.jsx) dùng `isSeller = roles.includes('SELLER')` nên tài khoản `CUSTOMER`, `ADMIN` dùng `USER` identity còn `SELLER`, `CUSTOMER + SELLER`, `ADMIN + SELLER` đều có lựa chọn `USER` / `STORE` mà không ghi đè quyền của role khác.
  - **Legacy Compatibility (`Chat với Shop`)**: [StoreDetailPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/store/pages/StoreDetailPage.jsx) và [ProductDetailPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/pages/ProductDetailPage.jsx) gọi `openConversationMutation.mutate(storeId)` qua [chatApi.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/api/chatApi.js) để gửi đúng payload `{ storeId }` và điều hướng về `/messages?conversationId=...` kèm `state.initialConversation`.
- **Kiểm tra**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): PASS (0 errors, 4 warnings có sẵn ở file khác).
  - `npm.cmd --prefix frontend run build` (`vite build`): PASS (built in 1.95s).
  - Chưa chạy kiểm thử trình duyệt trực tiếp (live browser E2E) theo từng tài khoản thực tế.

- **Cập nhật Review Fix MSG-02C3 (04/12/2026) – Participant Metadata Partial Fallback**:
  - Tách logic phân giải hiển thị thành [participantDisplay.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/utils/participantDisplay.js) (`resolveParticipantDisplay`) và áp dụng cho [ConversationList.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ConversationList.jsx) cùng [ChatThread.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatThread.jsx).
  - Loại bỏ biến boolean gộp `hasParticipantModel`; tách độc lập trạng thái `myParticipant` và `counterparty`:
    - Có đủ cả hai: dùng trực tiếp `myParticipant` và `counterparty`, không ghi đè bằng legacy fields.
    - Chỉ có `myParticipant`: chỉ hiển thị danh tính bản thân, không suy đoán danh tính đối phương (`counterpartyIdentityLabel = null`, ẩn badge danh tính đối phương và không gắn link cửa hàng từ legacy `storeId`), chỉ lấy tên/avatar legacy khi `customerId` và `currentUserId` xác định an toàn.
    - Chỉ có `counterparty`: chỉ hiển thị đối phương, không suy đoán `myParticipant`, ẩn badge `Bạn: ...` và dòng `Bạn đang nhắn với tư cách: ...`.
    - Không có cả hai: giữ nguyên legacy fallback cho hội thoại cũ `CUSTOMER ↔ STORE`.
  - Kiểm tra lại `oxlint` (0 errors), `vite build` (PASS, built in 1.87s) và kiểm tra 8 tình huống qua Node (`ALL_8_CASES_PASSED`). Chưa chạy kiểm thử trình duyệt trực tiếp.

### MSG-03B – Backend & Database: Chat Media (Image / Video) (04/12/2026)
- **Trạng thái**: Hoàn thành – chờ nghiệm thu (chưa commit/push).
- **Database Migration**:
  - [V11__add_chat_media_support.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V11__add_chat_media_support.sql): cho phép `messages.content` nullable cho tin nhắn chỉ chứa media, mở rộng `messages.message_type` thành `ENUM('TEXT','IMAGE','VIDEO','MEDIA','SYSTEM') NOT NULL DEFAULT 'TEXT'`. Tái sử dụng `media_links` (`entity_type = 'MESSAGE'`), không tạo bảng mới.
- **Media Module**:
  - [MediaPurpose.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/entity/MediaPurpose.java), [MediaEntityType.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/entity/MediaEntityType.java), [MediaValidationService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaValidationService.java): thêm `CHAT_MEDIA` (ép buộc `MediaVisibility.PRIVATE`, hỗ trợ `IMAGE` + `VIDEO`) và `MESSAGE`.
  - [MediaLinkRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/repository/MediaLinkRepository.java), [MediaLinkService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java): hỗ trợ `MediaEntityType.MESSAGE`, khóa `Message` bằng native SQL `FOR UPDATE` (tương thích MariaDB 10.4.32), kiểm tra `sender` và `conversation_participants`, giới hạn tổng `<= 5` file và tối đa `1` video trên mỗi `MESSAGE`.
  - [MediaAccessService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaAccessService.java), [MediaController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/controller/MediaController.java): mở rộng `/api/v1/media/{mediaId}/access-url` hỗ trợ `CHAT_MEDIA`, xác minh `ConversationParticipant` hoạt động, **không** cho phép `ADMIN` ngoài hội thoại bypass.
- **Chat Module**:
  - [Message.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/Message.java), [MessageType.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/MessageType.java), [MessageRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/repository/MessageRepository.java), [ConversationParticipantRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/repository/ConversationParticipantRepository.java).
  - [SendMessageRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/SendMessageRequest.java), [ChatMediaItemDto.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/ChatMediaItemDto.java), [MessageResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/MessageResponse.java), [ConversationResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/ConversationResponse.java), [ChatService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/service/ChatService.java): hỗ trợ text-only, media-only và text + media trong cùng một `@Transactional`, batch-fetch `MediaLink` tránh N+1 khi đọc tin nhắn.
- **Kiểm thử**:
  - [ChatMediaIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/chat/ChatMediaIntegrationTest.java) + `ChatIntegrationTest` + `MediaAccessUrlIntegrationTest`: `Tests run: 15, Failures: 0, Errors: 0, Skipped: 0`.
  - Toàn bộ backend test suite: `Tests run: 293, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - Lưu ý: `StorageProvider` được mock trong integration test (chưa test trực tiếp R2 bucket thật). Chưa triển khai Frontend MSG-03C.

### MSG-03C – Frontend: Chat Media (Image / Video) (04/12/2026)
- **Trạng thái**: Đã commit/push với SHA `6a7398f2870fe29e67b65bfcf866249bc35f3202` — đang chờ nghiệm thu (Review Fix chưa commit/push; chưa chạy browser E2E).
- **Thay đổi Frontend**:
  - [mediaValidation.js](file:///c:/Projects/SmartShop/frontend/src/features/media/utils/mediaValidation.js): bổ sung `CHAT_MEDIA` vào `MEDIA_PURPOSES` và `VIDEO_SUPPORTED_PURPOSES` (ảnh JPG/PNG/WebP tối đa 5 MB, video MP4/WebM tối đa 50 MB).
  - [chatApi.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/api/chatApi.js) & [chatSchema.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/schemas/chatSchema.js): mở rộng `sendMessage` và `sendMessageSchema` hỗ trợ text-only (`{ content }`), media-only (`{ mediaIds }`) và text + media (`{ content, mediaIds }`).
  - [ChatMediaPreviewStrip.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatMediaPreviewStrip.jsx) (tạo mới): hiển thị preview ảnh/video trước khi gửi, dung lượng, tiến trình upload `0–100%`, trạng thái `Sẵn sàng`, nút xóa và nút `Thử lại` khi lỗi.
  - [ChatMessageMedia.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatMessageMedia.jsx) (tạo mới): sắp xếp `msg.media` theo `displayOrder`, lấy Signed URL qua `useMediaAccessUrlQuery(mediaId)` (không lưu `localStorage`/`sessionStorage`), render grid ảnh + Lightbox phóng to (đóng bằng `X`/`Escape`, chuyển ảnh `ArrowLeft`/`ArrowRight`), render video `<video controls playsInline preload="metadata">` và nút `Thử lại` / `Lấy lại liên kết` khi URL hết hạn hoặc lỗi.
  - [ChatThread.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatThread.jsx): tích hợp `useMediaUpload({ purpose: 'CHAT_MEDIA', maxFiles: 5 })`, nút đính kèm ảnh/video, kiểm tra tối đa 5 file và tối đa 1 video, giữ nguyên `Enter`/`Shift+Enter`, và giữ nguyên `draft` cùng `mediaIds` đã upload nếu `sendMessage` thất bại để gửi lại không cần upload lại.
- **Kiểm tra**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): PASS (0 errors, 4 warnings có sẵn ở file khác).
  - `npm.cmd --prefix frontend run build` (`vite build`): PASS (built in 1.94s).
  - Node check `mediaValidation.js` cho `CHAT_MEDIA`: `CHAT_MEDIA_VALIDATION_PASSED`.
  - Chưa chạy kiểm thử trình duyệt trực tiếp (live browser E2E trên Desktop/Mobile với Backend và R2).
- **Cập nhật Review Fix trước nghiệm thu (04/12/2026)**:
  - [useMediaUpload.js](file:///c:/Projects/SmartShop/frontend/src/features/media/hooks/useMediaUpload.js): tính tất cả các tệp trong danh sách (`success`, `uploading`, `error`) vào giới hạn `maxFiles` (`occupiedCount = itemsRef.current.length`) thay vì chỉ tính `success`/`uploading`, chỉ giải phóng slot khi người dùng xóa tệp (`removeItem`).
  - [chatMediaSelection.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/utils/chatMediaSelection.js) & [ChatThread.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatThread.jsx): tính mọi video đang có trong preview (`success`, `uploading`, `error`) vào giới hạn tối đa `1` video và `5` file tổng, ngăn không cho thêm video thứ 2 hoặc file thứ 6 khi có file `error` chờ retry; nút đính kèm khóa khi `occupiedSlotCount >= 5`.
  - Kiểm tra lại `oxlint` (0 errors, 4 warnings có sẵn ở file khác) và `vite build` (PASS, built in 2.02s). Chưa chạy kiểm thử trình duyệt E2E trực tiếp.

### MSG-04B – Backend & Database: Message Delete / Recall / Conversation Delete (04/12/2026)
- **Trạng thái**: Hoàn thành – chờ nghiệm thu (chưa commit/push).
- **Database Migration**:
  - [V12__add_message_delete_recall.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V12__add_message_delete_recall.sql): tạo bảng `message_user_deletions` (`uk_msg_user_deletion`, `idx_msg_user_del_user_msg`), thêm `recalled_at` & `recalled_by_user_id` vào `messages`, thêm `deleted_at` & `cleared_before_message_id` vào `conversation_participants`. Tương thích MariaDB 10.4.32.
- **Backend API & Logic**:
  - [MessageUserDeletion.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/MessageUserDeletion.java), [MessageUserDeletionRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/repository/MessageUserDeletionRepository.java), [Message.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/Message.java), [ConversationParticipant.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/entity/ConversationParticipant.java).
  - [ChatService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/service/ChatService.java) & [ConversationController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/controller/ConversationController.java):
    - `DELETE /api/v1/conversations/{conversationId}/messages/{messageId}`: Delete-for-me idempotent (cho phép `SYSTEM`, không xóa `MediaLink`/`MediaFile`).
    - `POST /api/v1/conversations/{conversationId}/messages/{messageId}/recall`: Recall-for-everyone chỉ cho người gửi gốc (không giới hạn thời gian, cấm `SYSTEM`), đặt tombstone (`recalled_at`, `recalled_by_user_id`, `content = NULL`), detach `MediaLink`.
    - `DELETE /api/v1/conversations/{conversationId}`: Xóa hội thoại phía mình (`deleted_at`, `cleared_before_message_id`), khóa theo thứ tự `Conversation -> ConversationParticipant -> Message -> MediaFile`; chỉ cleanup media toàn hội thoại qua `MediaLinkService.detachAllMediaForConversationCleanup` khi cả hai bên đã xóa.
    - Reactivation an toàn trong `openOrCreateConversation()` và `sendMessage()`: đặt lại `deleted_at = NULL` nhưng giữ nguyên `cleared_before_message_id`.
    - `GET /conversations` và `GET /conversations/{id}/messages` lọc theo `deleted_at`, `cleared_before_message_id`, `message_user_deletions`, và mask tombstone khi `recalledAt != null`.
  - [MediaLinkService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java): bổ sung internal path `detachAllMediaForConversationCleanup` cho cleanup hội thoại 2 bên đã xóa, bảo toàn media dùng chung và `snapshotProtected`.
  - [MediaAccessService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaAccessService.java): chặn cấp Signed URL mới khi tin nhắn đã Recall, đã Delete-for-me bởi actor, hoặc actor đã xóa cuộc trò chuyện.
- **Kiểm thử**:
  - [ChatDeleteRecallIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/chat/ChatDeleteRecallIntegrationTest.java) + `ChatMediaIntegrationTest` + `ChatIntegrationTest` + `MediaAccessUrlIntegrationTest`: `Tests run: 19, Failures: 0, Errors: 0, Skipped: 0`.
  - Toàn bộ backend test suite: `Tests run: 297, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
  - Lưu ý: `StorageProvider` được mock trong integration test (chưa test trực tiếp R2 bucket thật). Chưa triển khai Frontend MSG-04C.

### MSG-04C – Frontend: Message Delete / Recall / Conversation Delete (04/12/2026)
- **Trạng thái**: Đã triển khai – đang chờ xác nhận UI/nghiệm thu (chưa commit/push; chưa chạy browser E2E).
- **Thay đổi Frontend**:
  - [chatApi.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/api/chatApi.js) & [useChat.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/hooks/useChat.js): tích hợp `DELETE /conversations/{conversationId}/messages/{messageId}`, `POST /conversations/{conversationId}/messages/{messageId}/recall`, và `DELETE /conversations/{conversationId}` cùng các mutation hook (`useDeleteMessageForMeMutation`, `useRecallMessageMutation`, `useDeleteConversationMutation`) đồng bộ cache `conversationMessagesQueryKey` và `CONVERSATIONS_QUERY_KEY`.
  - [messageActions.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/utils/messageActions.js): helper `canRecallMessage` (không giới hạn thời gian, cấm `SYSTEM`, chỉ người gửi và khớp danh tính), `applyDeleteMessageForMeToList`, `applyRecalledMessageToList`.
  - [ChatConfirmDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatConfirmDialog.jsx) (tạo mới): dialog xác nhận có loading state, disable khi pending, hiển thị lỗi và đóng bằng `Escape`/backdrop.
  - [ChatThread.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatThread.jsx) & [MessagesPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/pages/MessagesPage.jsx):
    - Menu thao tác trên từng tin nhắn (`Xóa ở phía tôi`, `Thu hồi` khi `canRecallMessage` đúng), dễ chạm trên Mobile và hover/focus trên Desktop.
    - Tombstone UI khi `msg.recalled === true` (*"Tin nhắn đã được thu hồi"*), không render `msg.content` hay `<ChatMessageMedia />`.
    - Nút `Xóa hội thoại` trên header `ChatThread`, đồng bộ xóa khỏi `olderMessages` / cache và gọi `onConversationDeleted` để bỏ `conversationId` khỏi URL và quay về danh sách.
- **Kiểm tra**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): PASS (0 errors, 4 warnings có sẵn ở file khác).
  - `npm.cmd --prefix frontend run build` (`vite build`): PASS (built in 1.94s).
  - Node unit check `messageActions.js`: `MESSAGE_ACTIONS_UNIT_PASSED`.
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp (live browser testing trên Desktop/Mobile).

### MSG-05B – Backend & Database: Read / Unread & Read Receipt (04/12/2026)
- **Trạng thái**: Hoàn thành – chờ nghiệm thu (chưa commit/push).
- **Database Migration**:
  - [V13__add_chat_read_unread_index.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V13__add_chat_read_unread_index.sql): bổ sung composite index `idx_messages_conv_read_sender (conversation_id, read_at, sender_id, id)` trên `messages`, tái sử dụng `messages.read_at` sẵn có từ `V1`, không thêm bảng/cột mới.
- **Backend API & Logic**:
  - [MarkReadRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/MarkReadRequest.java), [MarkReadResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/MarkReadResponse.java), [UnreadCountResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/UnreadCountResponse.java), [ConversationResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/ConversationResponse.java) (`unreadCount`), [MessageResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/dto/MessageResponse.java) (`readAt`, `read`).
  - [MessageRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/repository/MessageRepository.java):
    - `countUnreadByConversationIdIn`: batch `GROUP BY` tránh N+1, loại trừ tin của mình, `SYSTEM`, `recalled_at IS NOT NULL`, `message_user_deletions`, `<= cleared_before_message_id`, và hội thoại đã xóa (`cp.deleted_at IS NOT NULL`).
    - `countTotalUnreadByUserId`: tổng unread trên toàn bộ hội thoại hợp lệ (không phụ thuộc phân trang).
    - `markConversationMessagesAsRead`: native SQL `UPDATE messages m LEFT JOIN message_user_deletions mud ... SET m.read_at = :readAt` tương thích MariaDB 10.4.32, idempotent, không tự mark tin của mình và hỗ trợ `lastReadMessageId`.
  - [ChatService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/service/ChatService.java) & [ConversationController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/chat/controller/ConversationController.java): triển khai `GET /api/v1/conversations/unread-count` và `POST /api/v1/conversations/{conversationId}/read`.
- **Kiểm thử**:
  - [ChatReadUnreadIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/chat/ChatReadUnreadIntegrationTest.java) + `ChatDeleteRecallIntegrationTest` + `ChatMediaIntegrationTest` + `ChatIntegrationTest` + `MediaAccessUrlIntegrationTest`: `Tests run: 24, Failures: 0, Errors: 0, Skipped: 0`.
  - Toàn bộ backend test suite: `Tests run: 302, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`. Chưa triển khai Frontend MSG-05C.
- **Cập nhật Review Fix MSG-05B (04/12/2026) – Validate `lastReadMessageId`**:
  - Siết chặt validate `lastReadMessageId` trong `ChatService.markConversationAsRead()`: từ chối `lastReadMessageId <= 0` (`400`), message không tồn tại / khác hội thoại / tại hoặc trước `clearedBeforeMessageId` / đã xóa phía người dùng (`404`), message `SYSTEM` / message của chính người gọi / message đã recall (`400`), đồng thời không làm thay đổi `read_at` hay đánh dấu transaction rollback-only.
  - Bổ sung integration test `markReadValidatesLastReadMessageIdAgainstOwnSystemRecalledDeletedClearedMissingAndCrossConv` trong [ChatReadUnreadIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/chat/ChatReadUnreadIntegrationTest.java); giữ nguyên schema/migration (`V13`).
  - Kiểm thử sau Review Fix:
    - Bộ Chat/Media (`ChatReadUnreadIntegrationTest`, `ChatDeleteRecallIntegrationTest`, `ChatMediaIntegrationTest`, `ChatIntegrationTest`, `MediaAccessUrlIntegrationTest`): `Tests run: 25, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
    - Toàn bộ backend test suite: `Tests run: 303, Failures: 0, Errors: 0, Skipped: 1` — `BUILD SUCCESS`.
- **Bổ sung Integration Tests MSG-05B (04/12/2026)**:
  - Bổ sung 2 test `markReadRejectsCrossConversationLastReadMessageIdWithoutSideEffects` (`404 MESSAGE_NOT_FOUND`) và `markReadRejectsNonPositiveLastReadMessageIdWithoutSideEffects` (`lastReadMessageId = 0`, `-1` → `400 INVALID_LAST_READ_MESSAGE`) trong [ChatReadUnreadIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/chat/ChatReadUnreadIntegrationTest.java).
  - `ChatReadUnreadIntegrationTest`: `6/6` PASS; Bộ Chat/Media: `27/27` PASS; Toàn bộ backend suite: `Tests run: 305, Failures: 0, Errors: 0, Skipped: 1` — `BUILD SUCCESS`.

### MSG-05C – Frontend Read / Unread & Read Receipt (04/12/2026)
- **Trạng thái**: Hoàn thành triển khai Frontend (không sửa backend, không thêm dependency, không thay đổi schema/migration).
- **Phạm vi đã triển khai**:
  - [chatApi.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/api/chatApi.js): bổ sung `getTotalUnreadCount()` (`GET /conversations/unread-count`) và `markConversationAsRead(conversationId, lastReadMessageId)` (`POST /conversations/{conversationId}/read`).
  - [useChat.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/hooks/useChat.js): bổ sung `TOTAL_UNREAD_COUNT_QUERY_KEY`, `useTotalUnreadCountQuery` (polling `8000ms`), `useMarkConversationAsReadMutation` đồng bộ optimistic/cache cho `CONVERSATIONS_QUERY_KEY`, `TOTAL_UNREAD_COUNT_QUERY_KEY` và `conversationMessagesQueryKey`, đồng thời invalidate `TOTAL_UNREAD_COUNT_QUERY_KEY` ở các mutation liên quan.
  - [messageActions.js](file:///c:/Projects/SmartShop/frontend/src/features/chat/utils/messageActions.js): bổ sung các helper thuần `getLatestUnreadIncomingMessageId`, `getLatestOwnMessageId`, `formatUnreadBadgeCount`.
  - [ChatThread.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatThread.jsx): tự động mark-read khi mở đúng hội thoại, tab trình duyệt visible (`document.visibilityState === 'visible'`) và có tin nhắn đến hợp lệ chưa đọc; chống gọi lặp theo từng `conversationId` bằng `markedMessageIdByConvRef` & `inFlightMessageIdByConvRef`; hiển thị trạng thái `Đã xem` / `Đã gửi` chỉ trên tin nhắn cuối cùng do người dùng hiện tại gửi (bỏ qua `SYSTEM` và tin đã thu hồi).
  - [ConversationList.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ConversationList.jsx): hiển thị badge số tin chưa đọc (`99+` nếu `> 99`) và làm đậm tiêu đề/preview khi `unreadCount > 0`.
  - [AppShell.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/AppShell.jsx) & [MobileNavDrawer.jsx](file:///c:/Projects/SmartShop/frontend/src/components/layout/MobileNavDrawer.jsx): dùng chung `useTotalUnreadCountQuery` hiển thị badge tổng số tin chưa đọc trên điều hướng Desktop (`/messages`), nút menu Mobile và mục `Tin nhắn` trong `MobileNavDrawer`.
- **Kiểm thử**:
  - `npm.cmd --prefix frontend run lint` (`oxlint`): `0 errors` (4 warnings có sẵn ngoài phạm vi).
  - `npm.cmd --prefix frontend run build` (`vite build`): `BUILD SUCCESS` (`built in 2.76s`). Chưa chạy E2E/browser thủ công giữa 2 tài khoản.

### SOCIAL-00C – Đồng bộ quyết định nghiệp vụ Social Feed (04/12/2026)
- **Trạng thái**: Hoàn thành đồng bộ tài liệu thiết kế (chỉ sửa Markdown; không sửa source code, database, Flyway migration, hay thêm dependency).
- **Tài liệu đã cập nhật**:
  - [20-Social-Feed-Business-Design.md](file:///c:/Projects/SmartShop/docs/20-Social-Feed-Business-Design.md) (v1.1)
  - [21-Social-Feed-Technical-Analysis.md](file:///c:/Projects/SmartShop/docs/21-Social-Feed-Technical-Analysis.md) (v1.1)
  - [22-Social-Feed-Design-Review.md](file:///c:/Projects/SmartShop/docs/22-Social-Feed-Design-Review.md) (v1.1)
- **Các quyết định nghiệp vụ LOCKED đã đồng bộ**:
  1. Chỉ dùng danh tính cá nhân `USER` (Seller dùng tài khoản `USER` của mình, bỏ hoàn toàn danh tính `STORE`); `ADMIN` giữ quyền đăng bài và kiểm duyệt.
  2. Không giới hạn thời lượng video (giữ kiểm tra định dạng + dung lượng 50 MB của Media Service).
  3. Xóa/ẩn bình luận cha sẽ ẩn/xóa toàn bộ chuỗi hậu duệ bên dưới và trừ đúng `comment_count`.
  4. Bình luận hỗ trợ nested comment tree không giới hạn cấp độ (thiết kế `root_comment_id` + `parent_comment_id` + `depth` tương thích MariaDB 10.4.32, batch-load không N+1).
  5. Media: tối đa 5 file/bài (≤ 5 ảnh và ≤ 1 video, được kết hợp).
  6. Xóa bài viết: soft delete bài và tách/xóa media ngay cả khi đang có báo cáo `PENDING`, vẫn giữ dữ liệu báo cáo & audit log.
  7. Share: mỗi lần chia sẻ hợp lệ đều tăng `share_count` (kể cả cùng 1 USER nhiều lần).
  8. Gắn tối đa 5 sản phẩm công khai/bài viết.
  9. Kiểm duyệt: hiển thị ngay sau khi đăng (Post-moderation), hỗ trợ báo cáo + ADMIN ẩn/khôi phục + audit log.
  10. Feed: hỗ trợ 2 chế độ xem `LATEST` và `RANKED` (kèm tie-breaker tất định).
  11. Hoãn Notification khỏi MVP.
- **Những vấn đề kỹ thuật còn mở**:
  - Chốt ngưỡng/cơ chế rate limiting (đặc biệt cho `POST /shares` vì mỗi lần share đều tăng `share_count` và ảnh hưởng điểm `RANKED`).
  - Lưu ý đánh đổi offset pagination trên `RANKED` Feed và `PENDING_ATTACH` UUID trên R2 public bucket.
- **Kiểm tra tài liệu**: Đã đối chiếu nhất quán giữa 3 tài liệu `20`, `21`, `22` và xác nhận `git status` chỉ có thay đổi ở các file Markdown tài liệu; chưa `commit`/`push`.

### SOCIAL-01A – Hoàn thiện Technical Design (04/12/2026)
- **Công việc**: Rà soát nhất quán docs 20/21/22 (sửa sót `reply 1 cấp` ở `docs/21`) và tạo tài liệu thiết kế kỹ thuật chi tiết sẵn sàng triển khai tại [23-Social-Feed-Technical-Design.md](file:///c:/Projects/SmartShop/docs/23-Social-Feed-Technical-Design.md).
- **File thay đổi**: [21-Social-Feed-Technical-Analysis.md](file:///c:/Projects/SmartShop/docs/21-Social-Feed-Technical-Analysis.md), [23-Social-Feed-Technical-Design.md](file:///c:/Projects/SmartShop/docs/23-Social-Feed-Technical-Design.md), [10-Progress-Log.md](file:///c:/Projects/SmartShop/docs/10-Progress-Log.md).
- **Kết quả kiểm tra**: Chỉ cập nhật tài liệu Markdown; không sửa source code, database, Flyway migration, hay thêm dependency; chưa `commit`/`push`.
- **Vấn đề còn mở**: Chưa chốt ngưỡng & tầng đặt rate limiting (đặc biệt `POST /shares`); trọng số `RANKED` Feed và offset pagination tradeoff cần theo dõi khi có dữ liệu thực tế.

### SOCIAL-01B – Review Fix Technical Design (04/12/2026)
- **Nội dung thay đổi**:
  - Bổ sung cột `hidden_by_log_id` (`FK -> social_moderation_logs(id)`) vào `social_comments` và quy trình `HIDE`/`RESTORE` theo batch log để phân biệt ẩn trực tiếp, ẩn dây chuyền và comment đã `DELETED`/`HIDDEN` trước đó; chặn `RESTORE` khi tổ tiên chưa `VISIBLE`.
  - Chuyển tải cây comment sang cơ chế tải theo nhánh có giới hạn (`GET /posts/{postId}/comments?page=0&size=10&replyLimit=2` dùng `ROW_NUMBER()` trên MariaDB 10.4.32 + `GET /comments/{commentId}/replies?page=0&size=10` phân trang 1 tầng con trực tiếp, không N+1).
  - Tách bạch phạm vi `SOCIAL-01` (text-only post + Feed `LATEST`, không phụ thuộc Media Service) và `SOCIAL-02` (mở rộng `MediaPurpose`/`MediaEntityType`, `mediaIds` diff, cleanup media).
- **File thay đổi**: [23-Social-Feed-Technical-Design.md](file:///c:/Projects/SmartShop/docs/23-Social-Feed-Technical-Design.md) (v1.1), [10-Progress-Log.md](file:///c:/Projects/SmartShop/docs/10-Progress-Log.md).
- **Kết quả kiểm tra**: Chỉ sửa 2 file Markdown được phép; không sửa source code, database, Flyway migration hay thêm dependency; chưa `commit`/`push`.
- **Vấn đề còn mở**: Chưa chốt ngưỡng/tầng Rate Limiting (đặc biệt `POST /shares`) và xử lý `PENDING_ATTACH` trên public R2.

### SOCIAL-01C – Concurrency & Transaction Design Review (04/12/2026)
- **Nội dung thay đổi**:
  - Chốt chiến lược khóa điều phối `social_posts FOR UPDATE` trước khi khóa `social_comments` theo `id ASC` cho mọi thao tác thay đổi cây comment (`createComment`/reply, `HIDE`, `RESTORE`, `DELETE`, `RESOLVE_REPORT_HIDE`), bảo đảm không lọt reply `VISIBLE` dưới comment đã bị ẩn/xóa.
  - Đặc tả quy trình transaction 8 bước cho `createComment`, `HIDE`, `RESTORE`, `DELETE`, bảng phân tích 8 tình huống race condition/deadlock, và đánh giá đánh đổi hiệu năng cho MVP.
  - Hiệu chỉnh bảng đếm query chính xác cho API comment/replies (`replyLimit = 0`: tối đa 4 queries; `replyLimit > 0`: tối đa 6 queries; `/replies`: tối đa 5 queries).
- **File thay đổi**: [23-Social-Feed-Technical-Design.md](file:///c:/Projects/SmartShop/docs/23-Social-Feed-Technical-Design.md) (v1.2), [10-Progress-Log.md](file:///c:/Projects/SmartShop/docs/10-Progress-Log.md).
- **Kết quả kiểm tra**: Chỉ sửa 2 file Markdown được phép; không sửa source code, database, Flyway migration hay thêm dependency; chưa `commit`/`push`.
- **Vấn đề còn mở**: Chưa chốt ngưỡng/tầng Rate Limiting (đặc biệt `POST /shares`) và xử lý `PENDING_ATTACH` trên public R2.

### SOCIAL-01 – Schema & Post Core Implementation (04/12/2026)
- **Phạm vi đã làm**:
  - Migration [V14__add_social_feed.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V14__add_social_feed.sql): tạo đủ 7 bảng (`social_posts`, `social_post_products`, `social_post_reactions`, `social_post_shares`, `social_reports`, `social_moderation_logs`, `social_comments`) tương thích MariaDB 10.4.32.
  - Backend SocialPost Core: [SocialPost.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialPost.java), [SocialPostStatus.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialPostStatus.java), [SocialPostRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialPostRepository.java), DTOs (`CreateSocialPostRequest`, `UpdateSocialPostRequest`, `SocialAuthorSummary`, `SocialPostResponse`), [SocialPostService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java), [SocialPostController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/SocialPostController.java), và phân quyền trong [SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java).
  - Chưa triển khai Media Integration (`SOCIAL-02`), Reaction/Comment (`SOCIAL-03`), Product Tagging/`RANKED` Feed (`SOCIAL-04`), Share/Moderation (`SOCIAL-05`), Frontend (`SOCIAL-06`).
- **Kiểm thử**:
  - [SocialPostIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialPostIntegrationTest.java): `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0` (xác nhận migration V14 tạo đủ 7 bảng, Post CRUD text-only, ownership kể cả chặn ADMIN sửa/xóa qua author API, Feed `LATEST`, `/posts/me`, `/posts/{id}`).
  - Toàn bộ backend test suite: `Tests run: 308, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **Vấn đề còn tồn tại**: Chưa có rate limiting; `RANKED` sort tạm trả `400 UNSUPPORTED_FEED_SORT` cho tới `SOCIAL-04`. Chưa `commit`/`push`.

### SOCIAL-01 – Review Fix (04/12/2026)
- **Hành vi pagination đã sửa**: Cập nhật `SocialPostService.resolveBoundedSize(Integer size)` ([SocialPostService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java)) để giữ mặc định `size = 10` khi không truyền, chấp nhận `1 <= size <= 20`, và trả `400 INVALID_PAGE_SIZE` khi `size <= 0` hoặc `size > 20` (không tự động clamp về 20).
- **Test đã bổ sung**: `feedAndMyPostsValidatePageSizeBoundsDefaultAndTieBreakByIdDesc` trong [SocialPostIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialPostIntegrationTest.java) kiểm tra `size=0`, `size=-1`, `size=21` (`400 INVALID_PAGE_SIZE`), mặc định `size=10`, `size=20` hợp lệ, và sắp xếp `id DESC` khi các bài viết có cùng `created_at`.
- **Kết quả kiểm thử**:
  - `SocialPostIntegrationTest`: `Tests run: 4, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 309, Failures: 0, Errors: 0, Skipped: 1` — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **File đã thay đổi**: [SocialPostService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java), [SocialPostIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialPostIntegrationTest.java), [10-Progress-Log.md](file:///c:/Projects/SmartShop/docs/10-Progress-Log.md). Chưa `commit`/`push`.

### SOCIAL-02 – Media Integration (04/12/2026)
- **Phạm vi đã triển khai**:
  - Mở rộng [MediaPurpose.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/entity/MediaPurpose.java), [MediaEntityType.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/entity/MediaEntityType.java), [MediaValidationService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaValidationService.java) (`SOCIAL_POST` -> `PUBLIC`, `IMAGE`/`VIDEO`, ảnh ≤ 5 MB, video ≤ 50 MB, không check duration) và [MediaLinkService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java) (lock & authorize `SOCIAL_POST`, giới hạn tổng ≤ 5 tệp, ≤ 5 ảnh, ≤ 1 video).
  - Cập nhật DTOs (`CreateSocialPostRequest`, `UpdateSocialPostRequest`, `SocialPostMediaItem`, `SocialPostResponse`) và [SocialPostService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java): hỗ trợ bài media-only/text+media, diff `mediaIds` khi `PUT` (`toDetach` → `toKeep` reorder → `toAttach`; giữ nguyên media hiện tại nếu `mediaIds` bị bỏ qua/`null`), detach media trước khi soft-delete bài (kể cả khi có report `PENDING`), và batch hydrate `media[]` chống N+1 qua `MediaLinkRepository.findEntityMediaLinksByEntityIds`.
  - Bổ sung [SocialPostMediaIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialPostMediaIntegrationTest.java).
- **Test/build thực tế**:
  - Nhóm Social & Media (`*Social*,*Media*`): `Tests run: 79, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 313, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **Vấn đề còn tồn tại**: Chưa triển khai Reaction/Comment (`SOCIAL-03`), Product Tagging/`RANKED` Feed (`SOCIAL-04`), Share/Moderation (`SOCIAL-05`), Frontend (`SOCIAL-06`). Chưa `commit`/`push`.

### SOCIAL-03 – Reaction (04/12/2026)
- **Phạm vi đã triển khai**:
  - Entity & Repository: [SocialReactionType.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialReactionType.java) (6 loại `LIKE`, `LOVE`, `HAHA`, `WOW`, `SAD`, `ANGRY`), [SocialPostReaction.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialPostReaction.java), [SocialPostReactionRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialPostReactionRepository.java).
  - DTOs & Service & Controller: [PutSocialReactionRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/PutSocialReactionRequest.java), [SocialReactionSummaryResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialReactionSummaryResponse.java), [SocialReactionService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialReactionService.java) (khóa `social_posts FOR UPDATE` trước khi thao tác `social_post_reactions`, idempotent, không nuốt `DataIntegrityViolationException`), [SocialInteractionController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/SocialInteractionController.java) (`PUT`/`DELETE /api/v1/social/posts/{postId}/reaction`), và cập nhật [SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java).
  - Batch hydration `reactionBreakdown` và `myReaction` vào [SocialPostResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialPostResponse.java), [SocialPostService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java) và [SocialPostController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/SocialPostController.java) (không N+1, hỗ trợ optional principal trên `/feed` và `/posts/{postId}`).
  - Bổ sung [SocialReactionIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialReactionIntegrationTest.java) (tạo/đổi/gỡ reaction, idempotency, multi-user, auth/status, validation, concurrency 2 request đồng thời, hydration).
- **Kiểm thử & build**:
  - `SocialReactionIntegrationTest`: `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Nhóm Social (`*Social*`): `Tests run: 11, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 316, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **Vấn đề còn tồn tại**: Chưa triển khai Comment (phần còn lại của `SOCIAL-03`), Product Tagging/`RANKED` Feed (`SOCIAL-04`), Share/Moderation (`SOCIAL-05`), Frontend (`SOCIAL-06`). Chưa `commit`/`push`.

### SOCIAL-04 – Comment & Reply (04/12/2026)
- **Phạm vi đã triển khai**:
  - Entity & Repository: [SocialCommentStatus.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialCommentStatus.java) (`VISIBLE`, `HIDDEN`, `DELETED`), [SocialComment.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialComment.java) (nested comment tree không giới hạn cấp với `rootCommentId`, `parentCommentId`, `depth`, `hiddenByLogId`, `editedAt`, `deletedAt`), [SocialCommentRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentRepository.java) (`lockByIdForUpdate`, `lockByRootCommentIdAndStatusOrderByIdAsc` chống `REPEATABLE READ` stale read, batch `countDirectRepliesByParentIds`, native `ROW_NUMBER()` `findPreviewRepliesForRoots` tương thích MariaDB 10.4.32).
  - DTOs & Service & Controller: [CreateSocialCommentRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/CreateSocialCommentRequest.java), [UpdateSocialCommentRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/UpdateSocialCommentRequest.java), [SocialCommentNodeResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialCommentNodeResponse.java), [SocialCommentService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialCommentService.java) (khóa `social_posts FOR UPDATE` trước khi khóa `social_comments`, soft delete toàn bộ hậu duệ `VISIBLE` theo BFS, giảm `comment_count` đúng số node chuyển `VISIBLE -> DELETED`, batch-load tree không N+1), [SocialInteractionController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/SocialInteractionController.java) (5 endpoints: `POST/GET /posts/{postId}/comments`, `PUT/DELETE /comments/{commentId}`, `GET /comments/{commentId}/replies`), và cập nhật [SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java).
  - Bổ sung [SocialCommentIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialCommentIntegrationTest.java) (tạo root/reply đa tầng, validation, auth/status, sửa/xóa subtree đa tầng không trừ trùng node `HIDDEN`/`DELETED`, đọc cây comment & replies phân trang, concurrency tạo reply song song và tạo reply song song xóa comment cha).
- **Kiểm thử & build**:
  - `SocialCommentIntegrationTest`: `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Nhóm Social (`*Social*`): `Tests run: 14, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 319, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **Vấn đề còn tồn tại**: Chưa triển khai Product Tagging/`RANKED` Feed, Share, Report/Moderation, Frontend. Chưa `commit`/`push`.

### SOCIAL-04 – Review Fix: Delete Nested Comment Tree Through HIDDEN Nodes (04/12/2026)
- **Phạm vi đã sửa**:
  - [SocialCommentRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentRepository.java): thay `lockByRootCommentIdAndStatusOrderByIdAsc` bằng `lockByRootCommentIdOrderByIdAsc` (`SELECT * FROM social_comments WHERE root_comment_id = :rootCommentId ORDER BY id ASC FOR UPDATE`) để khóa toàn bộ cây theo thứ tự xác định `id ASC` mà không lọc mất node `HIDDEN` trước khi dựng cây.
  - [SocialCommentService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialCommentService.java): thay `collectVisibleSubtreeForDelete` bằng `collectSubtreeForDelete` duyệt BFS qua mọi node trung gian kể cả `HIDDEN`/`DELETED`, chỉ gom các node chưa `DELETED` để chuyển sang `DELETED`, xóa `hidden_by_log_id = null`, gán `deleted_at = now`, và chỉ trừ `comment_count` theo số node thực sự chuyển từ `VISIBLE -> DELETED`.
  - [SocialCommentIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialCommentIntegrationTest.java): bổ sung `deleteSubtreeThroughHiddenIntermediateNodes` kiểm thử xóa root và middle-level comment có node `HIDDEN` trung gian, hậu duệ `VISIBLE`, node `DELETED` có sẵn, kiểm tra `hidden_by_log_id = null`, `deleted_at != null`, `comment_count` chính xác và xóa lặp lại không trừ trùng.
- **Kiểm thử & build**:
  - `SocialCommentIntegrationTest`: `Tests run: 4, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Nhóm Social (`*Social*`): `Tests run: 15, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 320, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.

### SOCIAL-05 – Share (04/12/2026)
- **Phạm vi đã triển khai**:
  - Entity & Repository: [SocialPostShare.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialPostShare.java) (ánh xạ bảng `social_post_shares`, không tạo unique constraint `(post_id, user_id)`), [SocialPostShareRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialPostShareRepository.java).
  - DTOs, Service & Controller: [CreateSocialShareRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/CreateSocialShareRequest.java), [SocialShareResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialShareResponse.java), [SocialShareService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialShareService.java), mở rộng [SocialInteractionController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/SocialInteractionController.java) và [SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java).
  - API & Nghiệp vụ: `POST /api/v1/social/posts/{postId}/shares` (role `CUSTOMER`, `SELLER`, `ADMIN`), chỉ hỗ trợ `INTERNAL_LINK` (mặc định khi bỏ qua hoặc `null`; kênh khác trả `400 INVALID_SHARE_CHANNEL`), chỉ cho share post `PUBLISHED` và `deleted_at IS NULL` (còn lại trả `404 POST_NOT_FOUND`), cho phép cùng user share nhiều lần, trả `postId`, `shareCount`, `sharePath = "/feed/posts/{postId}"`.
  - Transaction & Concurrency: `@Transactional`, khóa `social_posts FOR UPDATE` trước khi insert `social_post_shares` và tăng `share_count` thêm 1 trong cùng transaction, tuần tự hóa các request đồng thời.
  - Integration Test: [SocialShareIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialShareIntegrationTest.java) (happy path, mặc định `INTERNAL_LINK`, lặp lại cùng user/nhiều user, guest `401`, post không tồn tại/`HIDDEN`/`DELETED`/`deleted_at != null`, user inactive/soft-deleted, channel không hợp lệ, rollback khi lỗi, concurrency 6 luồng đồng thời).
- **Kiểm thử & build**:
  - `SocialShareIntegrationTest`: `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Nhóm Social (`*Social*`): `Tests run: 18, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 323, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **Vấn đề còn tồn tại**: Chưa triển khai Product Tagging/`RANKED` Feed, Report/Moderation, Frontend. Chưa `commit`/`push`.

### SOCIAL-06 – Product Tagging (04/12/2026)
- **Phạm vi đã triển khai**:
  - Entity & Repository: [SocialPostProduct.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialPostProduct.java) (ánh xạ bảng `social_post_products` trong V14, không tạo unique constraint hay migration mới), [SocialPostProductRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialPostProductRepository.java).
  - DTOs: [SocialPostProductItem.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialPostProductItem.java) (`id`, `name`, `slug`, `minPrice`, `primaryImageUrl`, `available`), mở rộng [CreateSocialPostRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/CreateSocialPostRequest.java), [UpdateSocialPostRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/UpdateSocialPostRequest.java) (`productIds`), [SocialPostResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialPostResponse.java) (`products`, mặc định `[]`).
  - Service ([SocialPostService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java)):
    - Quy tắc `productIds`: tối đa 5 sản phẩm (`400 PRODUCT_TAG_LIMIT_EXCEEDED`), không trùng ID (`400 DUPLICATE_PRODUCT_TAG`), xác minh từng sản phẩm qua `ProductService.getEligiblePublicProduct(productId)` (`404 PRODUCT_NOT_FOUND`), không giới hạn theo Store của người đăng.
    - `createPost`: kiểm tra và lưu `social_post_products` theo `display_order` trong cùng `@Transactional`; lỗi thì rollback toàn bộ bài viết.
    - `updatePost`: `productIds == null` giữ nguyên; `productIds == []` gỡ hết; danh sách mới đồng bộ diff (`delete -> flush -> keepUpdate -> insert`) trong cùng `@Transactional` và khóa `social_posts FOR UPDATE`, giữ nguyên logic diff media.
    - Batch hydration (`hydrateTaggedProducts`) chống N+1: batch-load `SocialPostProduct` theo `postIds`, batch-load `Product` + `Store` + `Category` qua `findWithDetailsByIdIn`, đánh giá `isProductPubliclyEligible`, batch-load `ProductVariant` `ACTIVE` để tính `minPrice` động (không lưu snapshot giá) và ảnh chính qua `ProductImageRepository.findByProductIdInAndIsPrimaryTrue` fallback `MediaLinkRepository` (`PRODUCT_IMAGE` `PUBLIC` `ATTACHED`). Sản phẩm không còn public trả `available = false`, `slug = null`, `minPrice = null`, `primaryImageUrl = null` và giữ nguyên liên kết DB.
  - Integration Test: [SocialProductTaggingIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialProductTaggingIntegrationTest.java) (Create/Update/Rollback kết hợp media/Hydration Feed & Detail & My Posts/Availability toggle/Dynamic pricing/MediaLink image fallback).
- **Kiểm thử & build**:
  - `SocialProductTaggingIntegrationTest`: `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Nhóm Social (`*Social*`): `Tests run: 21, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 326, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **Trạng thái**: Đã commit và push lên `main` (commit `2493caabd998e7036df7f679b558f3bae0a10280`). Chưa triển khai `RANKED` Feed, Report/Moderation, Frontend.

### SOCIAL-07 – Moderation & Reports (04/12/2026)
- **Phạm vi đã triển khai**:
  - Enums & Entities (tái sử dụng bảng `social_reports` và `social_moderation_logs` trong V14, không tạo migration mới): [SocialTargetType.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialTargetType.java), [SocialReportReasonCode.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialReportReasonCode.java), [SocialReportStatus.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialReportStatus.java), [SocialModerationAction.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialModerationAction.java), [SocialReport.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialReport.java), [SocialModerationLog.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/entity/SocialModerationLog.java).
  - Repositories: [SocialReportRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialReportRepository.java), [SocialModerationLogRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialModerationLogRepository.java), mở rộng [SocialPostRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialPostRepository.java) và [SocialCommentRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentRepository.java) (scalar target projection, `lockRootTreeByIdAsc` `FOR UPDATE`).
  - DTOs, Service & Controllers: [CreateSocialReportRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/CreateSocialReportRequest.java), [HandleSocialReportRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/HandleSocialReportRequest.java), [ModerateSocialTargetRequest.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/ModerateSocialTargetRequest.java), [SocialReportHandleAction.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialReportHandleAction.java), [SocialDirectModerationAction.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialDirectModerationAction.java), [SocialReportResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialReportResponse.java), [SocialModerationLogResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialModerationLogResponse.java), [SocialModerationService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialModerationService.java), [AdminSocialModerationController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/AdminSocialModerationController.java), cập nhật [SocialInteractionController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/SocialInteractionController.java) và [SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java).
  - API & Nghiệp vụ:
    - `POST /api/v1/social/reports` (`CUSTOMER`/`SELLER`/`ADMIN`, chặn self-report `400 CANNOT_REPORT_OWN_CONTENT`, chặn trùng `409 DUPLICATE_REPORT`, chỉ report target công khai, trim `reasonDetail` tối đa 1000 ký tự).
    - `GET /api/v1/admin/social/reports`, `POST /api/v1/admin/social/reports/{reportId}/handle` (`RESOLVE_HIDE` / `DISMISS`), `POST /api/v1/admin/social/posts/{postId}/moderate` (`HIDE` / `RESTORE`), `POST /api/v1/admin/social/comments/{commentId}/moderate` (`HIDE` / `RESTORE`), `GET /api/v1/admin/social/moderation-logs`.
    - Locking & Batch: khóa `social_posts FOR UPDATE` -> `social_comments` theo `id ASC` -> `social_reports FOR UPDATE`; sử dụng `hidden_by_log_id` để khôi phục đúng batch `HIDE` của comment, kiểm tra tổ tiên `VISIBLE` (`409 ANCESTOR_COMMENT_NOT_VISIBLE`), không trừ/cộng trùng `comment_count` và không khôi phục comment `DELETED`.
  - Integration Test: [SocialModerationIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialModerationIntegrationTest.java) (tạo report, danh sách admin, xử lý report, moderation post & cây comment 4 tầng, moderation logs, concurrency).
- **Kiểm thử & build**:
  - `SocialModerationIntegrationTest`: `Tests run: 4, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Nhóm Social (`*Social*`): `Tests run: 25, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 330, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **Trạng thái**: Chưa commit/push, chờ review độc lập.

### SOCIAL-07 – Review Fix: Report Locking, Concurrency Tests & Admin Target Preview (04/12/2026)
- **Commit nền**: `6987815b9a4a99559d3b83d87ba9f3358b46b63b`.
- **Phạm vi đã sửa**:
  - **Report locking & duplicate guard**: Cập nhật [SocialModerationService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialModerationService.java) và [SocialReportRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialReportRepository.java): `createReport` khóa `social_posts FOR UPDATE` trước (và `social_comments FOR UPDATE` nếu target là `COMMENT` theo đúng thứ tự `social_posts` -> `social_comments`), sau đó dùng locking read `lockExistingReportId(...)` (`FOR UPDATE`) để tránh `REPEATABLE READ` stale snapshot và đảm bảo request trùng đồng thời trả `409 DUPLICATE_REPORT` thay vì `500`.
  - **Admin target preview (không N+1)**: Tạo [SocialReportTargetPreview.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/SocialReportTargetPreview.java) và [AdminSocialReportResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/AdminSocialReportResponse.java), bổ sung `findAllWithAuthorByIdIn` trên [SocialPostRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialPostRepository.java) và [SocialCommentRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentRepository.java), cập nhật `GET /api/v1/admin/social/reports` trong [AdminSocialModerationController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/AdminSocialModerationController.java) để batch-load `targetPreview` (giới hạn `contentPreview` 200 ký tự, vẫn trả report khi target đã `DELETED`, giữ nguyên contract `POST /api/v1/social/reports`).
  - **Concurrency integration tests**: Bổ sung `concurrentReportCreationAndAdminTargetPreview` trong [SocialModerationIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialModerationIntegrationTest.java) kiểm thử trùng reporter đồng thời, nhiều reporter đồng thời, report đồng thời `HIDE` post/comment, và `targetPreview` với nội dung dài/đã xóa.
- **Kiểm thử & build**:
  - `SocialModerationIntegrationTest`: `Tests run: 5, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Nhóm Social (`*Social*`): `Tests run: 26, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 331, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **Trạng thái**: Chưa commit/push, chờ review độc lập.

### SOCIAL-08 – Ranked Feed (05/12/2026)
- **Commit nền**: `56b085260801a68da43d7c6f727f17e60f89d22e`.
- **Phạm vi đã triển khai**:
  - Cấu hình: [SocialFeedProperties.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/config/SocialFeedProperties.java) (`@ConfigurationProperties(prefix = "app.social.feed")`) và [application.properties](file:///c:/Projects/SmartShop/backend/src/main/resources/application.properties) với các giá trị mặc định `weightReaction = 1.0`, `weightComment = 2.0`, `weightShare = 1.5`, `gravityAlpha = 1.5`, `rankedWindowDays = 30`.
  - Repository & Service & Controller: [SocialPostRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/repository/SocialPostRepository.java) (`findLatestFeed`, `findRankedPostIds`, `countRankedPosts`), [SocialPostService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/SocialPostService.java), [SocialPostController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/controller/SocialPostController.java).
  - API & Nghiệp vụ:
    - `GET /api/v1/social/feed?page=0&size=10&sort=RANKED&authorUserId=`: mặc định `sort = RANKED` khi bỏ qua/rỗng, hỗ trợ `RANKED | LATEST`, giá trị khác trả `400 INVALID_FEED_SORT`; hỗ trợ optional `authorUserId` cho cả hai chế độ.
    - `RANKED` chỉ lấy bài `PUBLISHED`, `deleted_at IS NULL`, `created_at` trong cửa sổ 30 ngày gần nhất, sắp xếp theo công thức `(1 + w_r*R + w_c*C + w_s*S) / (max(0, ageHours) + 2)^alpha DESC, created_at DESC, id DESC`; giữ nguyên batch hydration không N+1 (`author`, `media`, `products`, `reactionBreakdown`, `myReaction`).
  - Tests: cập nhật [SocialPostIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialPostIntegrationTest.java) & [SocialPostMediaIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialPostMediaIntegrationTest.java), bổ sung [SocialRankedFeedIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/SocialRankedFeedIntegrationTest.java).
- **Kiểm thử & build**:
  - `SocialRankedFeedIntegrationTest`: `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Nhóm Social (`*Social*`): `Tests run: 28, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
  - Toàn bộ backend test suite: `Tests run: 333, Failures: 0, Errors: 0, Skipped: 1` (1 test skip có sẵn trong repo) — `BUILD SUCCESS`.
  - `mvnw package -DskipTests`: `BUILD SUCCESS`.
- **Trạng thái**: Chưa commit/push, chờ review độc lập.

### TASK: SOCIAL-FE-02 – Foundation, API Client, Validation & Routing (05/12/2026)
- **Commit**: `8fb56c60939f2af1018d9dcff376c1d604193994`.
- **Phạm vi đã triển khai**:
  - Tạo mới: [socialApi.js](file:///c:/Projects/SmartShop/frontend/src/features/social/api/socialApi.js), [adminSocialApi.js](file:///c:/Projects/SmartShop/frontend/src/features/social/api/adminSocialApi.js), [socialFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/social/utils/socialFormatters.js), [SocialRoutePlaceholders.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/pages/SocialRoutePlaceholders.jsx).
  - Chỉnh sửa: [mediaValidation.js](file:///c:/Projects/SmartShop/frontend/src/features/media/utils/mediaValidation.js), [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx), [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js).
  - Nội dung chính: Social & Admin Social API clients dùng `apiClient`, bổ sung `SOCIAL_POST` vào media validation, formatters thuần cho Social Feed, khai báo routing (`/feed`, `/feed/posts/:postId`, `/feed/me`, `/feed/create`, `/feed/posts/:postId/edit`, `/admin/social`) và navigation phân quyền theo role.
- **Kiểm thử & build (kết quả do Agent báo cáo)**:
  - `npm run lint`: exit code `0`, `0` errors, `4` warnings có sẵn ở các file khác.
  - `npm run build`: exit code `0`, build thành công.
  - Ghi chú: Chưa có unit test runner riêng trong frontend.
- **Trạng thái**: Đã push, đang chờ review độc lập.

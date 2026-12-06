# ADMIN-ACCOUNT-OVERVIEW – Audit Kiến Trúc Tài Khoản & Bảo Mật

> **Task:** `ADMIN-ACCOUNT-01` (Audit Only – Không chỉnh sửa code nghiệp vụ)  
> **Ngày audit:** 2026-12-06  
> **Trạng thái:** `AUDIT_COMPLETED – AWAITING OWNER REVIEW`

---

## 1. Kiến trúc User / Role hiện tại

### 1.1. Database Schema (`V1__init_schema.sql`)
- **`users`** (`backend/src/main/resources/db/migration/V1__init_schema.sql`, dòng 2–15):
  - `id` (`BIGINT AUTO_INCREMENT PK`)
  - `email` (`VARCHAR(255) NOT NULL`, unique constraint `uk_users_email`)
  - `password_hash` (`VARCHAR(255) NOT NULL`)
  - `full_name` (`VARCHAR(150) NOT NULL`)
  - `phone` (`VARCHAR(20)`, index `idx_users_phone`)
  - `avatar_url` (`VARCHAR(1000)`)
  - `status` (`ENUM('ACTIVE','INACTIVE','LOCKED','PENDING') NOT NULL DEFAULT 'ACTIVE'`, index `idx_users_status`)
  - `email_verified` (`BOOLEAN NOT NULL DEFAULT FALSE`)
  - `created_at`, `updated_at`, `deleted_at` (`DATETIME(3)`)
- **`roles`** & **`user_roles`** (`V1__init_schema.sql`, dòng 17–32, 354–355):
  - `roles` chứa 3 role seed sẵn: `CUSTOMER`, `SELLER`, `ADMIN`.
  - `user_roles` là bảng nối nhiều-nhiều (`PRIMARY KEY(user_id, role_id)`, FK `fk_user_roles_user`, `fk_user_roles_role`). Một user có thể giữ đồng thời nhiều role (ví dụ `CUSTOMER` + `SELLER` sau khi đơn đăng ký Seller được duyệt trong `SellerApplicationService.approveApplication`).
- Không có migration nào từ `V2` đến `V17` thay đổi cấu trúc bảng `users`, `roles`, `user_roles`.

### 1.2. Backend Entities, Enums, Repositories & DTOs
- **`User`** (`backend/src/main/java/com/smartshop/modules/user/entity/User.java`): map bảng `users`, dùng `@Enumerated(EnumType.STRING)` cho `UserStatus`, có `@PrePersist` / `@PreUpdate`.
- **`UserStatus`** (`backend/src/main/java/com/smartshop/modules/user/entity/UserStatus.java`): `ACTIVE`, `INACTIVE`, `LOCKED`, `PENDING`.
- **`Role`** (`backend/src/main/java/com/smartshop/modules/user/entity/Role.java`): không có enum `RoleName`; tên role lưu dạng `String` (`"CUSTOMER"`, `"SELLER"`, `"ADMIN"`).
- **`UserRole`** & **`UserRoleId`** (`backend/src/main/java/com/smartshop/modules/user/entity/UserRole.java`, `UserRoleId.java`): `@EmbeddedId`, `@MapsId("userId")`, `@MapsId("roleId")`.
- **`UserRepository`** (`backend/src/main/java/com/smartshop/modules/user/repository/UserRepository.java`):
  - `findByEmail`, `existsByEmail`, `countByStatus` — **chưa** lọc `deletedAt IS NULL`.
  - `lockByIdForUpdate(id)` — native `SELECT * FROM users WHERE id = :id FOR UPDATE`.
  - `searchActiveChatTargets(...)` — lọc `u.deletedAt IS NULL AND u.status = UserStatus.ACTIVE`.
- **`RoleRepository`** (`backend/src/main/java/com/smartshop/modules/user/repository/RoleRepository.java`): `findByName`, `existsByName`.
- **`UserRoleRepository`** (`backend/src/main/java/com/smartshop/modules/user/repository/UserRoleRepository.java`): `findWithRoleByUserId` và `findWithRoleByUserIdIn` (`JOIN FETCH ur.role` tránh N+1).
- **`UserResponse`** (`backend/src/main/java/com/smartshop/modules/user/dto/UserResponse.java`): trả `id`, `email`, `fullName`, `phone`, `avatarUrl`, `status`, `emailVerified`, `roles` (không bao giờ trả `passwordHash`; hiện chưa gồm `createdAt`, `updatedAt`, `deletedAt`).

---

## 2. Các API và Service có thể tái sử dụng

- **`UserService`** (`backend/src/main/java/com/smartshop/modules/user/service/UserService.java`) & **`UserController`** (`/api/v1/users/me*`):
  - `requireActiveUser(userId, lockForUpdate)`: kiểm tra `deletedAt != null || status != UserStatus.ACTIVE`.
  - `changePassword`: dùng `PasswordEncoder.encode(...)` (`BCryptPasswordEncoder`) để băm mật khẩu mới.
- **`AuthService`** (`backend/src/main/java/com/smartshop/modules/auth/service/AuthService.java`):
  - Chuẩn hóa email (`trim().toLowerCase(Locale.ROOT)`), kiểm tra trùng email và bắt `DataIntegrityViolationException` -> `DuplicateResourceException("EMAIL_ALREADY_EXISTS", ...)`.
- **`UserRoleRepository.findWithRoleByUserIdIn`**: tái sử dụng để load danh sách role theo batch cho trang danh sách tài khoản Admin mà không bị N+1 query.
- **`GlobalExceptionHandler`** (`backend/src/main/java/com/smartshop/common/exception/GlobalExceptionHandler.java`): đã chuẩn hóa `BusinessException`, `ResourceNotFoundException` (404), `DuplicateResourceException` (409), `MethodArgumentNotValidException` (400 `validationError`), `AccessDeniedException` (403).
- **`ApiResponse`** (`backend/src/main/java/com/smartshop/common/dto/ApiResponse.java`): envelope chuẩn `{ success, message, data, errorCode, fieldErrors }` đang được toàn bộ backend và `frontend/src/services/apiClient.js` sử dụng.

---

## 3. Cấu trúc Admin Dashboard hiện tại (Frontend)

- **Routing (`frontend/src/routes/AppRouter.jsx`):**
  - Toàn bộ route Admin nằm trong `<Route element={<ProtectedRoute allowedRoles={['ADMIN']} />}>` (dòng 109–124): `/admin/categories`, `/admin/shipments`, `/admin/payments`, `/admin/payments/reconciliation`, `/admin/payments/transactions/:id`, `/admin/vouchers`, `/admin/returns`, `/admin/returns/:id`, `/admin/reviews`, `/admin/social`, `/admin/seller-applications`.
  - Chưa có route `/admin/users` hay `/admin/accounts`.
- **Guard (`frontend/src/routes/ProtectedRoute.jsx`):** kiểm tra `isAuthenticated` và `user?.roles` chứa `'ADMIN'`; nếu không hợp lệ chuyển về `/login` hoặc `/account`.
- **Layout & Navigation (`frontend/src/components/layout/AppShell.jsx`, `navigationConfig.js`):**
  - Không có `AdminLayout` riêng; các trang Admin dùng chung `<AppShell>` và khai báo menu trong nhóm `'admin'` (`label: 'Quản trị'`) tại `navigationConfig.js` (dòng 94–110, 144).
- **Tổ chức Feature (`frontend/src/features/`):**
  - Thư mục `frontend/src/features/admin/` hiện trống (0 file); mỗi module Admin nằm trong feature domain tương ứng (hoặc có thể đặt dưới `features/admin/` hoặc `features/user/` nếu tách module quản lý tài khoản).
- **UI Conventions đang dùng ở các trang Admin:**
  - Bộ lọc tìm kiếm: `Card` + `Input` (debounce ~300ms, reset `page = 0`) + native `<select>` + nút refresh (`RefreshCw`).
  - Bảng dữ liệu responsive: Desktop dùng `<table/>` thuần trong `rounded-xl border border-slate-200 bg-white shadow-sm`; Mobile dùng danh sách `Card` xếp dọc; loading dùng `Skeleton`.
  - Phân trang 0-indexed (`page`, `size`), tương thích Spring `Page` (`content`, `totalPages`, `totalElements`).
  - UI Kit (`frontend/src/components/ui/`): chỉ có 7 component (`alert`, `badge`, `button`, `card`, `input`, `label`, `skeleton`). **Chưa cài** `Dialog`, `Table`, `Select`, `Toast`. Các modal hiện tại dùng custom overlay `fixed inset-0 z-50` + `framer-motion` + `role="dialog" aria-modal="true"`; thông báo dùng state `feedback` + `<Alert>`.
  - API & Hooks: `apiClient` (`frontend/src/services/apiClient.js`) + `useQuery`/`useMutation` + query key factory (`*Keys`) + `react-hook-form` + `zod` (`@hookform/resolvers/zod`).

---

## 4. Quan hệ dữ liệu và rủi ro khi xóa tài khoản

### 4.1. Khóa ngoại trỏ tới `users(id)` (Migrations `V1`–`V17`)
Có **38 khóa ngoại** trên nhiều bảng nghiệp vụ trỏ về `users(id)`, **tất cả đều dùng `ON DELETE RESTRICT`** (không có `CASCADE` hay `SET NULL`):
- `V1`: `user_roles`, `addresses`, `seller_applications` (`user_id`, `reviewed_by`), `stores`, `carts`, `orders`, `seller_orders` (`cancelled_by_user_id`), `reviews`, `conversations` (`customer_id`), `messages` (`sender_id`).
- `V2`: `vouchers` (`created_by_user_id`), `voucher_usages`.
- `V4`: `return_requests` (`customer_id`, `reviewed_by_user_id`, `received_by_user_id`, `refunded_by_user_id`).
- `V5`: `payment_transactions` (`user_id`, `reconciled_by_user_id`).
- `V6`: `media_files` (`owner_user_id`).
- `V7`: `store_reviews`, `review_replies` (`seller_user_id`), `review_reports` (`reporter_user_id`, `handled_by_user_id`), `review_moderation_logs` (`target_author_user_id`, `actor_user_id`).
- `V9`: `videos`, `video_likes`, `video_comments`.
- `V10`, `V12`: `conversation_participants`, `message_user_deletions`, `messages` (`recalled_by_user_id`).
- `V14`, `V15`: `social_posts`, `social_post_reactions`, `social_post_shares`, `social_reports`, `social_moderation_logs`, `social_comments`, `social_comment_reactions`, `video_comment_likes`.
- `V17`: `store_followers`.

### 4.2. Rủi ro khi xóa / khóa tài khoản
1. **Xóa vật lý (Hard Delete) không khả thi và vi phạm quy tắc dự án:** Sẽ lỗi FK constraint ngay khi user có đơn hàng, cửa hàng, đánh giá, tin nhắn, bài viết, media... đồng thời `AGENTS.md` cấm cascade-delete dữ liệu lịch sử đơn hàng/thanh toán.
2. **Soft Delete (`deletedAt` + `status = INACTIVE`) + `uk_users_email`:**
   - `uk_users_email(email)` là `UNIQUE` toàn bảng (gồm cả bản ghi `deleted_at IS NOT NULL`), và `UserRepository.existsByEmail` chưa lọc `deletedAt`. Nếu không xử lý email khi soft-delete (hoặc không chấp nhận giữ email đã xóa không cho đăng ký lại), việc đăng ký lại bằng email cũ sẽ bị chặn với lỗi `409 EMAIL_ALREADY_EXISTS`.
3. **Tác động lên Store / Catalog khi khóa hoặc soft-delete Seller:**
   - `StoreService` kiểm tra cả `user.deletedAt == null && user.status == ACTIVE`, nhưng `ProductRepository` hiện chủ yếu kiểm tra `p.store.user.deletedAt IS NULL` (chưa đồng bộ chặt `user.status == ACTIVE` ở mọi query sản phẩm). Cần đảm bảo khi Seller bị `LOCKED` hoặc soft-delete thì Store/Product công khai cũng phản ánh nhất quán.
4. **Admin tự khóa/xóa mình hoặc khóa/xóa Admin cuối cùng:**
   - Cần chặn rõ ràng ở Service (`actorUserId.equals(targetUserId)` và đếm số Admin active còn lại trước khi lock/delete).

---

## 5. Cơ chế bảo mật hiện tại

- **`SecurityConfig`** (`backend/src/main/java/com/smartshop/security/SecurityConfig.java`):
  - Stateless JWT (`SessionCreationPolicy.STATELESS`), `@EnableMethodSecurity`.
  - Dòng 90: `.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")` bảo vệ toàn bộ endpoint `/api/v1/admin/**`. Một số controller (như `AdminReviewModerationController`, `AdminSocialModerationController`) còn gắn thêm `@PreAuthorize("hasRole('ADMIN')")`.
  - Dòng 144–146: `PasswordEncoder` là `BCryptPasswordEncoder`.
- **`JwtService`** (`backend/src/main/java/com/smartshop/security/JwtService.java`):
  - Ký HS256 với `sub = userId`, `email`, `roles`, `iat`, `exp` (mặc định 1 giờ). Không có refresh token, không có `tokenVersion`, không có bảng thu hồi JWT.
- **`JwtAuthenticationFilter`** (`backend/src/main/java/com/smartshop/security/JwtAuthenticationFilter.java`) & **`CustomUserDetails`** (`CustomUserDetails.java`):
  - **Điểm mạnh:** Trên **mỗi request có Bearer token**, filter đều gọi `userDetailsService.loadUserById(userId)` từ DB và kiểm tra `userDetails.isEnabled() && userDetails.isAccountNonLocked()` (`deletedAt == null && status == ACTIVE && status != LOCKED`).
  - Do đó, khi Admin **khóa (`LOCKED`)** hoặc **soft-delete (`deletedAt != null`)** tài khoản, JWT đang lưu ở trình duyệt của user đó **mất hiệu lực ngay ở request tiếp theo** (bị trả `401 UNAUTHORIZED`).
  - **Điểm hạn chế:** Khi Admin **đổi mật khẩu** hoặc **đổi email** của user, JWT cũ (nếu user vẫn `ACTIVE`) vẫn hợp lệ cho tới khi hết hạn `exp` vì chưa có `tokenVersion` hoặc `passwordChangedAt` check.

---

## 6. Những phần đã có và những phần còn thiếu

| Hạng mục | Trạng thái | Ghi chú |
|---|---|---|
| Bảng `users`, `roles`, `user_roles`, trường `status`, `deleted_at` | **Đã có** | `V1__init_schema.sql`, `User.java`, `UserStatus.java` |
| Bảo vệ `/api/v1/admin/**` bằng `ADMIN` & `BCryptPasswordEncoder` | **Đã có** | `SecurityConfig.java` |
| Kiểm tra `status` & `deletedAt` trên từng request JWT | **Đã có** | `JwtAuthenticationFilter.java` + `CustomUserDetails.java` |
| Query tìm kiếm/lọc phân trang tài khoản cho Admin (tên, email, ID, role, status) | **Còn thiếu** | `UserRepository` chưa có query admin |
| API & Service quản lý tài khoản Admin (list, detail, update name/email, reset password, lock/unlock, soft delete) | **Còn thiếu** | Chưa có `AdminUserController` / `AdminUserService` |
| Bảo vệ nghiệp vụ Admin (chặn tự khóa/xóa, chặn khóa/xóa Admin cuối cùng, không cho đổi Role) | **Còn thiếu** | Cần implement trong `AdminUserService` |
| Giao diện & Route Admin Account Management (`/admin/users`) | **Còn thiếu** | `AppRouter.jsx`, `navigationConfig.js`, pages/hooks/api |

---

## 7. Đề xuất API cần bổ sung (dưới `/api/v1/admin/users`)

Tất cả endpoint đặt dưới `/api/v1/admin/users` (đã được `SecurityConfig` bảo vệ `hasRole("ADMIN")`, gắn thêm `@PreAuthorize("hasRole('ADMIN')")` ở controller):

1. `GET /api/v1/admin/users`
   - Query params: `keyword` (khớp ID chính xác nếu là số, hoặc `fullName`/`email` `LIKE`), `role` (`CUSTOMER` | `SELLER` | `ADMIN`), `status` (`ACTIVE` | `LOCKED` | `INACTIVE` | `PENDING`), `includeDeleted` (mặc định `false`), `page`, `size`, `sort`.
   - Response: `ApiResponse<PageResponse<AdminUserSummaryResponse>>` (hoặc `Page<AdminUserResponse>` theo convention hiện tại của repo).
2. `GET /api/v1/admin/users/{userId}`
   - Trả chi tiết tài khoản (`AdminUserResponse`, gồm `id`, `email`, `fullName`, `phone`, `avatarUrl`, `status`, `emailVerified`, `roles`, `createdAt`, `updatedAt`, `deletedAt`; **không** trả `passwordHash`).
3. `PATCH /api/v1/admin/users/{userId}`
   - Body: `{ fullName, email }` (validate `@NotBlank`, `@Email`, chuẩn hóa lowercase, kiểm tra trùng email ở user khác `409 EMAIL_ALREADY_EXISTS`). **Không nhận trường `roles`.**
4. `PATCH /api/v1/admin/users/{userId}/password`
   - Body: `{ newPassword, confirmPassword }` (validate độ dài tối thiểu, khớp `confirmPassword`, băm bằng `PasswordEncoder`). **Không có API đọc mật khẩu cũ.**
5. `PATCH /api/v1/admin/users/{userId}/lock` & `PATCH /api/v1/admin/users/{userId}/unlock` (hoặc `PATCH /api/v1/admin/users/{userId}/status` chỉ nhận `LOCKED` / `ACTIVE`)
   - Chặn tự khóa chính mình (`400`/`409`), chặn khóa Admin active cuối cùng, chặn thao tác lên tài khoản đã soft-delete.
6. `DELETE /api/v1/admin/users/{userId}`
   - Thực hiện **Soft Delete**: set `deletedAt = LocalDateTime.now()`, `status = UserStatus.INACTIVE`. Chặn tự xóa chính mình, chặn xóa Admin active cuối cùng, idempotent hoặc trả `409` nếu đã xóa trước đó. Không xóa vật lý dữ liệu liên quan.

---

## 8. Đề xuất DTO, Service, Repository & Frontend Components

### Backend (`com.smartshop.modules.user` hoặc `com.smartshop.modules.admin` — ưu tiên đặt trong `modules/user` giống `AdminProductController` trong `modules/catalog` hoặc `AdminSellerApplicationController` trong `modules/store`)
- **Repository:** Bổ sung trên `UserRepository`:
  - Query phân trang hỗ trợ `keyword` (ID / name / email), `roleName` (`EXISTS` trên `UserRole`), `status`, `includeDeleted`.
  - Query đếm số Admin đang hoạt động (`countActiveAdmins()` với `deletedAt IS NULL AND status = ACTIVE` và có role `ADMIN`, có thể lock `FOR UPDATE` khi khóa/xóa Admin).
  - Kiểm tra `existsByEmailIgnoreCaseAndIdNot(String email, Long id)`.
- **DTOs (`modules/user/dto/`):**
  - `AdminUserResponse`
  - `AdminUpdateUserRequest` (`fullName`, `email`)
  - `AdminResetPasswordRequest` (`newPassword`, `confirmPassword`)
- **Service & Controller:**
  - `AdminUserService` (kiểm tra tự khóa/tự xóa, Admin cuối cùng, email unique, `PasswordEncoder`, load roles batch qua `UserRoleRepository.findWithRoleByUserIdIn`).
  - `AdminUserController` (`/api/v1/admin/users`).

### Frontend (`frontend/src/features/admin/` hoặc `frontend/src/features/user/`)
- `adminUserApi.js`: gọi các endpoint `/admin/users*` qua `apiClient`.
- `adminUserSchemas.js`: Zod schemas cho form sửa tên/email và form đặt mật khẩu mới.
- `useAdminUsers.js`: `adminUserKeys` + React Query hooks (`useAdminUsersQuery`, `useAdminUserDetailQuery`, `useUpdateAdminUserMutation`, `useResetUserPasswordMutation`, `useLockUserMutation`, `useUnlockUserMutation`, `useDeleteUserMutation`).
- Pages & Dialogs (theo đúng pattern `AppShell`, `<table/>` + mobile `Card`, `framer-motion` dialog, `<Alert>` feedback):
  - `AdminUsersPage.jsx` (route `/admin/users` trong `AppRouter.jsx` + link trong `navigationConfig.js`)
  - `AdminUserEditDialog.jsx`
  - `AdminUserPasswordDialog.jsx`
  - `AdminUserConfirmActionDialog.jsx` (xác nhận khóa/mở khóa/xóa mềm)

---

## 9. Đề xuất thứ tự triển khai thành các task nhỏ

1. **ADMIN-ACCOUNT-02 (Backend Core & Security):**
   - Bổ sung query `UserRepository`, DTOs, `AdminUserService` (kèm guard không đổi role, không tự khóa/xóa, không khóa/xóa Admin cuối cùng, soft delete), `AdminUserController` và integration tests (`AdminUserIntegrationTest`) kiểm tra đầy đủ phân quyền `ADMIN`/non-`ADMIN` và các rule bảo vệ.
2. **ADMIN-ACCOUNT-03 (Frontend List, Search & Filter):**
   - Tạo `adminUserApi.js`, `useAdminUsers.js`, `AdminUsersPage.jsx`, đăng ký route `/admin/users` trong `AppRouter.jsx` và menu trong `navigationConfig.js`.
3. **ADMIN-ACCOUNT-04 (Frontend Actions & Verification):**
   - Triển khai các dialog chỉnh sửa tên/email, đặt mật khẩu mới, khóa/mở khóa, xóa mềm; kiểm thử lint/build và kiểm tra E2E.

---

## 10. Các rủi ro hoặc điểm cần xác nhận trước khi code

1. **Chính sách Email sau khi Soft Delete:**
   - Do `uk_users_email(email)` là `UNIQUE` toàn bảng, nếu giữ nguyên `email` khi soft-delete thì địa chỉ email đó không thể đăng ký lại về sau; ngược lại nếu muốn cho đăng ký lại thì cần anonymize email khi soft-delete (ví dụ `deleted_<id>_<email>`) hoặc đổi ràng buộc DB. **Cần Owner chốt** giữ nguyên email (không cho tái sử dụng) hay anonymize khi soft-delete.
2. **Hiệu lực JWT sau khi Admin đặt lại mật khẩu:**
   - Khóa/xóa mềm có hiệu lực ngay lập tức nhờ `JwtAuthenticationFilter` kiểm tra `status` & `deletedAt` trên mỗi request; riêng **đặt lại mật khẩu** chưa tự động hủy JWT đang còn hạn (tối đa 1 giờ theo config hiện tại). Cần xác nhận có chấp nhận hành vi này cho MVP hay muốn thêm `token_version` trong một migration mới.
3. **Trạng thái Store khi Seller bị khóa hoặc soft-delete:**
   - Cần xác nhận khi khóa (`LOCKED`) hoặc soft-delete tài khoản `SELLER`, chỉ ẩn hiển thị công khai theo trạng thái chủ Shop hay tự động chuyển `stores.status` sang `SUSPENDED`/`INACTIVE`.

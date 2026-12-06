# ADMIN-ACCOUNT-IMPLEMENTATION – Tài liệu kỹ thuật Backend (`ADMIN-ACCOUNT-02`)

> **Task:** `ADMIN-ACCOUNT-02 – Backend Core & Security`  
> **Mục tiêu:** Cung cấp API quản lý tài khoản Admin, cơ chế `tokenVersion` vô hiệu hóa JWT tức thì khi đặt lại mật khẩu, ẩn danh email khi xóa mềm, và suspend hiển thị Shop/Product của Seller bị khóa hoặc xóa mềm.

---

## 1. Database Migration & Entity

### `V18__add_user_token_version.sql`
```sql
ALTER TABLE users
    ADD COLUMN token_version INT NOT NULL DEFAULT 0 AFTER email_verified;
```
- **Entity:** `com.smartshop.modules.user.entity.User`
  - Thêm `tokenVersion` (`Integer`, `nullable = false`, mặc định `0` trong Java và `@PrePersist`).
- **Security Principal:** `com.smartshop.security.CustomUserDetails`
  - Mang theo `tokenVersion` đọc từ `User` mỗi lần `CustomUserDetailsService.loadUserById(userId)` được gọi.

---

## 2. Cơ chế `tokenVersion` & Xử lý JWT cũ

- **`JwtService`** (`com.smartshop.security.JwtService`):
  - Claim chuẩn: `"tokenVersion"` (`CLAIM_TOKEN_VERSION`).
  - `generateToken(userId, email, roles, tokenVersion)` gắn `tokenVersion` vào payload JWT. (Overload 3 tham số mặc định `0` để tương thích các test helper hiện có).
  - `AuthService.login(...)` phát hành JWT với `userDetails.getTokenVersion()`.
  - `parseAndValidateClaims(token)` bắt buộc claim `tokenVersion` tồn tại, là kiểu số (`Number`) và `>= 0`; nếu thiếu hoặc sai định dạng sẽ ném `JwtException` -> trả `401 UNAUTHORIZED`.
- **`JwtAuthenticationFilter`** (`com.smartshop.security.JwtAuthenticationFilter`):
  - Trên mỗi request có Bearer token, filter giải mã `tokenVersion` từ JWT và đối chiếu với `userDetails.getTokenVersion()` vừa load từ DB.
  - Nếu `tokenVersion != userDetails.getTokenVersion()` (ví dụ sau khi Admin đặt lại mật khẩu, Admin khóa tài khoản, Admin xóa mềm, hoặc người dùng tự đổi mật khẩu), filter xóa `SecurityContext` -> request bị từ chối với `401 UNAUTHORIZED`.
  - **Các thao tác tăng `tokenVersion`:**
    1. `AdminUserService.resetPassword(...)`: tăng `tokenVersion`.
    2. `AdminUserService.lockUser(...)`: tăng `tokenVersion` khi chuyển từ trạng thái khác sang `LOCKED` (idempotent nếu đã `LOCKED`). Khi `unlockUser(...)` mở khóa về `ACTIVE`, `tokenVersion` **không** đổi — mọi JWT phát hành trước khi khóa vẫn bị từ chối, buộc người dùng đăng nhập lại.
    3. `AdminUserService.softDeleteUser(...)`: tăng `tokenVersion` cùng lúc ẩn danh email và đặt `deleted_at`.
    4. `UserService.changePassword(...)`: tăng `tokenVersion` trong cùng transaction khi đổi mật khẩu thành công.
- **Chính sách đối với JWT cũ chưa có claim `tokenVersion`:**
  - Bị từ chối ngay (`401 UNAUTHORIZED`), yêu cầu người dùng đăng nhập lại để nhận token mới có `tokenVersion`.
- **Refresh Token:** Hệ thống hiện tại không sử dụng Refresh Token.

---

## 3. API Contract (`/api/v1/admin/users`)

Tất cả endpoint dưới `/api/v1/admin/users` được bảo vệ bởi `SecurityConfig` (`.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")`) và `@PreAuthorize("hasRole('ADMIN')")` trên `AdminUserController`.

### 3.1. Danh sách tài khoản
- **`GET /api/v1/admin/users`**
- **Query params:**
  - `keyword` *(optional)*: tìm theo ID chính xác (nếu là số nguyên dương), hoặc `fullName` / `email` (`LIKE`, không phân biệt hoa thường).
  - `role` *(optional)*: `CUSTOMER` | `SELLER` | `ADMIN` (role không hợp lệ -> `400 INVALID_ROLE_FILTER`).
  - `status` *(optional)*: `ACTIVE` | `LOCKED` | `INACTIVE` | `PENDING`.
  - `includeDeleted` *(boolean, default `false`)*: có bao gồm tài khoản đã soft delete hay không.
  - `page`, `size`, `sort` (`@PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = DESC)`).
- **Response (`200 OK`):** `ApiResponse<Page<AdminUserResponse>>`

### 3.2. Chi tiết tài khoản
- **`GET /api/v1/admin/users/{userId}`**
- **Response (`200 OK`):** `ApiResponse<AdminUserResponse>` (`404 USER_NOT_FOUND` nếu không tồn tại).

### 3.3. Cập nhật tên và email
- **`PATCH /api/v1/admin/users/{userId}`**
- **Request body (`AdminUpdateUserRequest`):**
  ```json
  {
    "fullName": "Nguyen Van A",
    "email": "nguyenvana@example.com"
  }
  ```
  - Validation: `fullName` (`@NotBlank`, `@Size(max = 150)`), `email` (`@NotBlank`, `@Email`, `@Size(max = 255)`).
  - Email được chuẩn hóa `trim().toLowerCase()`.
  - Không nhận và không chỉnh sửa `roles`.
- **Lỗi có thể trả:** `404 USER_NOT_FOUND`, `409 USER_ALREADY_DELETED`, `409 EMAIL_ALREADY_EXISTS`.

### 3.4. Đặt lại mật khẩu
- **`PATCH /api/v1/admin/users/{userId}/password`**
- **Request body (`AdminResetPasswordRequest`):**
  ```json
  {
    "newPassword": "NewPassword123!",
    "confirmPassword": "NewPassword123!"
  }
  ```
  - Validation: `newPassword` (`@NotBlank`, `@Size(min = 8, max = 72)`), `confirmPassword` (`@NotBlank`).
  - Khớp `newPassword.equals(confirmPassword)` (`400 PASSWORD_CONFIRMATION_MISMATCH`).
  - Băm bằng `BCryptPasswordEncoder` hiện có và tăng `tokenVersion = tokenVersion + 1`.
- **Response (`200 OK`):** `ApiResponse<Void>` (`data: null`).

### 3.5. Khóa & Mở khóa tài khoản
- **`PATCH /api/v1/admin/users/{userId}/lock`**
  - Chặn tự khóa chính mình (`409 CANNOT_LOCK_SELF`).
  - Chặn khóa Admin đang hoạt động cuối cùng (`409 CANNOT_LOCK_LAST_ADMIN`).
  - Chặn thao tác trên tài khoản đã soft-delete (`409 USER_ALREADY_DELETED`).
  - Chuyển `status = LOCKED` và tăng `tokenVersion` trong cùng transaction (idempotent nếu tài khoản đã `LOCKED`).
- **`PATCH /api/v1/admin/users/{userId}/unlock`**
  - Chặn tài khoản đã soft-delete (`409 USER_ALREADY_DELETED`).
  - Chỉ mở khóa từ `LOCKED` -> `ACTIVE` (nếu `PENDING`/`INACTIVE` -> `409 USER_NOT_LOCKED`). Không thay đổi `tokenVersion`, do đó JWT cũ trước khi khóa vẫn hết hiệu lực.

### 3.6. Xóa mềm & Ẩn danh Email
- **`DELETE /api/v1/admin/users/{userId}`**
  - Chặn tự xóa chính mình (`409 CANNOT_DELETE_SELF`).
  - Chặn xóa Admin đang hoạt động cuối cùng (`409 CANNOT_DELETE_LAST_ADMIN`).
  - Chặn xóa lại tài khoản đã xóa (`409 USER_ALREADY_DELETED`).
  - Trong cùng transaction:
    - Tạo email ẩn danh: `deleted.<userId>.<uuidHex>@deleted.smartshop.invalid` (duy nhất, hợp lệ, thuộc domain `.invalid`, không chứa email gốc).
    - Set `email = anonymizedEmail`, `status = INACTIVE`, `deletedAt = now`, tăng `tokenVersion`.
  - Email gốc được giải phóng khỏi `uk_users_email` để có thể đăng ký tài khoản mới.

### 3.7. `AdminUserResponse` DTO
```json
{
  "id": 12,
  "email": "user@example.com",
  "fullName": "Nguyen Van A",
  "phone": "0901234567",
  "avatarUrl": null,
  "status": "ACTIVE",
  "emailVerified": true,
  "roles": ["CUSTOMER"],
  "deleted": false,
  "createdAt": "2026-12-06T10:00:00",
  "updatedAt": "2026-12-06T10:00:00",
  "deletedAt": null
}
```
> Không bao giờ trả `passwordHash` hoặc `tokenVersion`.

---

## 4. Cơ chế Suspend Shop & Product của Seller

- **Không ghi đè trạng thái nghiệp vụ riêng** của `Store` (`stores.status`) hoặc `Product` (`products.status`).
- Thay vào đó, các truy vấn/service public đều kiểm tra đồng thời `store.user.deletedAt IS NULL AND store.user.status = ACTIVE`:
  - `StoreService.getPublicStore` (`GET /api/v1/stores/{id}`)
  - `StoreFollowService` (`GET/POST/DELETE /api/v1/stores/{id}/follow*`, `followers/count`)
  - `ProductRepository` (listing, search, filter, sort, detail `GET /api/v1/products*`)
  - `PublicReviewQueryService.requireActiveStore` (`GET /api/v1/stores/{id}/reviews*`)
  - `StoreRepository.searchActiveChatTargets` (tìm Shop để chat)
  - `CartService`, `CheckoutService`, `SocialPostService`, `VideoService`, `VoucherService`, `VoucherRepository`
- Khi Seller được mở khóa (`LOCKED` -> `ACTIVE`), các Shop/Product đang có trạng thái nghiệp vụ `ACTIVE` sẽ tự động hiển thị lại; các Shop/Product vốn đã `INACTIVE`/`SUSPENDED` trước đó vẫn giữ nguyên trạng thái ẩn.

---

## 5. Tích hợp Frontend (`ADMIN-ACCOUNT-03` – Đã triển khai)

- **Route & Điều hướng:**
  - Route `/admin/users` (`AdminUsersPage`) được bảo vệ trong `<ProtectedRoute allowedRoles={['ADMIN']} />` tại `frontend/src/routes/AppRouter.jsx`.
  - Mục điều hướng `Tài khoản` (`/admin/users`) nằm trong nhóm `Quản trị` tại `frontend/src/components/layout/navigationConfig.js`.
- **API, Validation & Hooks (`frontend/src/features/admin/`):**
  - `api/adminUserApi.js`: tái sử dụng `apiClient` cho 7 endpoint `/admin/users*`.
  - `schemas/adminUserSchemas.js`: `adminUpdateUserSchema`, `adminResetPasswordSchema` (Zod).
  - `hooks/useAdminUsers.js`: `adminUserKeys`, `useAdminUsersQuery`, `useAdminUserDetailQuery`, `useUpdateAdminUserMutation`, `useResetAdminUserPasswordMutation`, `useLockAdminUserMutation`, `useUnlockAdminUserMutation`, `useSoftDeleteAdminUserMutation`.
- **Pages & Components (`frontend/src/features/admin/`):**
  - `pages/AdminUsersPage.jsx`: danh sách phân trang server-side, tìm kiếm debounce theo tên/email/ID, lọc theo `role`, `status`, `includeDeleted`, làm mới, loading/empty/error states, bảng desktop + card mobile.
  - `components/AdminUserDetailDialog.jsx`: xem chi tiết tài khoản (không hiển thị mật khẩu/hash).
  - `components/AdminUserEditDialog.jsx`: sửa `fullName` và `email` (Vai trò chỉ đọc, không cho sửa).
  - `components/AdminUserPasswordDialog.jsx`: đặt mật khẩu mới + xác nhận 2 bước + nút hiện/ẩn mật khẩu.
  - `components/AdminUserConfirmActionDialog.jsx`: hộp thoại xác nhận khóa, mở khóa và xóa mềm (ẩn nút Khóa/Xóa với chính tài khoản đang đăng nhập).

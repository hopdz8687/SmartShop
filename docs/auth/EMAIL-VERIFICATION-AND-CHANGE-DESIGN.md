# EMAIL-VERIFICATION-AND-CHANGE-DESIGN – Xác minh & Thay đổi Email

> **Task:** `EMAIL-01` (Design Only – Chưa triển khai code/migration)  
> **Ngày cập nhật:** 2026-12-06  
> **Trạng thái:** `DESIGN_UPDATED – AWAITING FINAL APPROVAL`

---

## 1. Quyết định nghiệp vụ đã được Chủ dự án chốt

1. **Phiên đăng nhập sau khi đổi email (Phương án A):** Sau khi xác nhận đổi email thành công, tăng `user.tokenVersion`, vô hiệu hóa toàn bộ JWT cũ và yêu cầu người dùng đăng nhập lại bằng email mới.
2. **Bảo vệ endpoint xác nhận:** Bắt buộc người dùng đã đăng nhập **đúng tài khoản** (`token.user.id == currentUser.id`) khi gọi API xác nhận token (`/email-verification/confirm` và `/email-change/confirm`).
3. **Thời hạn token:**
   - Token xác minh email hiện tại: **30 phút**.
   - Token thay đổi email: **15 phút**.
4. **Rate limit gửi email:** Cooldown **60 giây** và tối đa **5 lần/giờ** cho mỗi tài khoản trên từng luồng.
5. **Trạng thái `emailVerified` khi đổi email:** Sau khi xác minh token gửi tới `newEmail` thành công, đặt `user.emailVerified = true`.
6. **Thông báo bảo mật:** Sau khi đổi email thành công, gửi email cảnh báo bảo mật tới `oldEmail`.

---

## 2. Tổng quan kiến trúc & tái sử dụng hiện tại

### 2.1. Thành phần Backend hiện có
- **`User` (`users`):** Đã có `email`, `password_hash`, `status`, `email_verified` (`BOOLEAN NOT NULL DEFAULT FALSE`), `token_version` (`INT NOT NULL DEFAULT 0`), `deleted_at` và unique constraint `uk_users_email(email)`.
- **`UserController` (`/api/v1/users`) & `UserService`:** Hiện có `/me`, `/me/avatar`, `/me/password`; `UserResponse` đã trả `emailVerified`.
- **Bảo mật & JWT (`SecurityConfig`, `JwtAuthenticationFilter`, `CustomUserDetails`):** Kiểm tra `deletedAt == null`, `status == ACTIVE`, `status != LOCKED`, và `tokenVersion` trong JWT khớp DB trên từng request.
- **Hạ tầng Async Email (`AsyncConfig`, `mailTaskExecutor`):** Đã có `@EnableAsync` và `ThreadPoolTaskExecutor` (`core=2`, `max=4`, `queue=50`, prefix `mail-async-`, `AbortPolicy`, Spring lifecycle).

### 2.2. Nguyên tắc tái sử dụng
- Tái sử dụng trực tiếp bean `mailTaskExecutor`, `ObjectProvider<JavaMailSender>`, `TransactionSynchronizationManager.afterCommit()`, `UserRepository.lockByIdForUpdate()`, `PasswordEncoder` (`BCryptPasswordEncoder`).
- **Không** tạo `TaskExecutor` mới; **không** dùng chung bảng `password_reset_tokens` để tách biệt hoàn toàn nghiệp vụ và quyền sử dụng token.
- Tài khoản cũ chưa từng xác minh giữ nguyên `email_verified = FALSE` (không tự động đánh dấu `TRUE`).

---

## 3. Thiết kế Database (`V20__add_email_verification_and_change_tables.sql`)

Không thêm cột mới vào `users` (vì `email_verified` và `token_version` đã tồn tại). Tạo 2 bảng mới:

### 3.1. Bảng `email_verification_tokens`
```sql
CREATE TABLE email_verification_tokens (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    email       VARCHAR(255) NOT NULL,
    token_hash  CHAR(64)     NOT NULL,
    expires_at  DATETIME(3)  NOT NULL,
    used_at     DATETIME(3)  NULL,
    created_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

    CONSTRAINT uk_evt_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_evt_user FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX idx_evt_user_created (user_id, created_at),
    INDEX idx_evt_expires_at (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```
- Lưu snapshot `email` tại thời điểm phát hành: nếu user đổi email trước khi bấm link xác minh cũ, kiểm tra `token.email.equals(user.email)` sẽ tự động từ chối token cũ.

### 3.2. Bảng `email_change_requests`
```sql
CREATE TABLE email_change_requests (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    old_email     VARCHAR(255) NOT NULL,
    new_email     VARCHAR(255) NOT NULL,
    token_hash    CHAR(64)     NOT NULL,
    status        ENUM('PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED', 'FAILED') NOT NULL DEFAULT 'PENDING',
    expires_at    DATETIME(3)  NOT NULL,
    confirmed_at  DATETIME(3)  NULL,
    cancelled_at  DATETIME(3)  NULL,
    created_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

    CONSTRAINT uk_ecr_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_ecr_user FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX idx_ecr_user_status_created (user_id, status, created_at),
    INDEX idx_ecr_new_email_status (new_email, status),
    INDEX idx_ecr_expires_at (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```

---

## 4. Quy trình nghiệp vụ & Yêu cầu kỹ thuật chi tiết

### 4.1. Xác minh email hiện tại
1. Tại `/account`, `GET /api/v1/users/me/email-status` trả trạng thái `emailVerified` (`true`/`false`).
2. Khi `emailVerified == false`, user bấm `"Xác minh email"` -> `POST /api/v1/users/me/email-verification`:
   - Khóa `User` (`lockByIdForUpdate`), kiểm tra `ACTIVE` & `deletedAt == null`, kiểm tra chưa `emailVerified` (`409 EMAIL_ALREADY_VERIFIED`).
   - Kiểm tra cooldown `60s` và giới hạn `5` lần/giờ (`429 TOO_MANY_REQUESTS`).
   - Đánh dấu toàn bộ token `email_verification_tokens` chưa dùng trước đó của `user_id` là `used_at = now` (**chỉ token mới nhất còn hiệu lực**).
   - Sinh token `SecureRandom` 32 bytes (Base64URL không padding), lưu `SHA-256` hash (`expires_at = now + 30m`).
   - Đăng ký `TransactionSynchronization.afterCommit()` gọi `@Async("mailTaskExecutor")` gửi mail tới `user.email` chứa link `${frontendBaseUrl}/verify-email?token=<rawToken>`.
   - Nếu gửi mail async thất bại (`MessagingException | MailException | TaskRejectedException`), đánh dấu `used_at = now` theo đúng `tokenId` trong transaction `PROPAGATION_REQUIRES_NEW`.
3. User mở `/verify-email?token=...` (yêu cầu đăng nhập qua `ProtectedRoute`):
   - Frontend đọc `token` vào state cục bộ và xóa `token` khỏi thanh URL (`navigate('/verify-email', { replace: true })`), không lưu `localStorage`/`sessionStorage`, không log.
   - Gọi `POST /api/v1/users/me/email-verification/confirm` với `{ token }`.
   - Backend khóa `User` trước rồi khóa `EmailVerificationToken FOR UPDATE` (theo scalar `findUserIdByTokenHash`), kiểm tra `token.user_id == currentUser.id`, `token.email == user.email`, `used_at == null`, `expires_at > now`, `user` active -> set `user.emailVerified = true`, `token.usedAt = now`.

### 4.2. Thay đổi email qua xác minh email mới
1. User bấm `"Thay đổi email"` trên `/account`, nhập `newEmail` + `currentPassword` -> `POST /api/v1/users/me/email-change`:
   - **Khóa `User` ngay từ đầu (`lockByIdForUpdate`)** để ngăn hai request tạo nhiều bản ghi `PENDING` đồng thời cho cùng một tài khoản.
   - **Kiểm tra tài khoản có mật khẩu local:** xác minh `user.getPasswordHash() != null && !user.getPasswordHash().isBlank()` trước khi gọi `passwordEncoder.matches(currentPassword, user.getPasswordHash())` (nếu không có local password trả `400 LOCAL_PASSWORD_REQUIRED`; nếu sai mật khẩu trả `400 INVALID_CURRENT_PASSWORD`).
   - Chuẩn hóa `newEmail` (`trim().toLowerCase()`), kiểm tra `newEmail != user.email` (`400 EMAIL_UNCHANGED`), và kiểm tra `userRepository.existsByEmail(newEmail)` (`409 EMAIL_ALREADY_EXISTS`).
   - Kiểm tra cooldown `60s` và giới hạn `5` lần/giờ (`429 TOO_MANY_REQUESTS`).
   - Hủy các request `PENDING` cũ của user (`status = CANCELLED`, `cancelled_at = now`) -> **chỉ token mới nhất còn hiệu lực**.
   - Sinh token `SecureRandom` 32 bytes, lưu `SHA-256` hash vào `email_change_requests` (`status = PENDING`, `expires_at = now + 15m`).
   - Sau `afterCommit()`, gửi mail `@Async("mailTaskExecutor")` chứa link `${frontendBaseUrl}/confirm-email-change?token=<rawToken>` tới `newEmail`. Nếu gửi mail async thất bại -> đánh dấu `status = FAILED` cho đúng `requestId` trong `PROPAGATION_REQUIRES_NEW` (email chính thức của user hoàn toàn không bị ảnh hưởng).
2. **Trong thời gian chờ xác minh (`PENDING`):**
   - `user.email` vẫn là `oldEmail`; user vẫn đăng nhập bằng `oldEmail`.
   - `newEmail` chưa được gán vào `users`.
   - User có thể bấm `Gửi lại email` (`POST /api/v1/users/me/email-change/resend` — hủy token cũ/cấp token mới, áp dụng cooldown 60s & 5 lần/giờ) hoặc `Hủy yêu cầu` (`DELETE /api/v1/users/me/email-change`).
3. **Xác nhận đổi email (`POST /api/v1/users/me/email-change/confirm`):**
   - Yêu cầu user đăng nhập đúng tài khoản (`ProtectedRoute` -> đọc `token` -> xóa `token` khỏi URL bằng `replace: true`).
   - Backend dùng scalar lookup `findUserIdByTokenHash` -> khóa **`User` trước**, khóa **`EmailChangeRequest FOR UPDATE` sau** (tránh deadlock).
   - Kiểm tra `req.user_id == currentUser.id`, `req.status == PENDING`, `req.expires_at > now` (nếu hết hạn có thể cập nhật `EXPIRED` hoặc từ chối `400 INVALID_OR_EXPIRED_EMAIL_CHANGE_TOKEN`), `user` active.
   - **Kiểm tra race condition khi hai tài khoản cùng yêu cầu một `newEmail`:** kiểm tra lại `userRepository.existsByEmailAndIdNot(req.newEmail, user.id)` dưới lock + bắt `DataIntegrityViolationException` từ `uk_users_email` -> ném `409 EMAIL_ALREADY_EXISTS`.
   - Cập nhật trong cùng transaction:
     - `user.setEmail(req.getNewEmail())`
     - `user.setEmailVerified(Boolean.TRUE)`
     - `user.setTokenVersion(user.getTokenVersion() + 1)` *(Phương án A: vô hiệu hóa toàn bộ JWT cũ)*
     - `req.setStatus(EmailChangeStatus.CONFIRMED)`, `req.setConfirmedAt(now)`
     - Hủy mọi `EmailVerificationToken` cũ chưa dùng của `oldEmail` (`markAllUnusedAsUsedByUserId`).
   - **Gửi email cảnh báo bảo mật tới `oldEmail` sau commit (`afterCommit()`):**
     - Chạy bất đồng bộ `@Async("mailTaskExecutor")` trong khối `try/catch` riêng.
     - **Nếu gửi email thông báo tới `oldEmail` thất bại:** chỉ ghi log lỗi ở mức `ERROR` (không chứa token/mật khẩu), **tuyệt đối không rollback** giao dịch đổi email đã commit và không làm thất bại response xác nhận đã thành công.

---

## 5. Thiết kế API (`/api/v1/users/me`)

Tất cả endpoint đều yêu cầu xác thực (`hasAnyRole("CUSTOMER", "SELLER", "ADMIN")`, đã được bảo vệ qua `SecurityConfig` với `/api/v1/users/me/**` hoặc khai báo tường minh trong `SecurityConfig.java`):

1. `GET /api/v1/users/me/email-status` -> `ApiResponse<EmailStatusResponse>`
2. `POST /api/v1/users/me/email-verification` -> `ApiResponse<Void>` (200 OK; lỗi: `409 EMAIL_ALREADY_VERIFIED`, `429 TOO_MANY_REQUESTS`, `503 EMAIL_SERVICE_UNAVAILABLE`)
3. `POST /api/v1/users/me/email-verification/confirm` (`{ token }`) -> `ApiResponse<UserResponse>` (200 OK; lỗi: `400 INVALID_OR_EXPIRED_EMAIL_VERIFICATION_TOKEN`)
4. `POST /api/v1/users/me/email-change` (`{ newEmail, currentPassword }`) -> `ApiResponse<PendingEmailChangeResponse>` (200 OK; lỗi: `400 INVALID_CURRENT_PASSWORD`, `400 LOCAL_PASSWORD_REQUIRED`, `400 EMAIL_UNCHANGED`, `409 EMAIL_ALREADY_EXISTS`, `429 TOO_MANY_REQUESTS`, `503 EMAIL_SERVICE_UNAVAILABLE`)
5. `POST /api/v1/users/me/email-change/resend` -> `ApiResponse<PendingEmailChangeResponse>` (200 OK; lỗi: `404 NO_PENDING_EMAIL_CHANGE`, `429 TOO_MANY_REQUESTS`)
6. `POST /api/v1/users/me/email-change/confirm` (`{ token }`) -> `ApiResponse<Void>` (200 OK; frontend xóa phiên và yêu cầu đăng nhập lại bằng email mới)
7. `DELETE /api/v1/users/me/email-change` -> `ApiResponse<Void>`

---

## 6. Thiết kế Frontend (`/account`, `/verify-email`, `/confirm-email-change`)

- **`AccountPage.jsx`:**
  - Ô Email hiển thị badge `"Đã xác minh"` (`success`) hoặc `"Chưa xác minh"` (`warning`), nút `"Xác minh email"` (khi `!emailVerified`), nút `"Thay đổi email"`.
  - Khi có `pendingEmailChange`: hiển thị khối trạng thái chờ xác minh `newEmail` kèm nút `"Gửi lại email"` và `"Hủy yêu cầu"`.
  - `ChangeEmailDialog`: form `newEmail` + `currentPassword` (dùng `PasswordInput`, Zod + React Hook Form).
- **Trang xác nhận link:**
  - `/verify-email` (`VerifyEmailPage.jsx`) và `/confirm-email-change` (`ConfirmEmailChangePage.jsx`) đặt trong `<ProtectedRoute />`.
  - Đọc `token` từ `useSearchParams()`, xóa ngay khỏi URL bằng `navigate(..., { replace: true })`, giữ `token` trong state cục bộ (không lưu storage, không đưa vào React Query cache, không log).
  - `VerifyEmailPage`: thành công cập nhật `updateCurrentUser(res.data)` và cho nút quay về `/account`.
  - `ConfirmEmailChangePage`: thành công gọi `logout()` (xóa JWT cũ đã bị tăng `tokenVersion`), hiển thị thông báo đã đổi email thành công và nút chuyển sang `/login` để đăng nhập lại bằng email mới.

---

## 7. Kế hoạch chia task triển khai

- **`EMAIL-02`:** Migration `V20`, entities/repositories (`EmailVerificationToken`, `EmailChangeRequest`), `AccountEmailMailService`, `EmailVerificationService`, API `/email-status` & `/email-verification*`, Integration Tests.
- **`EMAIL-03`:** `EmailChangeService`, API `/email-change*`, bảo vệ khóa `User`, kiểm tra local password, xử lý race condition `uk_users_email`, tăng `tokenVersion`, gửi cảnh báo về `oldEmail` sau commit (tách lỗi độc lập), Integration Tests.
- **`EMAIL-04`:** Cập nhật `AccountPage.jsx`, `ChangeEmailDialog.jsx`, `VerifyEmailPage.jsx`, `ConfirmEmailChangePage.jsx`, `authApi.js`, `authSchemas.js`, `AppRouter.jsx`, chạy lint/build.
- **`EMAIL-05`:** Kiểm thử E2E & hoàn thiện tài liệu/Progress Log.

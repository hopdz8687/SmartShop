# FORGOT-PASSWORD-DESIGN – Thiết kế Quên Mật Khẩu qua Email Reset Link

> **Task:** `FORGOT-PASSWORD-01` (Audit & Design Only – Không sửa code nghiệp vụ)  
> **Ngày thực hiện:** 2026-12-06  
> **Trạng thái:** `DESIGN_COMPLETED – AWAITING OWNER REVIEW`

---

## 1. Hiện trạng kiến trúc xác thực

### Backend (`backend/`)
- **Framework & Dependencies (`backend/pom.xml`):** Spring Boot `4.1.3`, Java `21`, Spring Data JPA, Flyway (`flyway-mysql`), Spring Security, `jjwt` `0.12.6`, `spring-boot-starter-validation`. **Chưa có `spring-boot-starter-mail`.**
- **Auth Endpoints (`backend/src/main/java/com/smartshop/modules/auth/controller/AuthController.java`):**
  - `POST /api/v1/auth/register` (`permitAll`)
  - `POST /api/v1/auth/login` (`permitAll`)
  - `POST /api/v1/auth/logout` (`authenticated`)
- **Security (`backend/src/main/java/com/smartshop/security/SecurityConfig.java`):**
  - Stateless JWT (`SessionCreationPolicy.STATELESS`).
  - `PasswordEncoder` bean là `BCryptPasswordEncoder`.
  - Dòng 58 chỉ mới `.permitAll()` cho `POST /api/v1/auth/register` và `POST /api/v1/auth/login`.
- **User & JWT Invalidation (`User.java`, `JwtService.java`, `JwtAuthenticationFilter.java`):**
  - Bảng `users` (tới migration `V18__add_user_token_version.sql`) đã có `status` (`ACTIVE`, `INACTIVE`, `LOCKED`, `PENDING`), `deleted_at` và `token_version` (`INT NOT NULL DEFAULT 0`).
  - `JwtAuthenticationFilter` tải lại `CustomUserDetails` từ DB trên mỗi request, từ chối token nếu `deletedAt != null`, `status != ACTIVE`, `status == LOCKED`, hoặc `tokenVersion` trong JWT không khớp `user.tokenVersion` trong DB.
- **Configuration (`backend/src/main/resources/application.properties`):**
  - Hỗ trợ nạp `.env` qua `spring.config.import=optional:file:.env[.properties],optional:file:../.env[.properties]` và placeholder `${ENV_VAR:default}`.
  - Chưa có cấu hình `spring.mail.*` hay `app.frontend.base-url`.

### Frontend (`frontend/`)
- **Routing (`frontend/src/routes/AppRouter.jsx`):**
  - `/login` (`LoginPage`) và `/register` (`RegisterPage`) nằm trong `<PublicOnlyRoute />`.
- **Auth Feature (`frontend/src/features/auth/`):**
  - `api/authApi.js` gọi `apiClient` (`/api/v1`).
  - `schemas/authSchemas.js` dùng `zod` (mật khẩu `8–72` ký tự, không chỉ gồm khoảng trắng, `confirmPassword` khớp `newPassword`).
  - `pages/LoginPage.jsx` dùng `AuthLayout`, `react-hook-form`, `useMutation` (TanStack Query), hiển thị lỗi/thành công nhất quán.

---

## 2. Các file và thành phần sẽ cần thay đổi

### Backend
- **Cấu hình & Dependency:**
  - `backend/pom.xml`: thêm `org.springframework.boot:spring-boot-starter-mail`.
  - `backend/src/main/resources/application.properties`: thêm `spring.mail.*` và `app.auth.password-reset.*` (đọc từ biến môi trường, không hardcode secret).
- **Database Migration:**
  - Tạo mới `backend/src/main/resources/db/migration/V19__add_password_reset_tokens.sql`.
- **Module Auth (`com.smartshop.modules.auth`):**
  - Entity & Repository mới: `PasswordResetToken.java`, `PasswordResetTokenRepository.java`.
  - DTOs mới: `ForgotPasswordRequest.java`, `VerifyResetTokenResponse.java`, `ResetPasswordRequest.java`.
  - Service mới: `PasswordResetService.java`, `PasswordResetMailService.java` (gửi email bất đồng bộ/timeout an toàn qua `JavaMailSender`).
  - `AuthController.java`: bổ sung các endpoint quên/đặt lại mật khẩu.
- **Security:**
  - `SecurityConfig.java`: `.permitAll()` cho các endpoint `/api/v1/auth/forgot-password`, `/api/v1/auth/reset-password/verify`, `/api/v1/auth/reset-password`.

### Frontend
- `frontend/src/features/auth/api/authApi.js`: thêm `forgotPassword`, `verifyResetToken`, `resetPassword`.
- `frontend/src/features/auth/schemas/authSchemas.js`: thêm `forgotPasswordSchema`, `resetPasswordSchema`.
- Tạo mới `frontend/src/features/auth/pages/ForgotPasswordPage.jsx` và `ResetPasswordPage.jsx`.
- `frontend/src/features/auth/pages/LoginPage.jsx`: thêm liên kết `"Quên mật khẩu?"` trỏ tới `/forgot-password`.
- `frontend/src/routes/AppRouter.jsx`: đăng ký route `/forgot-password` và `/reset-password`.

---

## 3. Thiết kế API đề xuất

Tất cả endpoint dưới `/api/v1/auth`, công khai (`permitAll`):

1. **Yêu cầu gửi link đặt lại mật khẩu**
   - `POST /api/v1/auth/forgot-password`
   - Body: `{ "email": "user@example.com" }` (`@NotBlank`, `@Email`, `@Size(max = 255)`)
   - Response (`200 OK` – luôn trả thông điệp trung tính dù email có tồn tại, bị khóa hay đã xóa hay không):
     ```json
     {
       "success": true,
       "message": "Nếu email tồn tại trong hệ thống và đang hoạt động, liên kết đặt lại mật khẩu đã được gửi.",
       "data": null
     }
     ```
   - Lưu ý rate-limit: nếu vượt quá giới hạn theo IP (trả `429 TOO_MANY_REQUESTS`), hoặc theo email (cooldown 60s / tối đa 5 lần/giờ: âm thầm bỏ qua gửi mail và vẫn trả `200 OK` trung tính để không lộ trạng thái tài khoản, hoặc trả `429` đồng nhất theo IP).

2. **Kiểm tra token trước khi hiển thị form (tùy chọn nhưng khuyến nghị cho UX)**
   - `GET /api/v1/auth/reset-password/verify?token=...`
   - Response (`200 OK` nếu hợp lệ): `{ "success": true, "message": "Token is valid", "data": { "valid": true } }`
   - Nếu không hợp lệ / hết hạn / đã dùng / tài khoản bị khóa hoặc xóa -> trả `400 BAD_REQUEST` (`INVALID_OR_EXPIRED_RESET_TOKEN`) với thông báo chung, không nêu chi tiết lý do nội bộ.

3. **Đặt lại mật khẩu mới**
   - `POST /api/v1/auth/reset-password`
   - Body:
     ```json
     {
       "token": "<raw-token-from-url>",
       "newPassword": "NewPassword123!",
       "confirmPassword": "NewPassword123!"
     }
     ```
   - Validation: `token` (`@NotBlank`), `newPassword` (`@NotBlank`, `@Size(min = 8, max = 72)`), `confirmPassword` (`@NotBlank`), kiểm tra khớp `confirmPassword`.
   - Response (`200 OK`): `{ "success": true, "message": "Password has been reset successfully", "data": null }`.

---

## 4. Thiết kế bảng lưu reset token và Migration (`V19__add_password_reset_tokens.sql`)

```sql
CREATE TABLE password_reset_tokens (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    token_hash  CHAR(64)     NOT NULL,
    expires_at  DATETIME(3)  NOT NULL,
    used_at     DATETIME(3)  NULL,
    created_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

    CONSTRAINT uk_password_reset_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_password_reset_tokens_user FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX idx_prt_user_created (user_id, created_at),
    INDEX idx_prt_expires_at (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```
- **Lưu trữ an toàn:** Token gốc (`32 bytes` từ `SecureRandom`, encode Base64URL không padding -> 43 ký tự) **chỉ gửi qua email**, không bao giờ lưu DB và không bao giờ ghi log. DB chỉ lưu `SHA-256` hex (`CHAR(64)`).
- **Chính sách 1 token active:** Khi phát hành token mới cho `user_id`, vô hiệu hóa các token chưa dùng trước đó của user (`UPDATE password_reset_tokens SET used_at = :now WHERE user_id = :userId AND used_at IS NULL`).

---

## 5. Luồng gửi Email (Spring Boot Mail)

- **Thư viện:** `spring-boot-starter-mail` (`JavaMailSender` + `MimeMessageHelper` hỗ trợ HTML email gọn gàng + plain text fallback).
- **Cấu hình qua biến môi trường (`application.properties`):**
  ```properties
  spring.mail.host=${MAIL_HOST:}
  spring.mail.port=${MAIL_PORT:587}
  spring.mail.username=${MAIL_USERNAME:}
  spring.mail.password=${MAIL_PASSWORD:}
  spring.mail.properties.mail.smtp.auth=${MAIL_SMTP_AUTH:true}
  spring.mail.properties.mail.smtp.starttls.enable=${MAIL_SMTP_STARTTLS:true}
  spring.mail.properties.mail.smtp.connectiontimeout=${MAIL_CONNECTION_TIMEOUT_MS:5000}
  spring.mail.properties.mail.smtp.timeout=${MAIL_TIMEOUT_MS:5000}
  spring.mail.properties.mail.smtp.writetimeout=${MAIL_WRITE_TIMEOUT_MS:5000}

  app.auth.password-reset.enabled=${PASSWORD_RESET_MAIL_ENABLED:false}
  app.auth.password-reset.from=${MAIL_FROM:no-reply@smartshop.local}
  app.auth.password-reset.frontend-base-url=${APP_FRONTEND_BASE_URL:http://localhost:5173}
  app.auth.password-reset.expire-minutes=${PASSWORD_RESET_EXPIRE_MINUTES:15}
  app.auth.password-reset.cooldown-seconds=${PASSWORD_RESET_COOLDOWN_SECONDS:60}
  app.auth.password-reset.max-requests-per-hour=${PASSWORD_RESET_MAX_PER_HOUR:5}
  ```
- **Tạo URL reset:** `${app.auth.password-reset.frontend-base-url}/reset-password?token=<rawToken>`.
- **Gửi email & chống side-channel timing:** Nếu `app.auth.password-reset.enabled=false` (môi trường test/dev chưa cấu hình SMTP), dùng `JavaMailSender` mock trong test hoặc log mức DEBUG rằng mail bị bỏ qua (tuyệt đối không log `rawToken` trên production).

---

## 6. Luồng xác minh token và cập nhật mật khẩu

Trong `@Transactional`:
1. Nhận `rawToken`, tính `tokenHash = sha256Hex(rawToken)`.
2. Khóa bản ghi token (`SELECT * FROM password_reset_tokens WHERE token_hash = :hash FOR UPDATE`) để chống race condition (hai request dùng cùng 1 token đồng thời).
3. Kiểm tra:
   - Tồn tại bản ghi
   - `usedAt == null`
   - `expiresAt.isAfter(now)`
4. Khóa bản ghi `User` (`userRepository.lockByIdForUpdate(token.getUser().getId())`) và kiểm tra:
   - `user.getDeletedAt() == null`
   - `user.getStatus() == UserStatus.ACTIVE` (không cho tài khoản `LOCKED`, `INACTIVE`, `PENDING` hoặc đã xóa mềm đặt lại mật khẩu).
5. Nếu bất kỳ bước nào không đạt -> ném `BusinessException(HttpStatus.BAD_REQUEST, "INVALID_OR_EXPIRED_RESET_TOKEN", "Invalid or expired password reset token")`.
6. Kiểm tra `newPassword.equals(confirmPassword)`.
7. Cập nhật trong cùng transaction:
   - `user.setPasswordHash(passwordEncoder.encode(newPassword))`
   - `user.setTokenVersion(user.getTokenVersion() + 1)` (vô hiệu hóa toàn bộ JWT cũ ngay lập tức)
   - `token.setUsedAt(now)` (chỉ dùng 1 lần)
   - Đánh dấu mọi token chưa dùng khác của user là `usedAt = now`.

---

## 7. Thiết kế Frontend

- **Trang `ForgotPasswordPage.jsx` (`/forgot-password`):**
  - Bọc trong `AuthLayout`, dùng `react-hook-form` + `forgotPasswordSchema` (Zod).
  - Nhập email, gọi `POST /api/v1/auth/forgot-password`.
  - Sau khi gửi thành công, hiển thị thông báo trung tính + nút quay lại `/login`.
- **Trang `ResetPasswordPage.jsx` (`/reset-password?token=...`):**
  - Đọc `token` từ `useSearchParams()`.
  - Gọi `GET /api/v1/auth/reset-password/verify?token=...` khi mở trang: nếu thiếu token hoặc token hết hạn/đã dùng -> hiển thị thẻ thông báo lỗi kèm liên kết `"Yêu cầu liên kết mới"` (`/forgot-password`).
  - Nếu token hợp lệ -> hiển thị form `newPassword` và `confirmPassword` (nút hiện/ẩn mật khẩu, validation giống `changePasswordSchema`), gọi `POST /api/v1/auth/reset-password`.
  - Thành công -> hiển thị thông báo thành công và nút chuyển sang `/login`.
- **`LoginPage.jsx`:**
  - Thêm link `"Quên mật khẩu?"` ngay bên phải nhãn `"Mật khẩu"` (dòng ~155–160) trỏ tới `/forgot-password`.

---

## 8. Các trường hợp lỗi và biện pháp bảo mật

| Rủi ro / Tình huống | Biện pháp xử lý |
|---|---|
| **User enumeration** | `POST /forgot-password` luôn trả `200 OK` cùng 1 thông điệp bất kể email tồn tại, bị khóa hay đã xóa. |
| **Brute-force / Đoán token** | Token `32 bytes` `SecureRandom` (256-bit entropy), DB chỉ lưu `SHA-256` hash. |
| **Replay / Race condition dùng lại token** | Khóa `SELECT ... FOR UPDATE` trên `password_reset_tokens`, đánh dấu `used_at` trong cùng transaction với đổi mật khẩu. |
| **Spam gửi email** | Cooldown 60s/email + giới hạn tối đa 5 lần/giờ/email trong DB + rate limit theo IP ở tầng service/filter. |
| **Tài khoản bị khóa / xóa mềm đặt lại mật khẩu** | Kiểm tra `deletedAt == null && status == ACTIVE` cả lúc tạo token lẫn lúc submit `reset-password`. |
| **JWT cũ còn hiệu lực sau reset** | Tăng `user.tokenVersion` trong cùng transaction -> `JwtAuthenticationFilter` chặn mọi JWT cũ ngay lập tức. |
| **Lộ token/mật khẩu trong log** | Không log `rawToken`, `newPassword`, `MAIL_PASSWORD`. |

---

## 9. Kế hoạch triển khai chia thành các task nhỏ

1. **`FORGOT-PASSWORD-02` – Backend Core, Migration & Mail Integration:**
   - Thêm `spring-boot-starter-mail`, `application.properties`, `V19__add_password_reset_tokens.sql`, entity/repository/service/DTO/controller, `SecurityConfig`, và Integration Test (dùng mock `JavaMailSender` kiểm tra tạo token hash, expiry, single-use, concurrency/replay, cooldown, không lộ email, khóa/xóa mềm bị chặn, `tokenVersion` tăng).
2. **`FORGOT-PASSWORD-03` – Frontend Forgot & Reset Password Pages:**
   - Tạo `ForgotPasswordPage.jsx`, `ResetPasswordPage.jsx`, cập nhật `LoginPage.jsx`, `authApi.js`, `authSchemas.js`, `AppRouter.jsx`, chạy lint/build và kiểm thử luồng UI.

---

## 10. Những thông tin cần người dùng cung cấp trước khi chạy thật với Gmail SMTP

Để gửi email thật ở `FORGOT-PASSWORD-02` (qua `.env`, không commit vào Git):
1. `MAIL_HOST` (ví dụ `smtp.gmail.com`) và `MAIL_PORT` (`587`).
2. `MAIL_USERNAME` (địa chỉ Gmail dùng để gửi).
3. `MAIL_PASSWORD` (Google App Password 16 ký tự, không dùng mật khẩu tài khoản Google chính).
4. `MAIL_FROM` (địa chỉ hiển thị người gửi, thường trùng `MAIL_USERNAME`).
5. `APP_FRONTEND_BASE_URL` (ví dụ `http://localhost:5173` ở dev, hoặc domain frontend thực tế khi deploy/ngrok).
6. Xác nhận chính sách rate-limit mặc định (`60s` cooldown, tối đa `5` yêu cầu/giờ/email, token hết hạn `15` phút).

---

## 11. Trạng thái triển khai Backend (`FORGOT-PASSWORD-02` – Đã hoàn thành)

- **Migration:** `backend/src/main/resources/db/migration/V19__add_password_reset_tokens.sql`.
- **Thành phần đã triển khai:**
  - `PasswordResetProperties`, `PasswordResetToken`, `PasswordResetTokenRepository`.
  - `ForgotPasswordRequest`, `VerifyResetTokenResponse`, `ResetPasswordRequest`.
  - `PasswordResetMailService` (dùng `ObjectProvider<JavaMailSender>` để ứng dụng vẫn khởi động bình thường khi chưa cấu hình `MAIL_HOST`).
  - `PasswordResetService` (khóa `User` trước rồi mới khóa `PasswordResetToken FOR UPDATE` bằng scalar `findUserIdByTokenHash` để tránh stale Hibernate L1 cache và tránh deadlock).
  - `AuthController` (`POST /api/v1/auth/forgot-password`, `GET /api/v1/auth/reset-password/verify`, `POST /api/v1/auth/reset-password`) & `SecurityConfig` (`.permitAll()` cho đúng 3 endpoint này).
- **Biến môi trường cần cấu hình để gửi email thật:**
  - `PASSWORD_RESET_MAIL_ENABLED=true`
  - `MAIL_HOST` (vd: `smtp.gmail.com`), `MAIL_PORT` (`587`)
  - `MAIL_USERNAME`, `MAIL_PASSWORD` (App Password)
  - `MAIL_FROM`, `APP_FRONTEND_BASE_URL` (vd: `http://localhost:5173`)
- **Kiểm thử Backend (`PasswordResetIntegrationTest`):**
  - Chạy qua `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="PasswordResetIntegrationTest,AuthControllerIntegrationTest,AdminUserIntegrationTest,UserPasswordIntegrationTest"` (`Tests run: 21, Failures: 0, Errors: 0, Skipped: 0`).
- **Giới hạn hiện tại:** Gửi mail thật qua Gmail SMTP chưa chạy end-to-end (test dùng `@MockitoBean JavaMailSender`); IP rate limiter trong `PasswordResetService` là bộ đếm giới hạn dung lượng (bounded `LinkedHashMap` + `ReentrantLock`, mặc định `10.000` IP, chỉ dọn entry hết hạn và từ chối IP mới với `429` khi đầy thay vì đẩy entry đang hoạt động) hoạt động **per application instance** (không phải distributed rate limiter), và chỉ tin `X-Forwarded-For` khi `remoteAddr` thuộc `app.auth.password-reset.trusted-proxies`; Frontend `/forgot-password` và `/reset-password` thuộc `FORGOT-PASSWORD-03`.

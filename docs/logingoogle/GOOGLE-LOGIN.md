# TASK SHOP-AUTH-GOOGLE-01 – GOOGLE LOGIN (OAUTH 2.0 / OIDC)

## 1. Mục tiêu và phạm vi
- **Mục tiêu:** Bổ sung chức năng **Đăng nhập bằng Google** tại trang `/login` của SmartShop theo chuẩn OAuth 2.0 Authorization Code Flow + OpenID Connect (OIDC), cấp phiên đăng nhập JWT đồng nhất với hệ thống hiện tại.
- **Phạm vi:**
  - Backend: Cấu hình `GoogleOAuthProperties`, `GoogleOAuthClient` (trao đổi `code` lấy token và xác minh chữ ký RS256 của Google `id_token` qua JWKS), `GoogleAuthService`, endpoint `GET /api/v1/auth/google/url` và `POST /api/v1/auth/google/callback`, cập nhật `SecurityConfig` và migration `V23__add_google_sub_to_users.sql`.
  - Frontend: Nút `"Đăng nhập bằng Google"` tại `/login` (`LoginPage.jsx`), trang callback `/auth/google/callback` (`GoogleCallbackPage.jsx`), `authApi.js`, và route trong `AppRouter.jsx`.
  - Không thay đổi/phá vỡ đăng nhập email/mật khẩu, đăng ký, đăng xuất, quên mật khẩu, đổi email/mật khẩu hay phân quyền hiện tại.

## 2. Phân tích Authentication hiện tại
- **Cơ chế phiên:** Stateless JWT (`JwtService`, HMAC-SHA256, `tokenVersion` trên bảng `users` để vô hiệu hóa token cũ khi đổi mật khẩu/đổi email). Hiện tại MVP **chưa có refresh token**; phiên dùng `accessToken` (`Bearer`) trả về qua `AuthResponse` (`accessToken`, `tokenType`, `expiresIn`, `user`).
- **Xác thực truyền thống:** `AuthController` (`/api/v1/auth/login`, `/api/v1/auth/register`) → `AuthService` → `AuthenticationManager` → `CustomUserDetailsService` → `CustomUserDetails` (kiểm tra `deletedAt == null` và `status == UserStatus.ACTIVE`).
- **Frontend:** `LoginPage.jsx` gọi `authApi.login`, nhận `{ accessToken, user }`, gọi `setSession(accessToken, user)` từ `AuthContext` (`tokenStorage` + React Query cache `['auth', 'me', token]`), sau đó điều hướng về `redirectTarget` (mặc định `/account`).

## 3. Yêu cầu nghiệp vụ và bảo mật
- Client Secret chỉ lưu ở Backend qua biến môi trường (`GOOGLE_CLIENT_SECRET`), tuyệt đối không đưa xuống Frontend hay log/response.
- Không hardcode Client ID/Secret trong source code.
- Không tin `email`, `userId`, `role` do Frontend tự truyền; Backend tự trao đổi `code` với Google và tự xác minh `id_token` (`iss`, `aud`, `exp`, `nonce`, `sub`, `email`, `email_verified == true`) bằng khóa công khai JWKS của Google.
- Chống CSRF/Replay OAuth bằng `state` được ký HMAC-SHA256 có thời hạn ngắn (5 phút) kèm `nonce` ngẫu nhiên, đồng thời đối chiếu `state` ở `sessionStorage` phía Frontend.
- Tài khoản mới tạo từ Google chỉ được gán duy nhất role `CUSTOMER`.
- Nếu email đã tồn tại từ đăng ký truyền thống: chỉ liên kết `google_sub` (khi `google_sub` hiện tại đang rỗng) và đánh dấu `email_verified = true`, **không** ghi đè `passwordHash`, `fullName`, `username`, `phone`, `avatarUrl` hay `roles`. Nếu `google_sub` đã gắn với một Google `sub` khác → từ chối (`409 GOOGLE_ACCOUNT_MISMATCH`).
- Kiểm tra `deletedAt == null` và `status == UserStatus.ACTIVE` trước khi cấp JWT (`403 ACCOUNT_NOT_ACTIVE` nếu bị khóa/ngừng hoạt động).

## 4. Thiết kế kiến trúc và luồng Google OAuth
1. Người dùng nhấn **"Đăng nhập bằng Google"** tại `/login`.
2. Frontend gọi `GET /api/v1/auth/google/url` (lưu `redirectTarget` vào `sessionStorage` nếu có).
3. Backend tạo `nonce` ngẫu nhiên và `state` JWT ký bằng `JwtService` (`purpose = GOOGLE_OAUTH_STATE`, TTL 5 phút), trả về `{ authorizationUrl, state }`.
4. Frontend lưu `state` vào `sessionStorage` và chuyển hướng trình duyệt tới `authorizationUrl` của Google (`prompt=select_account`, `scope=openid email profile`).
5. Sau khi xác thực trên Google, Google chuyển hướng về `{APP_FRONTEND_BASE_URL}/auth/google/callback?code=...&state=...` (hoặc `?error=access_denied` nếu người dùng hủy).
6. `GoogleCallbackPage` kiểm tra `error` và đối chiếu `state` với `sessionStorage`, sau đó gọi `POST /api/v1/auth/google/callback` với `{ code, state }`.
7. Backend xác thực `state`, đổi `code` tại `https://oauth2.googleapis.com/token` (bằng `client_id`, `client_secret`, `redirect_uri`), xác minh chữ ký RS256 của `id_token` qua Google JWKS (`https://www.googleapis.com/oauth2/v3/certs`), kiểm tra `iss`, `aud`, `exp`, `nonce`, `email_verified == true`.
8. Backend tìm user theo `google_sub` → fallback `email`, liên kết hoặc tạo mới user `CUSTOMER`, kiểm tra trạng thái `ACTIVE`, cấp SmartShop JWT qua `AuthResponse`.
9. Frontend gọi `setSession(accessToken, user)` và điều hướng về `redirectTarget` (mặc định `/account`).

## 5. API, database và các thay đổi liên quan
- **Migration:** `backend/src/main/resources/db/migration/V23__add_google_sub_to_users.sql`
  - Thêm cột `google_sub VARCHAR(255) NULL` và `CONSTRAINT uk_users_google_sub UNIQUE (google_sub)` trên bảng `users`.
- **API mới (public trong `SecurityConfig`):**
  - `GET /api/v1/auth/google/url` → `ApiResponse<GoogleAuthUrlResponse>` (`authorizationUrl`, `state`)
  - `POST /api/v1/auth/google/callback` (`{ code, state }`) → `ApiResponse<AuthResponse>` (`accessToken`, `tokenType`, `expiresIn`, `user`)

## 6. Nhật ký triển khai theo từng giai đoạn
- **Giai đoạn 1 (Hoàn tất):** Khảo sát toàn bộ `AuthController`, `AuthService`, `SecurityConfig`, `JwtService`, `User`, `LoginPage.jsx`, `AuthContext`, `AppRouter.jsx` và `pom.xml`.
- **Giai đoạn 2 (Đang thực hiện):** Thiết kế kiến trúc, tạo tài liệu `GOOGLE-LOGIN.md`, chuẩn bị migration `V23`, triển khai Backend & Frontend.

## 7. Danh sách file đã thay đổi
*(Đang cập nhật sau khi hoàn tất code & test)*

## 8. Test case và kết quả kiểm thử
*(Đang cập nhật sau khi chạy test)*

## 9. Hướng dẫn cấu hình Google Cloud Console, biến môi trường và redirect URI
### Biến môi trường Backend (`.env` hoặc system env)
- `GOOGLE_OAUTH_ENABLED=true`
- `GOOGLE_CLIENT_ID=<your-google-client-id>`
- `GOOGLE_CLIENT_SECRET=<your-google-client-secret>`
- `GOOGLE_REDIRECT_URI=http://localhost:5173/auth/google/callback` (khớp chính xác với Authorized redirect URI trên Google Cloud Console)

### Thao tác trên Google Cloud Console
1. Truy cập Google Cloud Console → **APIs & Services** → **OAuth consent screen**: chọn **External**, điền App name (`SmartShop`), User support email, Developer contact email, thêm scope `openid`, `email`, `profile` (nếu đang ở chế độ Testing thì thêm email test vào Test users).
2. Vào **Credentials** → **Create Credentials** → **OAuth client ID** → chọn **Web application**.
3. Trong **Authorized JavaScript origins**: thêm `http://localhost:5173` (và domain production khi deploy).
4. Trong **Authorized redirect URIs**: thêm `http://localhost:5173/auth/google/callback` (và domain production `/auth/google/callback`).
5. Copy **Client ID** và **Client Secret** vào file `.env` ở backend (không commit `.env` lên Git), sau đó khởi động lại Backend.

## 10. Lỗi còn tồn tại và trạng thái hoàn thành
- Trạng thái: `In Progress`.

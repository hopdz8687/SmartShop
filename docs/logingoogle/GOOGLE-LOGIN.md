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
- Không tin `email`, `userId`, `role` do Frontend tự truyền; Backend tự trao đổi `code` với Google và tự xác minh `id_token` (bắt buộc thuật toán `RS256` qua Google JWKS, kiểm tra đầy đủ `iss`, `aud`, `azp` khi có nhiều audience hoặc khi `azp` hiện diện, `exp`, `nonce`, `sub`, `email`, `email_verified == true`).
- Chống CSRF/Replay OAuth bằng `state` được ký HMAC-SHA256 có thời hạn ngắn (5 phút) kèm `nonce` ngẫu nhiên, đồng thời đối chiếu `state` ở `sessionStorage` phía Frontend.
- **Quy tắc liên kết tài khoản thống nhất:**
  - **Email chưa tồn tại:** tạo tài khoản `CUSTOMER` mới (`roles = ["CUSTOMER"]`), `emailVerified = true` sau khi xác minh Google ID Token hợp lệ.
  - **Email đã tồn tại và `emailVerified == true`:** cho phép tự động liên kết `google_sub` nếu `google_sub` hiện tại đang rỗng.
  - **Email đã tồn tại nhưng `emailVerified != true`:** từ chối tự động liên kết, trả về `409 ACCOUNT_EMAIL_NOT_VERIFIED`; yêu cầu người dùng đăng nhập bằng mật khẩu và xác minh email trước khi liên kết Google.
  - **Xung đột `google_sub`:** nếu tài khoản đã gắn với một Google `sub` khác → từ chối (`409 GOOGLE_ACCOUNT_MISMATCH`).
  - **Bảo toàn thông tin:** không ghi đè `passwordHash`, `fullName`, `username`, `phone`, `avatarUrl` hoặc `roles` của tài khoản cũ; đăng nhập email/mật khẩu truyền thống vẫn hoạt động bình thường.
- Kiểm tra `deletedAt == null` và `status == UserStatus.ACTIVE` trước khi cấp JWT (`403 ACCOUNT_NOT_ACTIVE` nếu bị khóa/ngừng hoạt động).

## 4. Thiết kế kiến trúc và luồng Google OAuth
1. Người dùng nhấn **"Đăng nhập bằng Google"** tại `/login`.
2. Frontend gọi `GET /api/v1/auth/google/url` (lưu `redirectTarget` vào `sessionStorage` nếu có).
3. Backend tạo `nonce` ngẫu nhiên và `state` JWT ký bằng `JwtService` (`purpose = GOOGLE_OAUTH_STATE`, TTL 5 phút), trả về `{ authorizationUrl, state }`.
4. Frontend lưu `state` vào `sessionStorage` và chuyển hướng trình duyệt tới `authorizationUrl` của Google (`prompt=select_account`, `scope=openid email profile`).
5. Sau khi xác thực trên Google, Google chuyển hướng về `{APP_FRONTEND_BASE_URL}/auth/google/callback?code=...&state=...` (hoặc `?error=access_denied` nếu người dùng hủy).
6. `GoogleCallbackPage` kiểm tra `error` và đối chiếu `state` với `sessionStorage`, sau đó gọi `POST /api/v1/auth/google/callback` với `{ code, state }`.
7. Backend xác thực `state`, đổi `code` tại `https://oauth2.googleapis.com/token` (bằng `client_id`, `client_secret`, `redirect_uri`), xác minh chữ ký `RS256` của `id_token` qua Google JWKS (`https://www.googleapis.com/oauth2/v3/certs`), kiểm tra `iss`, `aud`, `azp`, `exp`, `nonce`, `sub`, `email`, `email_verified == true`.
8. Backend tìm user theo `google_sub` → fallback `email`: tạo mới `CUSTOMER` (`emailVerified = true`) nếu chưa có, hoặc liên kết `google_sub` nếu email đã tồn tại và `emailVerified == true` (từ chối `409 ACCOUNT_EMAIL_NOT_VERIFIED` nếu `emailVerified != true`, từ chối `409 GOOGLE_ACCOUNT_MISMATCH` nếu khác `sub`), kiểm tra `ACTIVE`, cấp SmartShop JWT qua `AuthResponse`.
9. Frontend gọi `setSession(accessToken, user)` và điều hướng về `redirectTarget` (mặc định `/account`).

## 5. API, database và các thay đổi liên quan
- **Migration:** `backend/src/main/resources/db/migration/V23__add_google_sub_to_users.sql`
  - Thêm cột `google_sub VARCHAR(255) NULL` và `CONSTRAINT uk_users_google_sub UNIQUE (google_sub)` trên bảng `users`.
- **API mới (public trong `SecurityConfig`):**
  - `GET /api/v1/auth/google/url` → `ApiResponse<GoogleAuthUrlResponse>` (`authorizationUrl`, `state`)
  - `POST /api/v1/auth/google/callback` (`{ code, state }`) → `ApiResponse<AuthResponse>` (`accessToken`, `tokenType`, `expiresIn`, `user`)

## 6. Nhật ký triển khai theo từng giai đoạn
- **Giai đoạn 1:** Khảo sát `AuthController`, `AuthService`, `SecurityConfig`, `JwtService`, `User`, `LoginPage.jsx`, `AuthContext`, `AppRouter.jsx` và `pom.xml`.
- **Giai đoạn 2:** Thiết kế OAuth 2.0 Authorization Code Flow + OIDC (`state` ký HMAC-SHA256 + `nonce` + xác minh RS256 `id_token` qua Google JWKS) và tạo tài liệu `GOOGLE-LOGIN.md`.
- **Giai đoạn 3:** Thêm Flyway migration `V23__add_google_sub_to_users.sql`, cập nhật `User`, `UserRepository`, `JwtService`, `SecurityConfig`, `application.properties`, tạo `GoogleOAuthProperties`, `GoogleOAuthClient`, `DefaultGoogleOAuthClient`, `GoogleAuthService` và mở 2 endpoint `/api/v1/auth/google/url`, `/api/v1/auth/google/callback`.
- **Giai đoạn 4:** Thêm nút `"Đăng nhập bằng Google"` trên `LoginPage.jsx`, tạo `GoogleCallbackPage.jsx` (`/auth/google/callback`), cập nhật `authApi.js` và `AppRouter.jsx`.
- **Giai đoạn 5:** Bổ sung `GoogleAuthIntegrationTest.java` và chạy kiểm thử Backend integration tests, Frontend lint (`oxlint`), Frontend build (`vite build`) và `git diff --check`.

## 7. Danh sách file đã thay đổi
- **Database Migration:**
  - `backend/src/main/resources/db/migration/V23__add_google_sub_to_users.sql`
- **Backend tạo mới:**
  - `backend/src/main/java/com/smartshop/modules/auth/config/GoogleOAuthProperties.java`
  - `backend/src/main/java/com/smartshop/modules/auth/dto/GoogleAuthUrlResponse.java`
  - `backend/src/main/java/com/smartshop/modules/auth/dto/GoogleCallbackRequest.java`
  - `backend/src/main/java/com/smartshop/modules/auth/dto/GoogleUserInfo.java`
  - `backend/src/main/java/com/smartshop/modules/auth/service/GoogleOAuthClient.java`
  - `backend/src/main/java/com/smartshop/modules/auth/service/DefaultGoogleOAuthClient.java`
  - `backend/src/main/java/com/smartshop/modules/auth/service/GoogleAuthService.java`
  - `backend/src/test/java/com/smartshop/modules/auth/GoogleAuthIntegrationTest.java`
  - `backend/src/test/java/com/smartshop/modules/auth/DefaultGoogleOAuthClientTest.java`
- **Backend chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/user/entity/User.java`
  - `backend/src/main/java/com/smartshop/modules/user/repository/UserRepository.java`
  - `backend/src/main/java/com/smartshop/security/JwtService.java`
  - `backend/src/main/java/com/smartshop/security/SecurityConfig.java`
  - `backend/src/main/java/com/smartshop/modules/auth/controller/AuthController.java`
  - `backend/src/main/resources/application.properties`
- **Frontend tạo mới / chỉnh sửa:**
  - `frontend/src/features/auth/pages/GoogleCallbackPage.jsx` (tạo mới)
  - `frontend/src/features/auth/api/authApi.js`
  - `frontend/src/features/auth/pages/LoginPage.jsx`
  - `frontend/src/routes/AppRouter.jsx`
- **Tài liệu:**
  - `docs/logingoogle/GOOGLE-LOGIN.md`
  - `docs/10-Progress-Log2.md`

## 8. Test case và kết quả kiểm thử
- **Backend integration tests (kết quả baseline của `SHOP-AUTH-GOOGLE-01` – `GoogleAuthIntegrationTest`, `AuthControllerIntegrationTest`, `PasswordResetIntegrationTest`; kết quả mới nhất `23 tests` được ghi tại Mục 11):**
  - Lệnh: `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=GoogleAuthIntegrationTest,AuthControllerIntegrationTest,PasswordResetIntegrationTest"`
  - Kết quả baseline (`SHOP-AUTH-GOOGLE-01`): **`Tests run: 16, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - Đã kiểm thử tự động (với `@MockitoBean GoogleOAuthClient`):
    - Tạo tài khoản `CUSTOMER` mới qua Google, cấp JWT hợp lệ dùng được trên `/api/v1/users/me` và `/api/v1/auth/logout`, đăng nhập lại bằng cùng `googleSub`.
    - Liên kết an toàn với tài khoản email/mật khẩu đã tồn tại và đã xác minh email (không ghi đè `passwordHash`, `fullName`, `roles`), đăng nhập email/mật khẩu truyền thống vẫn hoạt động.
    - Từ chối email Google chưa xác minh (`403 GOOGLE_EMAIL_NOT_VERIFIED`), từ chối liên kết tài khoản SmartShop chưa xác minh email (`409 ACCOUNT_EMAIL_NOT_VERIFIED`, bổ sung tại `SHOP-AUTH-GOOGLE-02` ở Mục 11), `state` sai/giả mạo (`401 GOOGLE_OAUTH_STATE_INVALID`), token/code sai (`401 GOOGLE_TOKEN_INVALID`), tài khoản bị khóa/xóa mềm (`403 ACCOUNT_NOT_ACTIVE`), và xung đột `googleSub` (`409 GOOGLE_ACCOUNT_MISMATCH`).
- **Frontend lint:** `npm.cmd --prefix frontend run lint` (`oxlint`) → exit code `0`, `0 errors`, `5 warnings` (cảnh báo pre-existing ngoài phạm vi).
- **Frontend build:** `npm.cmd --prefix frontend run build` (`vite build`) → exit code `0` (`2.58s`, 3403 modules).
- **Whitespace check:** `git diff --check` → exit code `0`.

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
- **Chưa kiểm thử live E2E với Google thật:** Phần code (Backend, Frontend, Migration `V23`, Unit/Integration tests) và tài liệu đã hoàn thành; tuy nhiên luồng E2E trực tiếp với Google Cloud Console thật trên trình duyệt vẫn chưa được kiểm thử (cần cấu hình `GOOGLE_OAUTH_ENABLED=true`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI` trên môi trường thật).
- **Trạng thái tổng thể:** Code và tài liệu đã hoàn thành (`SHOP-AUTH-GOOGLE-01` → `SHOP-AUTH-GOOGLE-04` – `Completed – Awaiting Review`); chờ kiểm thử live E2E với Google thật.


---

## 11. Gia cố bảo mật (SHOP-AUTH-GOOGLE-02)
- **Account Linking an toàn (`GoogleAuthService.java`):**
  - Chỉ cho phép tự động liên kết `googleSub` với tài khoản SmartShop hiện có nếu tài khoản đó đang `ACTIVE`, chưa soft-delete và **`emailVerified == true`**.
  - Nếu tài khoản SmartShop đã tồn tại cùng email nhưng **chưa xác minh email** (`emailVerified == false`), từ chối tự động liên kết bằng `409 CONFLICT` (`ACCOUNT_EMAIL_NOT_VERIFIED`), yêu cầu người dùng đăng nhập bằng email/mật khẩu và xác minh email trước để chống pre-hijacking.
  - Không ghi đè `passwordHash`, `fullName`, `username`, `phone`, `avatarUrl` hay `roles`; giữ nguyên kiểm tra `409 GOOGLE_ACCOUNT_MISMATCH` nếu đã gắn `googleSub` khác.
- **Xác minh Google ID Token chặt chẽ (`DefaultGoogleOAuthClient.java`):**
  - Bắt buộc header `alg` là `RS256` (từ chối `HS256`, `none`, thuật toán khác).
  - Xác minh chữ ký RS256 qua Google JWKS (`https://www.googleapis.com/oauth2/v3/certs`), kiểm tra `exp != null && exp > now`, `iss`, `aud`, **`azp`** (bắt buộc khớp `clientId` khi có nhiều `aud` hoặc khi `azp` hiện diện), `nonce`, `sub`, `email`, và không làm lộ `client_secret` hay raw `id_token` trong thông báo lỗi.
- **Kiểm thử bổ sung:**
  - `DefaultGoogleOAuthClientTest` (6 unit tests bằng `MockRestServiceServer` + cặp khóa RSA 2048): chữ ký RS256 hợp lệ (+ multi-audience `azp`), chữ ký giả mạo, sai thuật toán `HS256`, sai `iss`/`aud`/`azp`, hết hạn, sai `nonce`, thiếu `sub`/`email`, `email_verified=false`, `kid` lạ, và JWKS `503`.
  - `GoogleAuthIntegrationTest` (bổ sung test từ chối liên kết tài khoản chưa xác minh email `409 ACCOUNT_EMAIL_NOT_VERIFIED`, và giữ nguyên đăng nhập email/mật khẩu).
  - Kết quả chạy thực tế (`DefaultGoogleOAuthClientTest`, `GoogleAuthIntegrationTest`, `AuthControllerIntegrationTest`, `PasswordResetIntegrationTest`): **`Tests run: 23, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - Frontend `lint` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (pre-existing); Frontend `build`: exit code `0`; `git diff --check`: exit code `0`.
- **Trạng thái:** `SHOP-AUTH-GOOGLE-02 – Completed – Awaiting Review`.

# PROFILE-00 – PHÂN TÍCH VÀ THIẾT KẾ MODULE TRANG CÁ NHÂN (SOCIAL PROFILE)

> **Trạng thái:** `PROFILE-00 – Analysis & Design Completed – Awaiting Review`  
> **Ngày lập:** 2026-12-06  
> **Phạm vi:** Phân tích hiện trạng và thiết kế kiến trúc cho module Trang cá nhân mạng xã hội (Social Profile) của SmartShop. Không bao gồm triển khai code hay migration trong tài liệu này.

---

## 1. Tổng quan và yêu cầu nghiệp vụ

### 1.1. Mục tiêu
Xây dựng **Trang cá nhân thống nhất (Social Profile)** cho người dùng SmartShop theo phong cách **Instagram kết hợp TikTok**, đóng vai trò là không gian định danh xã hội công khai của người dùng trên nền tảng.

Trang cá nhân này **tách biệt rõ ràng** với:
- **Trang Tài khoản (`/account`)**: Nơi chủ tài khoản quản lý thông tin bảo mật và mua sắm cá nhân (email, xác minh/đổi email, mật khẩu, số điện thoại, truy cập nhanh Store/Seller).
- **Trang Gian hàng (`/stores/:id`)**: Không gian bán hàng công khai của Store (sản phẩm đang bán, đánh giá cửa hàng, theo dõi cửa hàng qua `store_followers`).

### 1.2. Nguyên tắc thiết kế bắt buộc
1. **Tận dụng tối đa module hiện có:**
   - Tab **Bài đăng** lấy dữ liệu trực tiếp từ module **Social Feed** (`social_posts`).
   - Tab **Video ngắn** lấy dữ liệu trực tiếp từ module **Video Reels** (`videos`).
   - Tái sử dụng **User**, **Media (`media_files` / `media_links`)**, **Chat (`conversations` 1-1)**, **Auth/Security**, và các UI components sẵn có.
2. **Không tạo hệ thống trùng lặp:** Không xây bảng bài viết thứ hai, không tạo hệ thống video thứ hai, không lặp lại API upload media hay hệ thống chat mới.
3. **Không đưa đánh giá sản phẩm (`reviews`) vào trang cá nhân.**
4. **Thống nhất điểm đến:** Mọi avatar/tên người dùng trên Social Feed, Video Reels, Bình luận, Tin nhắn (đối thoại cá nhân) và danh sách Followers/Following đều điều hướng về cùng một trang cá nhân.

### 1.3. Yêu cầu chức năng chính
- **Thông tin hồ sơ công khai:** Avatar, Tên hiển thị (`fullName`), `@username`, Bio, thống kê số lượng (`Bài đăng`, `Video`, `Người theo dõi`, `Đang theo dõi`), nút `Theo dõi` / `Đang theo dõi`, nút `Nhắn tin`, và nút `Chỉnh sửa hồ sơ` (chỉ chủ tài khoản).
- **Nội dung cá nhân (2 tab):**
  - **Tab Bài đăng:** Hiển thị bài đăng công khai của người dùng từ Social Feed, tái sử dụng `SocialPostCard` và toàn bộ tương tác (react, comment, share, report, edit/delete với chủ bài), hỗ trợ phân trang / infinite scroll.
  - **Tab Video ngắn:** Hiển thị video ngắn của người dùng từ Video Reels dưới dạng lưới dọc/ô vuông gọn kiểu TikTok/IG Reels, nhấn vào mở trang xem video chi tiết `/videos/:videoId`.
- **Theo dõi người dùng (User Follow):** Follow / Unfollow, xem danh sách Followers & Following, thống kê số lượng, cấm tự theo dõi chính mình, chống trùng lặp quan hệ, kiểm soát trạng thái tài khoản.

---

## 2. Phân tích source code hiện tại

### 2.1. Backend – User, Account & Security

| Thành phần | Đường dẫn thực tế | Hiện trạng đã xác minh |
|---|---|---|
| Entity `User` | `backend/src/main/java/com/smartshop/modules/user/entity/User.java` | Ánh xạ bảng `users`: `id`, `email`, `passwordHash`, `fullName` (150), `phone` (20), `avatarUrl` (1000), `status` (`UserStatus`: `ACTIVE`, `INACTIVE`, `LOCKED`, `PENDING`), `emailVerified`, `tokenVersion`, `createdAt`, `updatedAt`, `deletedAt`. **Chưa có `username`, `bio`, `coverUrl`.** |
| `UserRepository` | `backend/src/main/java/com/smartshop/modules/user/repository/UserRepository.java` | Có `findByEmail`, `existsByEmail`, `lockByIdForUpdate`, `searchActiveChatTargets(keyword, excludeUserId, pageable)`. |
| `UserController` | `backend/src/main/java/com/smartshop/modules/user/controller/UserController.java` | `@RequestMapping("/api/v1/users")`: chỉ có `/me` (`GET`, `PUT`), `/me/avatar` (`PUT`), `/me/password` (`PUT`). **Chưa có public profile endpoint.** |
| User DTOs | `backend/src/main/java/com/smartshop/modules/user/dto/` | `UserResponse` (`id, email, fullName, phone, avatarUrl, status, emailVerified, roles`), `UpdateProfileRequest` (`fullName, phone`), `UpdateAvatarRequest` (`mediaId`). |
| `SecurityConfig` | `backend/src/main/java/com/smartshop/security/SecurityConfig.java` | JWT stateless. Cho phép `permitAll()` với các GET công khai của `/stores/{id}`, `/products/**`, `/videos/feed`, `/videos/{videoId}`, `/social/feed`, `/social/posts/{postId}`, v.v. `/api/v1/users/me*` yêu cầu role `CUSTOMER`, `SELLER`, `ADMIN`. |

### 2.2. Backend – Social Feed (`com.smartshop.modules.social`)

| Thành phần | Đường dẫn thực tế | Hiện trạng đã xác minh |
|---|---|---|
| Schema DB | `backend/src/main/resources/db/migration/V14__add_social_feed.sql`, `V15__add_social_upgrade_foundation.sql` | Bảng `social_posts` (`author_user_id`, `content`, `status` `PUBLISHED`/`HIDDEN`/`DELETED`, `reaction_count`, `comment_count`, `share_count`, `deleted_at`, `created_at`) đã có index `idx_social_posts_author (author_user_id, status, created_at, id)`. |
| `SocialPostRepository` | `backend/src/main/java/com/smartshop/modules/social/repository/SocialPostRepository.java` | Đã có `findLatestFeed(SocialPostStatus status, Long authorUserId, Pageable pageable)` và `findRankedPostIds(..., authorUserId, ...)`. |
| `SocialPostController` | `backend/src/main/java/com/smartshop/modules/social/controller/SocialPostController.java` | Đã có `GET /api/v1/social/feed` (`permitAll()`, nhận `page`, `size`, `sort` = `RANKED`\|`LATEST`, `authorUserId`), `GET /api/v1/social/posts/me` (authenticated, trả `PUBLISHED` + `HIDDEN`), `GET /api/v1/social/posts/{postId}`. |
| `SocialAuthorSummary` | `backend/src/main/java/com/smartshop/modules/social/dto/SocialAuthorSummary.java` | Hiện chỉ có `id`, `fullName`, `avatarUrl` (**chưa có `username`**). |

### 2.3. Backend – Video Reels (`com.smartshop.modules.video`)

| Thành phần | Đường dẫn thực tế | Hiện trạng đã xác minh |
|---|---|---|
| Schema DB | `backend/src/main/resources/db/migration/V9__add_video_shopping.sql`, `V15__add_social_upgrade_foundation.sql` | Bảng `videos` (`id`, `user_id`, `product_id`, `caption`, `created_at`, `updated_at`) đã có index `idx_videos_user_created_id (user_id, created_at, id)`. **Không có cột `status`, `visibility` hay `deleted_at`** (chỉ hard delete). |
| `VideoRepository` | `backend/src/main/java/com/smartshop/modules/video/repository/VideoRepository.java` | Đã có sẵn `findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable)` với `@EntityGraph(attributePaths = {"user", "product", "product.store", "product.category"})`. |
| `VideoController` | `backend/src/main/java/com/smartshop/modules/video/controller/VideoController.java` | Có `GET /api/v1/videos/feed` (cursor-based, không lọc `userId`), `GET /api/v1/videos/{videoId}` (`permitAll()`), `GET /api/v1/users/me/videos` (authenticated, chỉ cho chính user đang đăng nhập). **Chưa có endpoint công khai lấy danh sách video theo `userId`.** |
| `VideoPublisherSummary` | `backend/src/main/java/com/smartshop/modules/video/dto/VideoPublisherSummary.java` | Hiện chỉ có `id`, `fullName`, `avatarUrl` (**chưa có `username`**). |

### 2.4. Backend – Media, Chat & Follow

- **Media (`MediaController.java`, `MediaEntityType.java`, `MediaLinkService.java`, `CloudflareR2StorageProvider.java`):**
  - Đã có `POST /api/v1/media/upload` với `purpose = USER_AVATAR` (`MediaVisibility.PUBLIC`).
  - `UserService.updateAvatar(userId, mediaId)` đã liên kết `MediaEntityType.USER` và lưu public URL vào `users.avatar_url`.
- **Chat (`ConversationController.java`, `ChatService.java`, `CreateConversationRequest.java`):**
  - `POST /api/v1/conversations` đã hỗ trợ đầy đủ **chat 1-1 giữa 2 người dùng (`USER <-> USER`)** qua `{ senderIdentityType: "USER", targetIdentityType: "USER", targetId: <targetUserId> }` (từ migration `V10__upgrade_chat_participant_identity.sql`).
  - Tự động khôi phục hội thoại nếu trước đó một bên từng soft-delete, và chặn tự nhắn tin với chính mình (`CANNOT_CHAT_SELF`).
- **Follow hiện có (`V17__add_store_followers.sql`):**
  - Mới chỉ có bảng `store_followers` (`store_id`, `user_id`) phục vụ Customer theo dõi Store. **Chưa có bảng `user_follows` giữa người dùng với người dùng.**

### 2.5. Frontend hiện tại

- **Routing (`frontend/src/routes/AppRouter.jsx`):** Chưa có route trang cá nhân (như `/users/:userId`).
- **Social Feed (`frontend/src/features/social/`):**
  - `SocialPostCard.jsx` + `SocialPostHeader.jsx` + `SocialReactionBar.jsx` + `SocialCommentsSection.jsx` + `SocialCommentNode.jsx` đã hoàn thiện đầy đủ luồng xem, react 6 biểu cảm, comment đa cấp, media comment, share và report.
  - Hiện tại `SocialPostHeader.jsx` đang điều hướng click tác giả về `/feed?authorUserId=...` (hoặc gọi `onAuthorClick` lọc tại chỗ trên `SocialFeedPage`), còn `SocialCommentNode.jsx` hiển thị tên/avatar tác giả dạng text tĩnh.
- **Video Reels (`frontend/src/features/video/`):**
  - `VideoFeedPage.jsx`, `VideoDetailPage.jsx`, `MyVideosPage.jsx`, `VideoPlayerStage.jsx`, `VideoCommentItem.jsx`.
  - Hiện tại `VideoPlayerStage.jsx` và `VideoCommentItem.jsx` hiển thị `publisher.fullName` / `author.fullName` và avatar dạng tĩnh, chưa có link tới trang cá nhân.
  - `MyVideosPage.jsx` đã có mẫu card lưới 3 cột dẫn vào `/videos/:videoId`.
- **Account (`frontend/src/features/auth/pages/AccountPage.jsx`) & Chat (`frontend/src/features/chat/`):**
  - `AccountPage.jsx` đã có `AvatarCropDialog` để crop và upload `USER_AVATAR`.
  - `StoreDetailPage.jsx` và `ProductDetailPage.jsx` đã có mẫu gọi `useOpenConversationMutation` rồi `navigate('/messages?conversationId=...')`.

---

## 3. Những module và API có thể tái sử dụng

| Hạng mục | Nguồn tái sử dụng | Cách sử dụng trong Social Profile |
|---|---|---|
| Feed bài đăng theo user | `GET /api/v1/social/feed?authorUserId={userId}&sort=LATEST&page={p}&size={s}` | Tải danh sách bài đăng công khai (`PUBLISHED`) cho **Tab Bài đăng**. Dùng `sort=LATEST` để không bị giới hạn cửa sổ 30 ngày của `RANKED`. |
| Tương tác bài đăng | `PUT/DELETE /api/v1/social/posts/{postId}/reaction`, comments APIs, `sharePost`, `createReport` | Tái sử dụng 100% qua `SocialPostCard` và các hook trong `useSocialFeed.js` / `useSocialComments.js`. |
| Upload & cập nhật Avatar | `POST /api/v1/media/upload` (`USER_AVATAR`) + `PUT /api/v1/users/me/avatar` | Tái sử dụng trong modal `Chỉnh sửa hồ sơ` cùng component `AvatarCropDialog`. |
| Nhắn tin 1-1 | `POST /api/v1/conversations` (`USER` -> `USER`) | Khi bấm nút `Nhắn tin` trên trang cá nhân người khác, mở/tạo hội thoại và chuyển sang `/messages?conversationId=...`. |
| Chi tiết Video Reels | `GET /api/v1/videos/{videoId}` + trang `/videos/:videoId` (`VideoDetailPage`) | Khi bấm vào thumbnail video ở **Tab Video ngắn**, điều hướng thẳng tới `/videos/:videoId`. |
| UI Components | `SocialPostCard`, `AvatarCropDialog`, `GuestLoginPromptDialog`, `AppShell`, `shadcn/ui` | Tái sử dụng trực tiếp, không viết lại logic card hay dialog đăng nhập khách. |

---

## 4. Những phần còn thiếu và cần mở rộng

### 4.1. Còn thiếu (Cần tạo mới)
1. **Database (Flyway `V22`):**
   - Cột `username` và `bio` trên bảng `users`.
   - Bảng `user_follows` lưu quan hệ theo dõi giữa 2 `users`.
2. **Backend:**
   - Public Profile API (`GET /api/v1/users/{userId}/profile`).
   - Public User Videos API (`GET /api/v1/users/{userId}/videos`) — tận dụng `VideoRepository.findByUserIdOrderByCreatedAtDescIdDesc` đã có sẵn.
   - Follow/Unfollow API (`POST`/`DELETE /api/v1/users/{userId}/follow`).
   - Danh sách Followers & Following (`GET /api/v1/users/{userId}/followers`, `GET /api/v1/users/{userId}/following`).
   - Rule `permitAll()` trong `SecurityConfig.java` cho các GET công khai mới.
3. **Frontend:**
   - Module `frontend/src/features/profile/` (`ProfilePage`, `ProfileHeader`, `ProfilePostsTab`, `ProfileVideosTab`, `EditProfileDialog`, `FollowListDialog`).
   - Route `/users/:userId` trong `AppRouter.jsx` (công khai cho cả guest và user đã đăng nhập).
   - Cập nhật liên kết điều hướng từ toàn hệ thống (Social Feed, Video Reels, Bình luận, Chat, Navbar/Account).

### 4.2. Đánh giá Ảnh bìa (Cover Image)
- **Đánh giá:** Theo yêu cầu thiết kế *"phong cách Instagram kết hợp TikTok"*, cả Instagram lẫn TikTok đều **không sử dụng ảnh bìa** trên trang cá nhân. Header tối giản (Avatar tròn + Tên hiển thị + `@username` + Bio ngắn + 4 chỉ số + cụm nút hành động) giúp giữ chiều cao header gọn gàng, đưa ngay 2 tab `Bài đăng` / `Video ngắn` lên màn hình đầu tiên (đặc biệt quan trọng trên Mobile).
- **Khuyến nghị:** **Không triển khai ảnh bìa trong phiên bản MVP** (dùng nền header sáng/gradient nhẹ đồng bộ SmartShop). Nếu Product Owner vẫn muốn có ảnh bìa, cần bổ sung thêm cột `users.cover_url`, `MediaPurpose.USER_COVER` và luồng crop ảnh bìa riêng.

### 4.3. Rủi ro và ảnh hưởng đến module hiện tại
1. **Xung đột route Spring MVC (`/api/v1/users/me` vs `/api/v1/users/{userId}`):**
   - Dùng suffix tường minh (`/api/v1/users/{userId}/profile`, `/api/v1/users/{userId}/videos`, `/api/v1/users/{userId}/follow`, `/api/v1/users/{userId}/followers`, `/api/v1/users/{userId}/following`) và ràng buộc regex `{userId:\d+}` nếu cần để không bao giờ va chạm với `/me`.
2. **Backfill `username` cho dữ liệu user hiện có:**
   - Bảng `users` đã có dữ liệu thật. Migration `V22` cần thêm `username` dạng `NULL` trước, backfill tự động (ví dụ `user_` + `id`), rồi mới `MODIFY NOT NULL` và tạo `UNIQUE KEY`.
3. **Thay đổi hành vi click tác giả trên `SocialFeedPage`:**
   - Hiện `SocialFeedPage` click tên/avatar tác giả sẽ lọc feed theo `?authorUserId=...`. Khi có trang cá nhân, cần thống nhất chuyển click tác giả sang `/users/:userId` (giữ hỗ trợ query param `?authorUserId=` ở API và feed nếu cần).
4. **Hồ sơ của tài khoản bị khóa/xóa:**
   - `videos` chưa có cột `status`/`deleted_at`. Vì vậy API Public Profile và Public Videos bắt buộc kiểm tra `user.status == ACTIVE && user.deletedAt == null` để không hiển thị hồ sơ hoặc video của tài khoản đã bị khóa/xóa mềm.

---

## 5. Thiết kế kiến trúc và Database

### 5.1. Kiến trúc Backend & Frontend
- **Backend (Modular Monolith):**
  - Mở rộng module `com.smartshop.modules.user` cho `username`, `bio` và Public Profile (hoặc đặt controller/service/repository của Follow vào `com.smartshop.modules.profile` nếu muốn tách riêng nghiệp vụ social profile — khuyến nghị tạo package `com.smartshop.modules.profile` cho `UserFollow`, `UserFollowRepository`, `ProfileService`, `ProfileController`, `UserFollowService` để giữ `UserController` tập trung vào tài khoản/bảo mật cá nhân, còn `VideoService` cung cấp method `getPublicUserVideos(userId, page, size, viewerUserId)`).
- **Frontend (`frontend/src/features/profile/`):**
  ```text
  frontend/src/features/profile/
  ├── api/
  │   └── profileApi.js
  ├── hooks/
  │   └── useProfile.js
  ├── schemas/
  │   └── profileSchemas.js
  ├── components/
  │   ├── ProfileHeader.jsx
  │   ├── ProfileStatsBar.jsx
  │   ├── ProfilePostsTab.jsx
  │   ├── ProfileVideosTab.jsx
  │   ├── EditProfileDialog.jsx
  │   └── FollowListDialog.jsx
  └── pages/
      └── ProfilePage.jsx
  ```

### 5.2. Thiết kế Database (Flyway `V22__add_user_social_profile_and_follows.sql`)

```sql
-- 1. Mở rộng bảng users cho thông tin Social Profile
ALTER TABLE users
    ADD COLUMN username VARCHAR(50) NULL AFTER full_name,
    ADD COLUMN bio VARCHAR(500) NULL AFTER avatar_url;

-- Backfill username duy nhất cho user hiện có (an toàn với dữ liệu cũ)
UPDATE users
SET username = CONCAT('user', id)
WHERE username IS NULL OR TRIM(username) = '';

ALTER TABLE users
    MODIFY COLUMN username VARCHAR(50) NOT NULL,
    ADD CONSTRAINT uk_users_username UNIQUE (username);

-- 2. Tạo bảng user_follows (quan hệ theo dõi giữa các user)
CREATE TABLE user_follows (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    follower_user_id BIGINT NOT NULL,
    following_user_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT uk_user_follows_pair UNIQUE (follower_user_id, following_user_id),
    CONSTRAINT fk_user_follows_follower FOREIGN KEY (follower_user_id) REFERENCES users(id),
    CONSTRAINT fk_user_follows_following FOREIGN KEY (following_user_id) REFERENCES users(id),
    INDEX idx_user_follows_following (following_user_id, created_at, id),
    INDEX idx_user_follows_follower (follower_user_id, created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```

**Lưu ý quy tắc dữ liệu:**
- Cấm tự theo dõi chính mình (`followerUserId.equals(followingUserId)`) được **enforce bắt buộc trong Service** (không phụ thuộc vào `CHECK` constraint giữa các phiên bản MariaDB).
- `username` chuẩn hóa lưu chữ thường (lowercase), chỉ gồm `a-z`, `0-9`, `.`, `_`, độ dài 3–30 ký tự.
- Để tránh trùng lặp ở các nơi khác, `UserResponse`, `SocialAuthorSummary`, `VideoPublisherSummary` bổ sung thêm field `username`.

---

## 6. Thiết kế API

| API | Trạng thái | Auth | Mục đích & Ghi chú |
|---|---|---|---|
| `GET /api/v1/users/{userId}/profile` | **Tạo mới** | `permitAll()` (đọc optional JWT) | Lấy hồ sơ công khai + thống kê + trạng thái `followingByMe`, `isOwnProfile`. |
| `PUT /api/v1/users/me` | **Mở rộng** | `CUSTOMER`, `SELLER`, `ADMIN` | Thêm optional `username`, `bio` vào `UpdateProfileRequest` (giữ tương thích ngược với `AccountPage`). |
| `GET /api/v1/social/feed?authorUserId={userId}&sort=LATEST` | **Đã tồn tại** | `permitAll()` | Tái sử dụng lấy danh sách bài đăng `PUBLISHED` cho Tab Bài đăng. |
| `GET /api/v1/users/{userId}/videos` | **Tạo mới** | `permitAll()` | Lấy danh sách video ngắn của `userId` (`Page<VideoResponse>`), tái sử dụng `VideoRepository.findByUserIdOrderByCreatedAtDescIdDesc`. |
| `POST /api/v1/users/{userId}/follow` | **Tạo mới** | `CUSTOMER`, `SELLER`, `ADMIN` | Follow user mục tiêu (idempotent, chặn self-follow). |
| `DELETE /api/v1/users/{userId}/follow` | **Tạo mới** | `CUSTOMER`, `SELLER`, `ADMIN` | Unfollow user mục tiêu (idempotent). |
| `GET /api/v1/users/{userId}/followers` | **Tạo mới** | `permitAll()` (đọc optional JWT) | Danh sách người theo dõi có phân trang + cờ `followingByMe`. |
| `GET /api/v1/users/{userId}/following` | **Tạo mới** | `permitAll()` (đọc optional JWT) | Danh sách người đang theo dõi có phân trang + cờ `followingByMe`. |
| `POST /api/v1/conversations` | **Đã tồn tại** | `CUSTOMER`, `SELLER`, `ADMIN` | Tái sử dụng mở chat 1-1 `USER <-> USER`. |

### Chi tiết cấu trúc Request / Response dự kiến

#### 1. `GET /api/v1/users/{userId}/profile` (Tạo mới)
- **Response `200 OK` (`ApiResponse<PublicUserProfileResponse>`):**
```json
{
  "success": true,
  "data": {
    "id": 12,
    "fullName": "Nguyễn Minh Anh",
    "username": "minhanh.style",
    "avatarUrl": "https://cdn.smartshop.vn/public/user-avatar/abc.jpg",
    "bio": "Review đồ công nghệ & lifestyle tối giản",
    "postCount": 24,
    "videoCount": 9,
    "followerCount": 1280,
    "followingCount": 86,
    "followingByMe": false,
    "isOwnProfile": false,
    "canMessage": true,
    "createdAt": "2026-08-15T10:20:30"
  }
}
```
- **Error:** `404 NOT_FOUND` nếu user không tồn tại, `status != ACTIVE`, hoặc `deletedAt != null`.

#### 2. `PUT /api/v1/users/me` (Mở rộng)
- **Request (`UpdateProfileRequest`):**
```json
{
  "fullName": "Nguyễn Minh Anh",
  "phone": "0901234567",
  "username": "minhanh.style",
  "bio": "Review đồ công nghệ & lifestyle tối giản"
}
```
- `username`: optional khi gọi từ `AccountPage` (chỉ cập nhật nếu được gửi lên khác null), validate regex `^[a-z0-9._]{3,30}$`, không bắt đầu/kết thúc bằng `.`, kiểm tra unique -> trả `409 CONFLICT` (`USERNAME_ALREADY_EXISTS`) nếu trùng.
- `bio`: optional, `@Size(max = 500)`.

#### 3. `GET /api/v1/users/{userId}/videos?page=0&size=12` (Tạo mới)
- **Lý do:** `GET /api/v1/users/me/videos` chỉ phục vụ user hiện tại; `GET /api/v1/videos/feed` là cursor feed toàn hệ thống. Tạo endpoint này tái sử dụng trực tiếp `VideoRepository.findByUserIdOrderByCreatedAtDescIdDesc` và `VideoResponse`.
- **Response `200 OK`:** `ApiResponse<Page<VideoResponse>>`.

#### 4. `POST /api/v1/users/{userId}/follow` & `DELETE /api/v1/users/{userId}/follow` (Tạo mới)
- **Validation:** Target user phải tồn tại, `ACTIVE`, `deletedAt == null`. Nếu `actorUserId.equals(userId)` -> `409 CONFLICT` (`CANNOT_FOLLOW_SELF`).
- **Idempotency:** Follow lại user đã follow hoặc unfollow user chưa follow đều trả `200 OK` với trạng thái mới nhất (không tạo dòng trùng nhờ `uk_user_follows_pair`).
- **Response `200 OK` (`ApiResponse<UserFollowStatusResponse>`):**
```json
{
  "success": true,
  "data": {
    "targetUserId": 12,
    "followingByMe": true,
    "followerCount": 1281
  }
}
```

#### 5. `GET /api/v1/users/{userId}/followers` & `/following?page=0&size=20` (Tạo mới)
- **Response `200 OK` (`ApiResponse<Page<FollowUserItemResponse>>`):**
```json
{
  "success": true,
  "data": {
    "content": [
      {
        "userId": 45,
        "fullName": "Trần Quốc Bảo",
        "username": "quocbao99",
        "avatarUrl": "https://...",
        "followingByMe": true,
        "isSelf": false
      }
    ],
    "totalElements": 1280,
    "totalPages": 64,
    "number": 0,
    "size": 20
  }
}
```

---

## 7. Thiết kế giao diện & Điều hướng toàn hệ thống

### 7.1. Bố cục Trang cá nhân (`/users/:userId`)

```text
+------------------------------------------------------------------+
| AppShell (Navbar SmartShop)                                      |
+------------------------------------------------------------------+
|  [Avatar 88-96px]   Tên hiển thị (fullName)                      |
|                     @username                                    |
|                     Bio ngắn (tối đa 2-3 dòng)                   |
|                                                                  |
|  [24 Bài đăng]  [9 Video]  [1.2K Người theo dõi]  [86 Đang theo dõi] |
|                                                                  |
|  Nếu là người khác: [ Theo dõi / Đang theo dõi ]  [ Nhắn tin ]   |
|  Nếu là chính mình: [ Chỉnh sửa hồ sơ ]                          |
+------------------------------------------------------------------+
|   [ Bài đăng (24) ]          |          [ Video ngắn (9) ]       |
+------------------------------+-----------------------------------+
|  Tab Bài đăng:               |  Tab Video ngắn:                  |
|  - Danh sách SocialPostCard  |  - Grid 3 cột (aspect-[9/16] hoặc |
|  - Đầy đủ react, comment,    |    aspect-[3/4], giống TikTok/IG) |
|    share, report, load more  |  - Overlay icon Play + likeCount  |
|                              |  - Click -> /videos/:videoId      |
+------------------------------------------------------------------+
```

- **Desktop:** Khung nội dung căn giữa `max-w-4xl mx-auto`; header thoáng theo phong cách Instagram; Tab Bài đăng hiển thị `max-w-2xl mx-auto` để đồng bộ tỷ lệ đọc với `SocialFeedPage`; Tab Video ngắn hiển thị lưới `grid-cols-3 md:grid-cols-4 gap-3`.
- **Mobile:** Header xếp dọc gọn gàng; 4 chỉ số thống kê dàn đều 4 cột ngang; Tab Video ngắn hiển thị lưới `grid-cols-3 gap-1.5` kiểu TikTok để xem được nhiều video ngay trên màn hình đầu.
- **Tương tác Khách (Guest):** Khách vẫn xem được trang cá nhân, Bài đăng, Video, Followers/Following. Khi bấm `Theo dõi`, `Nhắn tin` hoặc tương tác bài viết, mở `GuestLoginPromptDialog` mời đăng nhập.

### 7.2. Liên kết điều hướng toàn hệ thống (Unified Entry Points)

Tất cả các điểm chạm sau sẽ điều hướng thống nhất tới `/users/${userId}`:

| Khu vực | File hiện tại cần cập nhật | Hành vi đề xuất |
|---|---|---|
| Bài đăng Social Feed | `frontend/src/features/social/components/SocialPostHeader.jsx`, `SocialFeedPage.jsx` | Avatar & tên tác giả chuyển thành `<Link to={/users/${authorId}}>` dẫn tới trang cá nhân. |
| Bình luận Social Feed | `frontend/src/features/social/components/SocialCommentNode.jsx` | Avatar & tên tác giả bình luận bọc `<Link to={/users/${comment.author.id}}>`. |
| Video Reels | `frontend/src/features/video/components/VideoPlayerStage.jsx` | Avatar & tên `video.publisher` ở góc dưới trái bọc `<Link to={/users/${publisher.id}}>` (với `e.stopPropagation()` để không chạm sự kiện play/pause). |
| Bình luận Video Reels | `frontend/src/features/video/components/VideoCommentItem.jsx` | Avatar & tên tác giả bình luận bọc `<Link to={/users/${author.id}}>`. |
| Tin nhắn (`/messages`) | `frontend/src/features/chat/components/ChatThread.jsx` | Trên header khung chat, nếu đối phương là `USER` (không phải `STORE`), tên đối phương thành `<Link to={/users/${counterpartyUserId}}>`. *(Lưu ý: `ConversationParticipantDto` đã có `userId`!)* |
| Danh sách Follow | `FollowListDialog.jsx` (mới) | Click avatar/tên từng item đóng dialog và chuyển sang `/users/${item.userId}`. |
| Tài khoản / Navbar | `AccountPage.jsx` / `AppShell.jsx` | Thêm nút/link `"Xem trang cá nhân"` dẫn tới `/users/${user.id}` cho người dùng đã đăng nhập. |

---

## 8. Bảo mật, quyền riêng tư và tối ưu hiệu năng

### 8.1. Bảo mật & Quyền riêng tư
- **Không rò rỉ PII:** `PublicUserProfileResponse` và `FollowUserItemResponse` tuyệt đối **không** trả về `email`, `phone`, `passwordHash`, `tokenVersion`, `emailVerified` hay `roles` nội bộ.
- **Kiểm tra trạng thái tài khoản:** Các API `/profile`, `/videos`, `/follow`, `/followers`, `/following` đều kiểm tra `status == UserStatus.ACTIVE && deletedAt == null`. Tài khoản bị khóa/xóa trả `404`.
- **Chống lạm dụng & toàn vẹn dữ liệu:**
  - `POST/DELETE /follow` lấy `actorUserId` từ JWT `UserPrincipal`, không nhận từ request body.
  - Ngăn tự follow chính mình ở tầng Service.
  - `username` chuẩn hóa lowercase, trim, kiểm tra uniqueness trước khi lưu và bắt `DataIntegrityViolationException` để phòng race condition.
  - Chỉ chủ tài khoản mới gọi được `PUT /api/v1/users/me` và `PUT /api/v1/users/me/avatar`.

### 8.2. Tối ưu hiệu năng & Chống N+1
- **Phân trang:**
  - Bài đăng: `page` / `size` (mặc định `10`, tối đa `20`), tận dụng `idx_social_posts_author`.
  - Video: `page` / `size` (mặc định `12`, tối đa `24`), tận dụng `idx_videos_user_created_id` và `@EntityGraph` có sẵn trên `VideoRepository`.
  - Followers / Following: `page` / `size` (mặc định `20`, tối đa `50`), tận dụng `idx_user_follows_following` và `idx_user_follows_follower`.
- **Tránh N+1 khi map `followingByMe` trong danh sách Followers/Following:**
  - Lấy tập `targetIds` của trang hiện tại -> thực hiện **1 query duy nhất** `userFollowRepository.findFollowingUserIdsIn(viewerUserId, targetIds)` -> map sang `Set<Long>` trong bộ nhớ.
- **Thống kê số lượng trên Header:**
  - Dùng các query `COUNT` có index (`countByAuthorUserIdAndStatusAndDeletedAtIsNull`, `countByUserId`, `countByFollowingUserId`, `countByFollowerUserId`) thay vì load toàn bộ danh sách.

---

## 9. Kế hoạch triển khai từng task

| Task | Tên task | Phụ thuộc | Phạm vi chính |
|---|---|---|---|
| **PROFILE-01** | Backend & DB nền tảng Hồ sơ công khai | — | Migration `V22` (`username`, `bio`, `user_follows`), `PublicUserProfileResponse`, `GET /api/v1/users/{userId}/profile`, `SecurityConfig` `permitAll()`, page `/users/:userId` khung header cơ bản. |
| **PROFILE-02** | Chỉnh sửa hồ sơ cá nhân | PROFILE-01 | Mở rộng `UpdateProfileRequest` (`username`, `bio`) + validation/unique check; Frontend `EditProfileDialog` (tái sử dụng `AvatarCropDialog`). |
| **PROFILE-03** | Tích hợp Tab Bài đăng (Social Feed) | PROFILE-01 | Bổ sung `username` vào `SocialAuthorSummary`; Frontend `ProfilePostsTab` tái sử dụng `GET /api/v1/social/feed?authorUserId=...&sort=LATEST` và `SocialPostCard`. |
| **PROFILE-04** | Tích hợp Tab Video ngắn (Video Reels) | PROFILE-01 | Backend `GET /api/v1/users/{userId}/videos` + `username` trong `VideoPublisherSummary`; Frontend `ProfileVideosTab` lưới 3 cột dẫn sang `/videos/:videoId`. |
| **PROFILE-05** | Tính năng Follow / Unfollow User | PROFILE-01 | Backend `POST/DELETE /api/v1/users/{userId}/follow` (idempotent, chống self-follow); Frontend nút `Theo dõi / Đang theo dõi` + optimistic/invalidation + nút `Nhắn tin` (`USER <-> USER`). |
| **PROFILE-06** | Danh sách Followers & Following | PROFILE-05 | Backend `GET /api/v1/users/{userId}/followers` và `/following` (batch check `followingByMe`); Frontend `FollowListDialog`. |
| **PROFILE-07** | Điều hướng trang cá nhân toàn hệ thống | PROFILE-01, 03, 04 | Gắn `<Link to="/users/:userId">` trên `SocialPostHeader`, `SocialCommentNode`, `VideoPlayerStage`, `VideoCommentItem`, `ChatThread` (khi counterparty là `USER`), và `AccountPage`. |
| **PROFILE-08** | Kiểm thử tích hợp & hoàn thiện UI/UX | PROFILE-01..07 | Integration tests Backend (auth, privacy, self-follow, idempotency, username conflict, videos by user), Frontend lint/build và kiểm thử Responsive Desktop/Mobile. |

---

## 10. Các quyết định và vấn đề cần Product Owner xác nhận

1. **Quy tắc sinh `username` mặc định cho user cũ (và khi đăng ký mới):**
   - Đề xuất: Backfill user cũ thành `user<id>` (ví dụ `user15`), và với user đăng ký mới tự động sinh từ phần trước `@` của email (hoặc `user<id>`) nếu form đăng ký chưa bắt nhập `username`, sau đó user có thể tự đổi trong `Chỉnh sửa hồ sơ`. PO có đồng ý không?
2. **Ảnh bìa (Cover Image):**
   - Đề xuất **không làm ảnh bìa** trong MVP để giữ đúng tinh thần tối giản của Instagram/TikTok và ưu tiên hiển thị nội dung trên Mobile. PO xác nhận bỏ qua ảnh bìa hay muốn bổ sung?
3. **URL trang cá nhân trên Frontend:**
   - Đề xuất dùng `/users/:userId` (ổn định ngay cả khi user đổi `username`, khớp trực tiếp với `author.id` / `publisher.id` hiện có). Có cần hỗ trợ thêm alias `/@:username` ở giai đoạn sau không?
4. **Hành vi khi click tác giả trên `SocialFeedPage`:**
   - Khi bấm tên/avatar trên bảng tin `/feed`, nên **điều hướng thẳng sang trang cá nhân `/users/:userId`** (chuẩn Instagram/Facebook) thay vì lọc tại chỗ bằng `?authorUserId=...` như hiện nay. PO xác nhận chuyển sang điều hướng trang cá nhân?
5. **Quyền xem & nhắn tin giữa các role (`CUSTOMER`, `SELLER`, `ADMIN`):**
   - Khi vào trang cá nhân của một user đang có Store, nút `Nhắn tin` trên trang cá nhân sẽ mở chat cá nhân `USER <-> USER` (còn muốn chat với Store thì vào `/stores/:id`), và trang cá nhân của `ADMIN` có hiển thị công khai bình thường như user khác hay ẩn nút Follow/Nhắn tin?

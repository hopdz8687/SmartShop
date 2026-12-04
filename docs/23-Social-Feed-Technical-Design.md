# SOCIAL-01A – THIẾT KẾ KỸ THUẬT CHI TIẾT MODULE SOCIAL FEED

**Phiên bản:** 1.2 – Technical Design (Concurrency & Transaction Review SOCIAL-01C)  
**Ngày lập:** 04/12/2026  
**Căn cứ nghiệp vụ & phân tích:**
- [20-Social-Feed-Business-Design.md](file:///c:/Projects/SmartShop/docs/20-Social-Feed-Business-Design.md) (v1.1 – LOCKED)
- [21-Social-Feed-Technical-Analysis.md](file:///c:/Projects/SmartShop/docs/21-Social-Feed-Technical-Analysis.md) (v1.1)
- [22-Social-Feed-Design-Review.md](file:///c:/Projects/SmartShop/docs/22-Social-Feed-Design-Review.md) (v1.1)

**Trạng thái:** Tài liệu thiết kế kỹ thuật chi tiết đã hoàn thiện sau Review Concurrency & Transaction SOCIAL-01C (chưa chỉnh sửa source code hay tạo Flyway migration).

---

## 1. TỔNG QUAN KIẾN TRÚC VÀ QUYẾT ĐỊNH LOCKED

### 1.1. Quyết định nghiệp vụ LOCKED (bắt buộc tuân thủ)
1. **Danh tính**: Chỉ sử dụng danh tính cá nhân `USER`. Tài khoản có quyền `SELLER` đăng bài và tương tác bằng tài khoản `USER` của mình; không có danh tính `STORE`. `ADMIN` giữ quyền đăng bài thông báo chính thức và quyền kiểm duyệt.
2. **Quyền xem**: Công khai (`PUBLIC`), Guest được xem Feed, chi tiết bài viết, bình luận và sản phẩm gắn thẻ.
3. **Media**: Tối đa **5 tệp/bài viết**, tối đa **5 ảnh** và **1 video**, được kết hợp ảnh + video miễn tổng ≤ 5. Ảnh ≤ 5 MB, video ≤ 50 MB, **không giới hạn thời lượng video**.
4. **Sản phẩm**: Gắn tối đa **5 sản phẩm** công khai (`Public Catalog` eligible) trên 1 bài viết.
5. **Reaction**: 6 biểu cảm (`LIKE`, `LOVE`, `HAHA`, `WOW`, `SAD`, `ANGRY`); 1 user có tối đa 1 reaction trên 1 bài viết.
6. **Bình luận**: Nested comment tree **không giới hạn cấp độ**. Khi xóa hoặc ẩn bình luận cha bất kỳ, toàn bộ chuỗi phản hồi hậu duệ bên dưới cũng bị ẩn/xóa nhất quán và cập nhật `comment_count`.
7. **Share**: Chia sẻ nội bộ (copy link công khai); mỗi lần chia sẻ hợp lệ đều tăng `share_count`, kể cả cùng 1 user nhiều lần.
8. **Xóa bài viết**: Soft delete (`DELETED`) và detach/xóa media ngay cả khi đang có báo cáo `PENDING`; giữ lại dữ liệu báo cáo & lịch sử kiểm duyệt.
9. **Kiểm duyệt**: Post-moderation (hiển thị ngay sau khi đăng); user báo cáo vi phạm; ADMIN ẩn/khôi phục và ghi audit log.
10. **Feed**: Hỗ trợ 2 chế độ: `RANKED` (kết hợp độ mới & tương tác) và `LATEST` (mới nhất).
11. **Thông báo**: Ngoài phạm vi MVP.

### 1.2. Cấu trúc module Backend (`com.smartshop.modules.social`)
Tuân thủ Modular Monolith + Layered Architecture:
- `controller/`: `SocialPostController`, `SocialInteractionController`, `SocialModerationController`, `AdminSocialModerationController`.
- `service/`: `SocialPostService`, `SocialReactionService`, `SocialCommentService`, `SocialShareService`, `SocialModerationService`.
- `repository/`: `SocialPostRepository`, `SocialPostProductRepository`, `SocialPostReactionRepository`, `SocialCommentRepository`, `SocialPostShareRepository`, `SocialReportRepository`, `SocialModerationLogRepository`.
- `entity/`: 7 JPA entities tương ứng 7 bảng mới.
- `dto/`: Request/Response DTOs (dùng `Long` cho `BIGINT`, `BigDecimal` cho tiền, `EnumType.STRING`, trả về qua `ApiResponse<T>`).
- `config/`: `SocialFeedProperties` (`@ConfigurationProperties(prefix = "app.social.feed")`).

---

## 2. THIẾT KẾ DATABASE (MARIADB 10.4.32 / FLYWAY `V14__add_social_feed.sql`)

### 2.1. Bảng hiện có tái sử dụng
- `users` (`V1`): Tác giả bài viết/bình luận, người reaction, share, report, kiểm duyệt.
- `products`, `product_variants`, `product_images`, `categories`, `stores` (`V1`): Xác minh sản phẩm công khai và lấy giá thấp nhất/ảnh chính khi hydrate.
- `media_files`, `media_links`, `media_delete_outbox` (`V6`): Lưu trữ & dọn dẹp ảnh/video với `purpose = 'SOCIAL_POST'` và `entity_type = 'SOCIAL_POST'`.

### 2.2. Đặc tả 7 bảng mới

#### 1) `social_posts`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `author_user_id` | `BIGINT` | `NOT NULL`, FK → `users(id)` | Lấy từ `CustomUserDetails` |
| `content` | `TEXT` | `NULL` | Tối đa 5000 ký tự ở Service |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'PUBLISHED'` | `PUBLISHED`, `HIDDEN`, `DELETED` |
| `reaction_count` | `INT` | `NOT NULL DEFAULT 0` | Counter cache, ≥ 0 |
| `comment_count` | `INT` | `NOT NULL DEFAULT 0` | Tổng comment `VISIBLE` (gốc + hậu duệ), ≥ 0 |
| `share_count` | `INT` | `NOT NULL DEFAULT 0` | Tổng lượt share hợp lệ, ≥ 0 |
| `edited_at` | `DATETIME(3)` | `NULL` | Thời điểm tác giả sửa nội dung |
| `deleted_at` | `DATETIME(3)` | `NULL` | Thời điểm soft delete |
| `created_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3)` | |
| `updated_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)` | |

- **Indexes**:
  - `idx_social_posts_feed (status, created_at, id)`
  - `idx_social_posts_author (author_user_id, status, created_at, id)`
- **Constraints**: `chk_social_posts_counts CHECK (reaction_count >= 0 AND comment_count >= 0 AND share_count >= 0)`

#### 2) `social_post_products`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `post_id` | `BIGINT` | `NOT NULL`, FK → `social_posts(id)` | |
| `product_id` | `BIGINT` | `NOT NULL`, FK → `products(id)` | |
| `display_order` | `INT` | `NOT NULL DEFAULT 0` | `0..4` |
| `created_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3)` | |

- **Unique & Indexes**:
  - `uk_social_post_product (post_id, product_id)`
  - `idx_social_post_products_post_order (post_id, display_order, id)`
  - `idx_social_post_products_product (product_id)`
- **Quy tắc**: Tối đa 5 bản ghi/post (enforce tại `SocialPostService`). Không xóa bản ghi khi sản phẩm ngừng bán; xử lý hiển thị `available = false` lúc hydrate.

#### 3) `social_post_reactions`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `post_id` | `BIGINT` | `NOT NULL`, FK → `social_posts(id)` | |
| `user_id` | `BIGINT` | `NOT NULL`, FK → `users(id)` | |
| `reaction_type` | `VARCHAR(20)` | `NOT NULL` | `LIKE`, `LOVE`, `HAHA`, `WOW`, `SAD`, `ANGRY` |
| `created_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3)` | |
| `updated_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)` | |

- **Unique & Indexes**:
  - `uk_social_reaction_post_user (post_id, user_id)`
  - `idx_social_reaction_post_type (post_id, reaction_type)`
  - `idx_social_reaction_user (user_id)`

#### 4) `social_comments` (Nested Comment Tree không giới hạn cấp)
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `post_id` | `BIGINT` | `NOT NULL`, FK → `social_posts(id)` | |
| `root_comment_id` | `BIGINT` | `NULL`, FK → `social_comments(id)` | `NULL` nếu `depth = 0`; trỏ tới comment gốc nếu `depth >= 1` |
| `parent_comment_id` | `BIGINT` | `NULL`, FK → `social_comments(id)` | `NULL` nếu `depth = 0`; trỏ tới cha trực tiếp nếu `depth >= 1` |
| `depth` | `INT` | `NOT NULL DEFAULT 0` | `0` cho gốc; `parent.depth + 1` cho reply |
| `author_user_id` | `BIGINT` | `NOT NULL`, FK → `users(id)` | |
| `content` | `VARCHAR(2000)` | `NOT NULL` | |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'VISIBLE'` | `VISIBLE`, `HIDDEN`, `DELETED` |
| `hidden_by_log_id` | `BIGINT` | `NULL`, FK → `social_moderation_logs(id)` | ID bản ghi `social_moderation_logs` của lần `HIDE` đã làm ẩn node này (phân biệt ẩn trực tiếp vs ẩn dây chuyền theo batch) |
| `edited_at` | `DATETIME(3)` | `NULL` | |
| `deleted_at` | `DATETIME(3)` | `NULL` | |
| `created_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3)` | |
| `updated_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)` | |

- **Indexes**:
  - `idx_social_comments_roots (post_id, parent_comment_id, status, created_at, id)` (phân trang comment gốc)
  - `idx_social_comments_children (parent_comment_id, status, created_at, id)` (phân trang reply trực tiếp theo nhánh `commentId`, không N+1)
  - `idx_social_comments_tree (root_comment_id, status, depth, created_at, id)` (duyệt/ẩn/xóa hậu duệ theo `root_comment_id`)
  - `idx_social_comments_hidden_batch (hidden_by_log_id, status)` (khôi phục chính xác đúng batch `HIDE`)
  - `idx_social_comments_author (author_user_id)`
- **Constraints**: `chk_social_comments_depth CHECK (depth >= 0)`
- **Lưu ý thứ tự tạo bảng trong Flyway `V14`**: Tạo `social_moderation_logs` trước `social_comments` (hoặc thêm `fk_social_comments_hidden_log` sau khi tạo cả hai bảng) để tương thích MariaDB 10.4.32.
- **Quy tắc xóa/ẩn**:
  - Tác giả xóa (`DELETED`): chuyển `status = 'DELETED'`, `hidden_by_log_id = NULL`, `deleted_at = now` cho comment mục tiêu và toàn bộ hậu duệ đang `VISIBLE`; trừ tổng số node chuyển từ `VISIBLE` khỏi `social_posts.comment_count`.
  - ADMIN ẩn (`HIDE`) / khôi phục (`RESTORE`): sử dụng `hidden_by_log_id` theo quy trình chi tiết tại mục 4.4.2.

#### 5) `social_post_shares`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `post_id` | `BIGINT` | `NOT NULL`, FK → `social_posts(id)` | |
| `user_id` | `BIGINT` | `NOT NULL`, FK → `users(id)` | |
| `share_channel` | `VARCHAR(30)` | `NOT NULL DEFAULT 'INTERNAL_LINK'` | |
| `created_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3)` | |

- **Indexes**: `idx_social_shares_post_user_created (post_id, user_id, created_at)` (hỗ trợ thống kê & kiểm tra rate limit nếu cần).

#### 6) `social_reports`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `target_type` | `VARCHAR(20)` | `NOT NULL` | `POST`, `COMMENT` |
| `target_id` | `BIGINT` | `NOT NULL` | ID của `social_posts` hoặc `social_comments` |
| `reporter_user_id` | `BIGINT` | `NOT NULL`, FK → `users(id)` | |
| `reason_code` | `VARCHAR(40)` | `NOT NULL` | `SPAM`, `FALSE_ADVERTISING`, `SCAM`, `OFFENSIVE`, `IP_VIOLATION`, `OTHER` |
| `reason_detail` | `VARCHAR(1000)` | `NULL` | |
| `status` | `VARCHAR(30)` | `NOT NULL DEFAULT 'PENDING'` | `PENDING`, `RESOLVED_HIDDEN`, `DISMISSED` |
| `handled_by_user_id` | `BIGINT` | `NULL`, FK → `users(id)` | |
| `resolution_note` | `VARCHAR(1000)` | `NULL` | |
| `handled_at` | `DATETIME(3)` | `NULL` | |
| `created_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3)` | |
| `updated_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)` | |

- **Unique & Indexes**:
  - `uk_social_report_unique_reporter (target_type, target_id, reporter_user_id)`
  - `idx_social_reports_status_created (status, created_at)`
  - `idx_social_reports_target (target_type, target_id)`

#### 7) `social_moderation_logs`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `BIGINT` | `AUTO_INCREMENT PRIMARY KEY` | |
| `target_type` | `VARCHAR(20)` | `NOT NULL` | `POST`, `COMMENT` |
| `target_id` | `BIGINT` | `NOT NULL` | |
| `target_author_user_id` | `BIGINT` | `NOT NULL`, FK → `users(id)` | |
| `report_id` | `BIGINT` | `NULL`, FK → `social_reports(id) ON DELETE SET NULL` | |
| `actor_user_id` | `BIGINT` | `NOT NULL`, FK → `users(id)` | Admin thực hiện |
| `action` | `VARCHAR(40)` | `NOT NULL` | `HIDE`, `RESTORE`, `RESOLVE_REPORT_HIDE`, `DISMISS_REPORT` |
| `status_before` | `VARCHAR(20)` | `NOT NULL` | |
| `status_after` | `VARCHAR(20)` | `NOT NULL` | |
| `reason` | `VARCHAR(1000)` | `NULL` | |
| `created_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3)` | |

- **Indexes**:
  - `idx_social_mod_logs_target (target_type, target_id, created_at)`
  - `idx_social_mod_logs_actor (actor_user_id, created_at)`

---

## 3. THIẾT KẾ API CONTRACT

Tất cả endpoint trả về `ApiResponse<T>` (`success`, `message`, `errorCode`, `data`, `errors`). Mọi `authorUserId` lấy từ `@AuthenticationPrincipal CustomUserDetails`.

### 3.1. Phân quyền `SecurityConfig`
- `permitAll()`:
  - `GET /api/v1/social/feed`
  - `GET /api/v1/social/posts/{postId}` (lưu ý không trùng với `/posts/me` — đặt `/posts/me` riêng hoặc match rõ `authenticated()`)
  - `GET /api/v1/social/posts/{postId}/comments`
  - `GET /api/v1/social/comments/{commentId}/replies`
- `hasAnyRole("CUSTOMER", "SELLER", "ADMIN")`:
  - `GET /api/v1/social/posts/me`
  - `POST /api/v1/social/posts`, `PUT /api/v1/social/posts/{postId}`, `DELETE /api/v1/social/posts/{postId}`
  - `PUT /api/v1/social/posts/{postId}/reaction`, `DELETE /api/v1/social/posts/{postId}/reaction`
  - `POST /api/v1/social/posts/{postId}/comments`, `PUT /api/v1/social/comments/{commentId}`, `DELETE /api/v1/social/comments/{commentId}`
  - `POST /api/v1/social/posts/{postId}/shares`
  - `POST /api/v1/social/reports`
- `hasRole("ADMIN")`:
  - `/api/v1/admin/social/**`

### 3.2. Chi tiết Endpoints

#### A. Feed, Post CRUD & Post Detail
1. **`GET /api/v1/social/feed?page=0&size=10&sort=RANKED&authorUserId=`** (`permitAll`)
   - Query: `page >= 0` (default `0`), `size` `[1..20]` (default `10`), `sort` `RANKED | LATEST` (default `RANKED`), optional `authorUserId`.
   - Response `200`: `Page<SocialPostResponse>`:
     ```json
     {
       "id": 101,
       "content": "Áo mặc rất thoáng mát!",
       "status": "PUBLISHED",
       "author": { "id": 12, "fullName": "Nguyễn Văn A", "avatarUrl": "..." },
       "media": [
         { "mediaId": 55, "mediaType": "IMAGE", "mimeType": "image/jpeg", "url": "https://cdn.../public/social-post/...", "displayOrder": 0 }
       ],
       "products": [
         { "id": 88, "name": "Áo thun Cotton", "slug": "ao-thun-cotton", "minPrice": 159000, "primaryImageUrl": "...", "available": true }
       ],
       "reactionCount": 14,
       "reactionBreakdown": { "LIKE": 10, "LOVE": 4 },
       "myReaction": "LOVE",
       "commentCount": 5,
       "shareCount": 2,
       "editedAt": null,
       "createdAt": "2026-12-04T20:00:00"
     }
     ```
   - Errors: `400 INVALID_PAGE`, `400 INVALID_PAGE_SIZE`, `400 INVALID_FEED_SORT`.

2. **`GET /api/v1/social/posts/{postId}`** (`permitAll`)
   - Trả `SocialPostResponse` nếu `status == PUBLISHED`.
   - Errors: `404 POST_NOT_FOUND` (kể cả khi `HIDDEN` hoặc `DELETED`).

3. **`GET /api/v1/social/posts/me?page=0&size=10`** (`Authenticated`)
   - Trả các bài viết của `currentUserId` có `status != DELETED` (hiển thị cả bài `PUBLISHED` và `HIDDEN` để tác giả biết trạng thái kiểm duyệt).

4. **`POST /api/v1/social/posts`** (`Authenticated`) → `201 Created` *(Phân tách phạm vi: SOCIAL-01 text-only; SOCIAL-02 mở rộng `mediaIds`; SOCIAL-04 mở rộng `productIds`)*
   - Request (đầy đủ sau SOCIAL-04): `{ "content": "...", "mediaIds": [55, 56], "productIds": [88] }`.
     - Tại **SOCIAL-01**: chỉ nhận `{ "content": "..." }` (`content` bắt buộc khác rỗng, `<= 5000`); `media` trả `[]`, `products` trả `[]`.
     - Tại **SOCIAL-02**: mở rộng nhận `mediaIds` (cho phép media-only hoặc text + media; tối đa 5 `mediaIds`, ≤ 5 ảnh, ≤ 1 video).
     - Tại **SOCIAL-04**: mở rộng nhận `productIds` (tối đa 5 sản phẩm công khai).
   - Errors: `400 POST_EMPTY_CONTENT`, `400 POST_CONTENT_TOO_LONG`, `400 MEDIA_DUPLICATE_ID`, `400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED`, `403 ACCESS_DENIED`, `400 MEDIA_INVALID_STATUS` / `MEDIA_PURPOSE_ENTITY_MISMATCH`, `409 MEDIA_ALREADY_ATTACHED`, `400 DUPLICATE_PRODUCT_TAG`, `400 PRODUCT_TAG_LIMIT_EXCEEDED`, `404 PRODUCT_NOT_FOUND`.

5. **`PUT /api/v1/social/posts/{postId}`** (`Authenticated`, Author only) → `200 OK`
   - Tại **SOCIAL-01**: chỉ sửa `content` (`content` bắt buộc khác rỗng).
   - Tại **SOCIAL-02**: nhận `{ "content": "...", "mediaIds": [56, 57] }` và thực hiện thuật toán diff `mediaIds` (`toDetach` → `toKeep` reorder → `toAttach`).
   - Tại **SOCIAL-04**: mở rộng diff/replace `productIds`.
   - Kiểm tra `post.authorUserId.equals(actorUserId)` (`403 ACCESS_DENIED`), `status != DELETED` (`404 POST_NOT_FOUND`).

6. **`DELETE /api/v1/social/posts/{postId}`** (`Authenticated`, Author only) → `200 OK`
   - Tại **SOCIAL-01**: Soft delete `status = DELETED`, `deletedAt = now`.
   - Tại **SOCIAL-02**: Bổ sung detach & đưa toàn bộ media của bài vào `media_delete_outbox` (kể cả khi có report `PENDING`).
   - Errors: `404 POST_NOT_FOUND`, `403 ACCESS_DENIED`.

#### B. Reaction
7. **`PUT /api/v1/social/posts/{postId}/reaction`** (`Authenticated`) → `200 OK`
   - Request: `{ "reactionType": "LOVE" }`.
   - Response: `{ "postId": 101, "myReaction": "LOVE", "reactionCount": 15, "reactionBreakdown": { "LIKE": 10, "LOVE": 5 } }`.
   - Idempotent; từ chối `404 POST_NOT_FOUND` nếu bài không `PUBLISHED`.

8. **`DELETE /api/v1/social/posts/{postId}/reaction`** (`Authenticated`) → `200 OK`
   - Gỡ reaction của `currentUserId` (idempotent nếu chưa reaction), trả `SocialReactionSummaryResponse` với `myReaction: null`.

#### C. Nested Comments (Tải theo nhánh có giới hạn)
9. **`GET /api/v1/social/posts/{postId}/comments?page=0&size=10&replyLimit=2`** (`permitAll`) → `200 OK`
   - Phân trang **comment gốc** (`parent_comment_id IS NULL AND status = 'VISIBLE'`, sắp `created_at ASC, id ASC`, `size` bounded `[1..20]`, mặc định `10`).
   - `replyLimit`: số lượng reply trực tiếp (level 1) tải preview sẵn cho mỗi comment gốc (`0..5`, mặc định `2`), **không** tải toàn bộ cây hậu duệ khi mở bài viết.
   - Mỗi `SocialCommentNodeResponse` trả thêm `directReplyCount` (số con trực tiếp `VISIBLE`) và `hasMoreReplies` (`directReplyCount > replies.size()`):
     ```json
     {
       "id": 301,
       "postId": 101,
       "rootCommentId": null,
       "parentCommentId": null,
       "depth": 0,
       "content": "Áo đẹp quá",
       "author": { "id": 15, "fullName": "Trần B", "avatarUrl": "..." },
       "directReplyCount": 7,
       "hasMoreReplies": true,
       "editedAt": null,
       "createdAt": "2026-12-04T20:10:00",
       "replies": [
         {
           "id": 302,
           "postId": 101,
           "rootCommentId": 301,
           "parentCommentId": 301,
           "depth": 1,
           "content": "Shop giao nhanh lắm",
           "author": { "id": 18, "fullName": "Lê C", "avatarUrl": "..." },
           "directReplyCount": 3,
           "hasMoreReplies": true,
           "editedAt": null,
           "createdAt": "2026-12-04T20:12:00",
           "replies": []
         }
       ]
     }
     ```
   - `Page` wrapper cung cấp `totalElements` (tổng comment gốc `VISIBLE`), `totalPages`, `last` (`hasNext = !last`). Tổng số toàn bộ comment (gốc + mọi cấp) lấy từ `post.commentCount`.

10. **`GET /api/v1/social/comments/{commentId}/replies?page=0&size=10`** (`permitAll`) → `200 OK`
    - Tải phân trang **1 tầng con trực tiếp** (`WHERE parent_comment_id = :commentId AND status = 'VISIBLE' ORDER BY created_at ASC, id ASC`, `size` bounded `[1..20]`, mặc định `10`).
    - Dùng được cho **mọi cấp độ** (`commentId` có thể ở `depth = 0, 1, 2, ...`).
    - Trả `Page<SocialCommentNodeResponse>` (kèm `directReplyCount`, `hasMoreReplies = directReplyCount > 0`, `replies: []`, `last`/`totalElements`).
    - Frontend mở rộng từng nhánh khi người dùng bấm `"Xem N phản hồi"` (`page=0`) hoặc `"Xem thêm phản hồi"` (`page=1, 2...`), bỏ qua phần preview đã hiển thị bằng deduplicate theo `id`.
    - Errors: `404 COMMENT_NOT_FOUND` nếu `commentId` không tồn tại, không `VISIBLE`, hoặc bài viết cha không `PUBLISHED`.

11. **`POST /api/v1/social/posts/{postId}/comments`** (`Authenticated`) → `201 Created`
    - Request: `{ "content": "Cảm ơn bạn", "parentCommentId": 301 }` (`parentCommentId` optional).
    - Validation: `content` không blank, `<= 2000` (`400 COMMENT_EMPTY` / `400 COMMENT_TOO_LONG`); nếu có `parentCommentId`, phải thuộc cùng `postId` và đang `VISIBLE` (`404 COMMENT_NOT_FOUND`); bài viết phải `PUBLISHED` (`404 POST_NOT_FOUND`).

12. **`PUT /api/v1/social/comments/{commentId}`** (`Authenticated`, Author only) → `200 OK`
    - Request: `{ "content": "..." }`. Chỉ sửa khi `status == VISIBLE` và `authorUserId.equals(actorUserId)` (`403 ACCESS_DENIED`).

13. **`DELETE /api/v1/social/comments/{commentId}`** (`Authenticated`, Author only) → `200 OK`
    - Soft delete comment mục tiêu và **toàn bộ hậu duệ đang `VISIBLE`**; trừ đúng số node bị xóa khỏi `social_posts.comment_count`.

#### D. Share
14. **`POST /api/v1/social/posts/{postId}/shares`** (`Authenticated`) → `200 OK`
    - Request: `{ "channel": "INTERNAL_LINK" }` (optional).
    - Ghi 1 row vào `social_post_shares`, tăng `social_posts.share_count` lên 1, trả `{ "postId": 101, "shareCount": 3, "sharePath": "/feed/posts/101" }`.

#### E. Report & Admin Moderation
15. **`POST /api/v1/social/reports`** (`Authenticated`) → `201 Created`
    - Request: `{ "targetType": "POST", "targetId": 101, "reasonCode": "SPAM", "reasonDetail": "..." }`.
    - Lock target `FOR UPDATE`, kiểm tra target đang `PUBLISHED`/`VISIBLE` (`404`), không tự report chính mình (`400 CANNOT_REPORT_OWN_CONTENT`), chống trùng (`409 DUPLICATE_REPORT`).

16. **`GET /api/v1/admin/social/reports?status=PENDING&page=0&size=20`** (`ROLE_ADMIN`) → `200 OK`
17. **`POST /api/v1/admin/social/reports/{reportId}/handle`** (`ROLE_ADMIN`) → `200 OK`
    - Request: `{ "action": "RESOLVE_HIDE | DISMISS", "note": "..." }`.
    - Nếu `RESOLVE_HIDE`: ẩn target (nếu là `COMMENT`, ẩn cả chuỗi hậu duệ đang `VISIBLE` & trừ `comment_count`) + ghi `social_moderation_logs` + cập nhật report (có thể đánh dấu các report `PENDING` khác cùng target nếu cần, hoặc xử lý từng report).
18. **`POST /api/v1/admin/social/posts/{postId}/moderate`** (`ROLE_ADMIN`) → `200 OK`
    - Request: `{ "action": "HIDE | RESTORE", "reason": "..." }`. Không cho tác động bài `DELETED` (`409 POST_ALREADY_DELETED`). Ghi `social_moderation_logs`.
19. **`POST /api/v1/admin/social/comments/{commentId}/moderate`** (`ROLE_ADMIN`) → `200 OK`
    - Request: `{ "action": "HIDE | RESTORE", "reason": "..." }`. Khi `HIDE` trừ `comment_count` theo cả nhánh hậu duệ; khi `RESTORE` cộng lại các node vừa `RESTORE` (không khôi phục node đã bị tác giả `DELETED`). Ghi `social_moderation_logs`.
20. **`GET /api/v1/admin/social/moderation-logs?targetType=&targetId=&page=0&size=20`** (`ROLE_ADMIN`) → `200 OK`.

---

## 4. ĐẶC TẢ XỬ LÝ KỸ THUẬT CHI TIẾT

### 4.1. Chiến lược khóa thống nhất, Transaction Boundaries & Giới hạn hiệu năng

#### 4.1.1. Chiến lược Locking được chọn: `social_posts FOR UPDATE` làm khóa điều phối
- **Quyết định kỹ thuật**: Mọi thao tác ghi làm thay đổi cây comment hoặc counter trên bài viết (tạo comment gốc, tạo reply ở mọi cấp độ, `HIDE`, `RESTORE`, `DELETE`, `RESOLVE_REPORT_HIDE` cho comment, `PUT/DELETE` reaction, `POST` share) **bắt buộc khóa bản ghi `social_posts` trước** bằng `SELECT * FROM social_posts WHERE id = :postId FOR UPDATE`.
- **Thứ tự khóa chuẩn bắt buộc**:
  1. Khóa `social_posts` (`id = :postId FOR UPDATE`).
  2. Nếu thao tác liên quan nhiều bản ghi `social_comments` (ví dụ `parent` + `ancestors` hoặc `subtreeIds`), khóa các `social_comments` theo **thứ tự `id ASC` (`ORDER BY id ASC`)**.
  3. Nếu thao tác liên quan `media_files` (tạo/sửa/xóa bài), khóa `media_files` theo **thứ tự `id ASC`**.
- **Quy tắc sau khi lấy khóa**:
  - Luôn **đọc lại trạng thái thực tế** của `social_posts` và `social_comments` từ DB sau khi đã giữ khóa (không dùng dữ liệu đọc trước đó) rồi mới kiểm tra điều kiện nghiệp vụ.
  - Giữ toàn bộ khóa đến khi transaction `commit` hoặc `rollback`.
  - Không bắt `DataIntegrityViolationException` để nuốt lỗi trong cùng `@Transactional` (tránh Hibernate đánh dấu transaction `rollback-only`).
- **Lý do chọn chiến lược này**:
  - Nếu chỉ khóa dòng `parentComment` khi tạo reply mà không khóa `social_posts`, khi ADMIN `HIDE` một comment cha và thu thập danh sách hậu duệ, một request tạo reply ở tầng sâu bên dưới vẫn có thể chèn mới và tồn tại ở trạng thái `VISIBLE` bên dưới comment cha đã bị ẩn. Khóa điều phối `social_posts FOR UPDATE` tuần tự hóa toàn bộ thay đổi trên cây comment của bài viết đó, bảo đảm reply mới hoặc bị từ chối (`404`) hoặc nằm trọn trong tập bị `HIDE`.

#### 4.1.2. Đánh giá hiệu năng & Mức độ phù hợp với MVP
- **Tác động đồng thời**: Khóa `social_posts FOR UPDATE` tuần tự hóa các giao dịch ghi trên **cùng một bài viết** (các bài viết khác nhau không chặn nhau). Khi một bài viết có lượng tương tác/bình luận đồng thời rất cao, các request ghi trên bài viết đó sẽ phải chờ nhau theo hàng đợi lock của InnoDB, làm tăng thời gian phản hồi và có nguy cơ chạm ngưỡng `innodb_lock_wait_timeout` nếu tải đột biến.
- **Đánh đổi**: Đây là sự đánh đổi có chủ đích giữa **tính nhất quán dữ liệu tuyệt đối** (cây comment nhiều cấp không bị mồ côi/lọt reply khi `HIDE`/`DELETE`, `comment_count` khớp chính xác 100%) với **thông lượng ghi đồng thời trên một bài viết đơn lẻ**.
- **Phù hợp MVP**: Hoàn toàn phù hợp cho quy mô MVP của SmartShop (không cần thêm Redis distributed lock, queue bất đồng bộ hay thay đổi kiến trúc Modular Monolith hiện tại). Không đưa ra số liệu benchmark khi chưa chạy đo kiểm thực tế.

#### 4.1.3. Quy trình Transaction 8 bước cho các thao tác cây comment
Khi có lỗi validation, lỗi quyền hoặc exception SQL ở bất kỳ bước nào trước khi commit, Spring `@Transactional` sẽ **rollback toàn bộ** (trạng thái comment, `comment_count` và `social_moderation_logs` đều quay về nguyên trạng).

| Bước | Tạo Comment / Reply | ADMIN `HIDE` (hoặc `RESOLVE_REPORT_HIDE`) | ADMIN `RESTORE` | Author `DELETE` |
|---|---|---|---|---|
| **1. Bắt đầu TX** | `@Transactional` | `@Transactional` | `@Transactional` | `@Transactional` |
| **2. Thứ tự lấy khóa** | Lock `social_posts` `FOR UPDATE` → (nếu có `parentCommentId`) lock `parent` `FOR UPDATE` | Lock `social_posts` `FOR UPDATE` → lock `T` `FOR UPDATE` (nếu nhánh con, lock các node `VISIBLE` cùng `root_comment_id` theo `id ASC`) | Lock `social_posts` `FOR UPDATE` → lock các node cần kiểm tra/khôi phục theo `id ASC` (`T` + tổ tiên + các node cùng `hidden_by_log_id`) | Lock `social_posts` `FOR UPDATE` → lock `T` và nhánh hậu duệ cùng `root_comment_id` theo `id ASC` |
| **3. Kiểm tra trạng thái & quyền** | User `ACTIVE`; `post.status == PUBLISHED`; nếu reply thì `parent.postId == postId && parent.status == VISIBLE` | Actor có `ROLE_ADMIN`; `post.status != DELETED`; `T.status == VISIBLE` (nếu không → `409`) | Actor có `ROLE_ADMIN`; `post.status != DELETED`; `T.status == HIDDEN`; mọi tổ tiên của `T` đều `VISIBLE` (nếu không → `409 ANCESTOR_COMMENT_NOT_VISIBLE`) | `T.authorUserId == actorUserId` (`403` nếu khác); `post.status != DELETED`; `T.status != DELETED` (`404` nếu đã xóa) |
| **4. Truy vấn liên quan** | Tính `rootCommentId` & `depth = parent.depth + 1` | Thu thập `subtreeVisibleIds` từ `T` (bảo toàn node đã `DELETED`/`HIDDEN` trước đó) | Đọc `batchLogId = T.hiddenByLogId`; xác định các node `(id = T.id OR root_comment_id = effectiveRootId) AND status = 'HIDDEN' AND hidden_by_log_id = :batchLogId` | Thu thập `subtreeVisibleIds` và (nếu `T` đang `HIDDEN`) `subtreeHiddenIds` từ `T` |
| **5. Cập nhật trạng thái** | `INSERT` bản ghi `social_comments` (`status = 'VISIBLE'`) | Ghi `social_moderation_logs` lấy `logId` → `UPDATE` `subtreeVisibleIds` sang `status = 'HIDDEN', hidden_by_log_id = :logId` | `UPDATE` các node khớp `batchLogId` về `status = 'VISIBLE', hidden_by_log_id = NULL` (đếm `restoredCount`) | `UPDATE` `subtreeVisibleIds ∪ subtreeHiddenIds` sang `status = 'DELETED', hidden_by_log_id = NULL, deleted_at = now` |
| **6. Cập nhật `comment_count`** | `post.commentCount += 1` | `post.commentCount = max(0, post.commentCount - subtreeVisibleIds.size())` | `post.commentCount += restoredCount` | `post.commentCount = max(0, post.commentCount - subtreeVisibleIds.size())` (node vốn `HIDDEN` không trừ lại) |
| **7. Ghi Audit Log** | Không | Đã ghi ở bước 5 (kèm cập nhật `social_reports` nếu `RESOLVE_REPORT_HIDE`) | Ghi 1 row `RESTORE` vào `social_moderation_logs` | Không |
| **8. Commit / Rollback** | Commit (hoặc rollback toàn bộ nếu lỗi) | Commit (hoặc rollback toàn bộ nếu lỗi) | Commit (hoặc rollback toàn bộ nếu lỗi) | Commit (hoặc rollback toàn bộ nếu lỗi) |

#### 4.1.4. Phân tích Race Conditions & Deadlock

| Tình huống Race Condition | Nguy cơ nếu không kiểm soát | Cơ chế khóa & Transaction xử lý | Kết quả mong đợi | Khả năng Deadlock & Cách hạn chế |
|---|---|---|---|---|
| **1. Tạo reply đồng thời với `HIDE` cha** | Reply mới chèn ở trạng thái `VISIBLE` dưới cha đã `HIDDEN` | Cả 2 đều xin `social_posts FOR UPDATE` đầu tiên | Nếu `HIDE` chạy trước → `createComment` đọc lại `parent.status == HIDDEN` và trả `404`. Nếu `createComment` chạy trước → reply bị `HIDE` gom vào `subtreeVisibleIds` | Cùng lock 1 root coordinator `social_posts` trước → không tạo chu trình chờ trên cùng bài viết |
| **2. Tạo reply đồng thời với `DELETE` cha** | Reply mới chèn dưới cha đã `DELETED`, `comment_count` sai | Cả 2 đều xin `social_posts FOR UPDATE` đầu tiên | Nếu `DELETE` chạy trước → `createComment` trả `404`. Nếu `createComment` chạy trước → `DELETE` xóa cả reply mới, `comment_count` khớp | Tuần tự hóa tại `social_posts FOR UPDATE` |
| **3. Hai ADMIN cùng `HIDE` một comment** | Tạo 2 batch log trùng, trừ `comment_count` 2 lần | Admin 1 giữ `social_posts FOR UPDATE`, Admin 2 chờ | Admin 1 `HIDE` thành công (`-N`), Admin 2 đọc lại `T.status == HIDDEN` → từ chối `409`, không trừ thêm `comment_count` | Tuần tự hóa tại `social_posts FOR UPDATE` |
| **4. `HIDE` cha đồng thời với `HIDE` một hậu duệ** | Trừ trùng `comment_count` hoặc ghi đè `hidden_by_log_id` | Tuần tự hóa qua `social_posts FOR UPDATE` | Nếu con `HIDE` trước (`log1`), khi cha `HIDE` (`log2`) chỉ lấy `VISIBLE` nên con & nhánh của con giữ nguyên `log1`. Nếu cha `HIDE` trước, con đọc lại `status == HIDDEN` → `409` | Tuần tự hóa tại `social_posts FOR UPDATE` |
| **5. `RESTORE` cha đồng thời với `RESTORE` hậu duệ** | Cộng trùng `comment_count` hoặc khôi phục nhánh khi cha chưa `VISIBLE` | Tuần tự hóa qua `social_posts FOR UPDATE` | Nếu hậu duệ `RESTORE` trước khi cha đang `HIDDEN` → bị chặn `409 ANCESTOR_COMMENT_NOT_VISIBLE`. Nếu cha `RESTORE` trước cùng `batchLogId` → hậu duệ đã `VISIBLE` nên lần sau trả `409 COMMENT_NOT_HIDDEN` | Tuần tự hóa tại `social_posts FOR UPDATE` |
| **6. `RESTORE` đồng thời với `DELETE`** | Comment vừa bị xóa lại bị `RESTORE` thành `VISIBLE` | Tuần tự hóa qua `social_posts FOR UPDATE` | Nếu `DELETE` trước → `RESTORE` đọc `status == DELETED` → `409`. Nếu `RESTORE` trước → `DELETE` xóa sạch sau đó | Tuần tự hóa tại `social_posts FOR UPDATE` |
| **7. Hai request cùng cập nhật `comment_count`** | Lost update làm sai lệch `comment_count` | Mọi thay đổi `comment_count` đều nằm dưới `social_posts FOR UPDATE` | Cộng/trừ tuần tự chính xác tuyệt đối | Tuần tự hóa tại `social_posts FOR UPDATE` |
| **8. Hai thao tác khóa nhiều comment theo thứ tự khác nhau** | Chu trình lock AB-BA giữa 2 transaction gây deadlock | Mọi thao tác đều lock `social_posts` trước và khi lock nhiều `social_comments` phải sort `id ASC` (`ORDER BY id ASC`) | Tránh đảo thứ tự khóa giữa các transaction | **Không khẳng định tuyệt đối 0% deadlock** ở tầng DB nếu về sau phát sinh luồng mới khóa ngoài quy chuẩn hoặc lock chéo nhiều bài viết; hạn chế tối đa bằng quy tắc 1 coordinator lock + sort `id ASC` |

### 4.2. Diff `mediaIds` khi `PUT /api/v1/social/posts/{postId}`
1. Đọc danh sách `MediaLink` hiện tại của `(SOCIAL_POST, postId)`.
2. `toDetach` = `currentIds - requestedIds` → gọi `mediaLinkService.detachMedia(actorUserId, SOCIAL_POST, postId, toDetach)` **trước** để giải phóng slot và đẩy vào `media_delete_outbox`.
3. `toKeep` = `currentIds ∩ requestedIds` → cập nhật `displayOrder` theo index mới trong `requestedIds`.
4. `toAttach` = `requestedIds - currentIds` → gọi `mediaLinkService.attachMedia(actorUserId, SOCIAL_POST, postId, attachItems)` (kiểm tra ownership, `PENDING_ATTACH`, tổng ≤ 5, ảnh ≤ 5, video ≤ 1).

### 4.3. Mở rộng `MediaService` / `MediaLinkService`
- Thêm `SOCIAL_POST` vào `MediaPurpose` và `MediaEntityType`.
- `MediaValidationService`: `SOCIAL_POST` → `MediaVisibility.PUBLIC`, cho phép `IMAGE` (≤ 5 MB) và `VIDEO` (≤ 50 MB), không check duration.
- `MediaLinkService.validateEntityMediaLimits`: với `MediaEntityType.SOCIAL_POST`, kiểm tra tổng số link (`existing + incoming <= 5`), `IMAGE <= 5`, `VIDEO <= 1`.
- `MediaLinkService.lockAndAuthorizeTargetEntity`: thêm nhánh `SOCIAL_POST` lock `social_posts` và kiểm tra `post.getAuthorUser().getId().equals(actorUserId)`.

### 4.4. Nested Comment Tree, Tải theo nhánh & Cơ chế HIDE/RESTORE chính xác

#### 4.4.1. Tạo và tải theo nhánh có giới hạn (MariaDB 10.4.32, không N+1, không `WITH RECURSIVE`)
- **Tạo comment**: Thực hiện trong transaction đã lock `social_posts FOR UPDATE` (và lock `parent` `FOR UPDATE` nếu `parentCommentId != null`), kiểm tra `parent.post.id == postId && parent.status == VISIBLE`; gán `rootCommentId = (parent.rootCommentId != null ? parent.rootCommentId : parent.id)`, `depth = parent.depth + 1`.
- **Bảng đếm chính xác số lượng Query ở API Comment & Replies**:

| Trường hợp API | Thứ tự từng Query | Mục đích | Số Query tối đa |
|---|---|---|---|
| **1. `GET /posts/{postId}/comments` không có preview replies (`replyLimit = 0`)** | 1. `SELECT` trang comment gốc (`parent_comment_id IS NULL AND status = 'VISIBLE'`)<br>2. `SELECT COUNT(*)` tổng comment gốc cho `Page`<br>3. `SELECT parent_comment_id, COUNT(*) ... GROUP BY parent_comment_id` cho `rootIds` (nếu trang có ≥ 1 root)<br>4. `SELECT ... FROM users WHERE id IN (:userIds)` batch-load tác giả (nếu trang có ≥ 1 root) | Phân trang gốc + đếm `Page` + lấy `directReplyCount` + hydrate tác giả | **Tối đa 4 queries** *(2 queries nếu trang rỗng)* |
| **2. `GET /posts/{postId}/comments` có preview replies (`replyLimit > 0`)** | 1. `SELECT` trang comment gốc<br>2. `SELECT COUNT(*)` tổng comment gốc cho `Page`<br>3. `SELECT parent_comment_id, COUNT(*) ... GROUP BY parent_comment_id` cho `rootIds`<br>4. `SELECT` tối đa `replyLimit` con trực tiếp của mỗi `rootId` dùng `ROW_NUMBER() OVER (PARTITION BY parent_comment_id ORDER BY created_at ASC, id ASC)`<br>5. `SELECT parent_comment_id, COUNT(*) ... GROUP BY parent_comment_id` cho các preview reply IDs (nếu có ≥ 1 preview)<br>6. `SELECT ... FROM users WHERE id IN (:allAuthorIds)` batch-load tác giả cho cả root & preview replies | Phân trang gốc + đếm `Page` + `directReplyCount` của root + preview replies + `directReplyCount` của preview + hydrate tác giả | **Tối đa 6 queries** *(cố định, không tăng theo số reply)* |
| **3. `GET /comments/{commentId}/replies` (tải nhánh con)** | 1. `SELECT` comment `commentId` kèm `post` (kiểm tra `comment.status == VISIBLE` và `post.status == PUBLISHED`)<br>2. `SELECT` trang con trực tiếp (`WHERE parent_comment_id = :commentId AND status = 'VISIBLE'`)<br>3. `SELECT COUNT(*)` tổng con trực tiếp của `commentId` cho `Page`<br>4. `SELECT parent_comment_id, COUNT(*) ... GROUP BY parent_comment_id` cho `childIds` (nếu trang có ≥ 1 child)<br>5. `SELECT ... FROM users WHERE id IN (:childAuthorIds)` batch-load tác giả (nếu trang có ≥ 1 child) | Xác thực nhánh cha + phân trang 1 tầng con + đếm `Page` + `directReplyCount` của con + hydrate tác giả | **Tối đa 5 queries** *(cố định)* |

#### 4.4.2. Cơ chế HIDE / RESTORE theo `hidden_by_log_id` (Phân biệt ẩn trực tiếp, ẩn dây chuyền & đã xóa)
- **Lý do chọn `hidden_by_log_id` (FK → `social_moderation_logs.id`) trên `social_comments`**:
  - Gọn nhẹ hơn bảng trung gian `social_comment_hide_batches` nhưng vẫn giữ nguyên tính toàn vẹn: mỗi hành động `HIDE` hoặc `RESOLVE_REPORT_HIDE` tạo đúng 1 bản ghi `social_moderation_logs` (`logId`), và gắn `hidden_by_log_id = :logId` chỉ lên các node **đang `VISIBLE`** bị ẩn bởi hành động đó.
- **Quy trình `HIDE` trên comment `T`**:
  1. Lock `social_posts` `FOR UPDATE`, sau đó lock `T` `FOR UPDATE`. Nếu `T.status != VISIBLE`, từ chối (`409` nếu đã `HIDDEN`/`DELETED`).
  2. Thu thập tập `subtreeVisibleIds` bắt đầu từ `T`:
     - Nếu `T.parentCommentId == null`: lấy các ID có `(id = :T.id OR root_comment_id = :T.id) AND status = 'VISIBLE'`.
     - Nếu `T.parentCommentId != null`: tải các node `VISIBLE` có `root_comment_id = :T.rootCommentId`, duyệt BFS trong bộ nhớ từ `T.id` để lấy đúng nhánh con `VISIBLE`. (Các node vốn đã `DELETED` hoặc đã `HIDDEN` bởi lần moderation trước đó **không** nằm trong tập này nên `status` và `hidden_by_log_id` cũ của chúng được bảo toàn nguyên vẹn).
  3. Ghi 1 row vào `social_moderation_logs` (`action = HIDE | RESOLVE_REPORT_HIDE`, `status_before = 'VISIBLE'`, `status_after = 'HIDDEN'`) → lấy `logId`.
  4. Cập nhật hàng loạt các ID trong `subtreeVisibleIds`: `status = 'HIDDEN'`, `hidden_by_log_id = :logId`.
  5. Trừ `subtreeVisibleIds.size()` khỏi `social_posts.comment_count`.
- **Quy trình `RESTORE` trên comment `T`**:
  1. Lock `social_posts` `FOR UPDATE`, sau đó lock `T` `FOR UPDATE`. Nếu `T.status != HIDDEN` → `409 COMMENT_NOT_HIDDEN` (từ chối nếu đang `DELETED` hoặc đã `VISIBLE`).
  2. **Kiểm tra chuỗi tổ tiên**: Nếu `T.parentCommentId != null`, kiểm tra mọi tổ tiên từ `T.parentCommentId` lên tới `T.rootCommentId` đều phải đang `VISIBLE`. Nếu có tổ tiên đang `HIDDEN` hoặc `DELETED` → từ chối `409 ANCESTOR_COMMENT_NOT_VISIBLE` (tránh tạo nhánh con `VISIBLE` mồ côi dưới cha bị ẩn/xóa).
  3. Đọc `batchLogId = T.hiddenByLogId`.
  4. Cập nhật hàng loạt về `status = 'VISIBLE'`, `hidden_by_log_id = NULL` **chỉ** cho các node thỏa `(id = :T.id OR root_comment_id = :effectiveRootId) AND status = 'HIDDEN' AND hidden_by_log_id = :batchLogId`.
     - Comment từng bị tác giả `DELETED` (kể cả bị xóa sau khi bị ẩn, lúc đó `status = 'DELETED'`, `hidden_by_log_id = NULL`) **không bao giờ** bị khôi phục nhầm.
     - Comment nhánh con vốn bị ADMIN `HIDE` độc lập trước đó (`hidden_by_log_id = oldLogId != batchLogId`) **không** bị khôi phục nhầm.
  5. Cộng `restoredCount` vào `social_posts.comment_count` và ghi log `action = RESTORE` vào `social_moderation_logs`.
- **Xóa bởi tác giả (`DELETE`)**: Lock `social_posts` `FOR UPDATE`, thu thập `subtreeVisibleIds` tương tự bước 2 của `HIDE`, chuyển sang `status = 'DELETED'`, `hidden_by_log_id = NULL`, `deleted_at = now`, trừ `subtreeVisibleIds.size()` khỏi `comment_count`. (Nếu comment đang `HIDDEN` mà tác giả tự xóa: chỉ chuyển node đó và các con `HIDDEN` thành `DELETED`, `hidden_by_log_id = NULL`, không trừ thêm `comment_count` vì đã trừ lúc `HIDE`).

### 4.5. Feed Ranking & Tie-breaker
- Công thức trong SQL (cửa sổ 30 ngày gần nhất cho `RANKED`):
  $$\text{Score} = \frac{1 + w_r \cdot \text{reaction\_count} + w_c \cdot \text{comment\_count} + w_s \cdot \text{share\_count}}{(\max(0, \text{TIMESTAMPDIFF(SECOND, created\_at, NOW())} / 3600.0) + 2)^{\alpha}}$$
- Tham số cấu hình mặc định trong `SocialFeedProperties`: `w_r = 1.0`, `w_c = 2.0`, `w_s = 1.5`, `alpha = 1.5`, `rankedWindowDays = 30`.
- **Tie-breaker bắt buộc**: `ORDER BY score DESC, p.created_at DESC, p.id DESC`.
- **Hydration chống N+1**: 1 query lấy `postIds` theo trang + batch-load `users`, `MediaLink`, `social_post_products` (`minPrice` + `primaryImage`), `myReaction`, `reactionBreakdown`.

### 4.6. Rủi ro spam Share & Rate Limiting
- Vì mỗi lần `POST /posts/{postId}/shares` đều tăng `share_count` (kể cả cùng 1 user), có rủi ro spam tăng điểm Feed `RANKED`.
- **Vấn đề kỹ thuật còn mở (chưa chốt ngưỡng)**: Cần chủ dự án quyết định có áp dụng rate limiting (ở Backend filter/Bucket4j hay Nginx/API Gateway) và chốt ngưỡng cụ thể trước khi triển khai `SOCIAL-05`. Tài liệu này không tự chốt ngưỡng rate limiting.

---

## 5. LỘ TRÌNH PHÂN TÁCH PHẠM VI VÀ THIẾT KẾ KIỂM THỬ

### 5.1. Tách phạm vi triển khai `SOCIAL-01` và `SOCIAL-02`
- **Giai đoạn `SOCIAL-01 – Schema & Post Core`** *(Độc lập, không phụ thuộc Media Service)*:
  - Flyway `V14__add_social_feed.sql` (schema nền tảng Social Feed).
  - Entity, Repository, Service, Controller cho `SocialPost` (`SocialPostController`, `SocialPostService`, `SocialPostRepository`).
  - Tạo (`POST`), sửa (`PUT`), xóa mềm (`DELETE`) bài viết **text-only** (`content` bắt buộc khác rỗng).
  - Feed `LATEST` cơ bản (`GET /api/v1/social/feed?sort=LATEST`), `GET /api/v1/social/posts/{postId}`, `GET /api/v1/social/posts/me`.
  - Phân quyền `USER` (bao gồm Seller), `ADMIN`, và `Guest` (`permitAll()`).
  - **Không** sửa `MediaPurpose`, `MediaEntityType`, `MediaService`, `MediaLinkService` trong `SOCIAL-01`.
- **Giai đoạn `SOCIAL-02 – Media Integration`** *(Phụ thuộc `SOCIAL-01`)*:
  - Mở rộng `MediaPurpose.SOCIAL_POST` và `MediaEntityType.SOCIAL_POST` trong `MediaValidationService` & `MediaLinkService`.
  - Upload ảnh/video qua `POST /api/v1/media/upload?purpose=SOCIAL_POST` (ảnh ≤ 5 MB, video ≤ 50 MB, không giới hạn duration).
  - Nâng cấp `POST /social/posts` nhận `mediaIds` (cho phép media-only hoặc text + media) và `attachMedia(...)`.
  - Nâng cấp `PUT /social/posts/{postId}` xử lý `mediaIds` theo thuật toán diff (`toDetach` → `toKeep` reorder → `toAttach`).
  - Enforce tổng ≤ 5 tệp, tối đa 5 ảnh và 1 video.
  - Nâng cấp `DELETE /social/posts/{postId}` gọi `detachMedia(...)` (kể cả khi có report `PENDING`) để dọn qua `media_delete_outbox`.
  - Hydrate `media[]` trong `SocialPostResponse`.

### 5.2. Danh sách Test Cases quan trọng (Integration & Security Tests)

1. **Auth & RBAC**:
   - Guest xem được `/feed`, `/posts/{id}`, `/comments`, `/replies`; bị `401` khi tạo/sửa/xóa bài, reaction, comment, share, report.
   - Seller (có role `SELLER`) tạo/sửa/xóa bài & bình luận bình thường bằng tài khoản `USER` của mình.
   - ADMIN tạo bài thông báo, ẩn/khôi phục bài & comment người khác, nhưng bị `403` nếu gọi `PUT/DELETE /posts/{id}` hoặc `PUT/DELETE /comments/{id}` của tác giả khác.
2. **Post & Media Integration**:
   - Tạo bài text-only, media-only, kết hợp text + 4 ảnh + 1 video (tổng 5 tệp → PASS); thử 6 tệp hoặc 2 video → `400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED`.
   - Attach `mediaId` của user khác → `403 ACCESS_DENIED`; `mediaId` đã gắn vào entity khác → `409 MEDIA_ALREADY_ATTACHED`.
   - `PUT /posts/{id}` giữ 1 ảnh cũ, đổi thứ tự, gỡ 1 ảnh cũ (đẩy vào `media_delete_outbox`), thêm 1 ảnh mới → PASS.
   - `DELETE /posts/{id}` khi đang có `social_reports` `PENDING` → bài chuyển `DELETED`, media bị detach & đưa vào `media_delete_outbox`, bản ghi `social_reports` vẫn tồn tại.
3. **Product Tagging**:
   - Gắn 5 sản phẩm `ACTIVE` → PASS; gắn 6 sản phẩm → `400 PRODUCT_TAG_LIMIT_EXCEEDED`; gắn sản phẩm `INACTIVE`/deleted → `404 PRODUCT_NOT_FOUND`.
   - Khi sản phẩm bị ẩn sau khi đã gắn → bài viết vẫn hiển thị bình thường với `available = false`.
4. **Reaction & Concurrency**:
   - `PUT` tạo mới (`+1`), `PUT` cùng loại (idempotent `+0`), `PUT` đổi loại (`+0`), `DELETE` (`-1`), `DELETE` lặp lại (`+0`).
   - Test đồng thời 2 thread cùng `PUT /reaction` từ cùng 1 user → chỉ 1 row trong `social_post_reactions`, `reaction_count == 1`.
5. **Nested Comment Tree, Tải theo nhánh & HIDE/RESTORE**:
   - Tạo cây sâu 4 cấp (`depth = 0 -> 1 -> 2 -> 3`); `GET /posts/{id}/comments?replyLimit=2` chỉ tải trang gốc + tối đa 2 preview con trực tiếp với số query cố định (không N+1); `GET /comments/{id}/replies?page=0&size=10` phân trang chính xác nhánh con tại mọi độ sâu.
   - Xóa node cấp 1 (`depth = 1`) có 2 hậu duệ (`depth = 2, 3`) → cả 3 node chuyển `DELETED`, node `depth = 0` vẫn `VISIBLE`, `comment_count` giảm từ `4` xuống `1`.
   - **HIDE/RESTORE phức hợp**: Cây `C1 -> C2 -> (C3 đã DELETED bởi tác giả, C4 đã HIDDEN độc lập bởi Admin, C5 VISIBLE)`. Admin `HIDE C1` → `C1, C2, C5` chuyển `HIDDEN` với cùng `hidden_by_log_id`, `comment_count` giảm 3 (`C3`, `C4` giữ nguyên trạng thái & `hidden_by_log_id` cũ). Sau đó Admin `RESTORE C1` → chỉ `C1, C2, C5` trở lại `VISIBLE`, `comment_count` tăng 3; `C3` vẫn `DELETED`, `C4` vẫn `HIDDEN`. Thử `RESTORE C2` khi `C1` đang `HIDDEN` → bị chặn `409 ANCESTOR_COMMENT_NOT_VISIBLE`.
   - Không thể reply vào comment `DELETED` hoặc `HIDDEN` (`404`).
6. **Share, Report & Moderation**:
   - Cùng 1 user gọi `POST /shares` 2 lần → `share_count` tăng lên `2`.
   - Report trùng `(targetType, targetId, reporterUserId)` → `409 DUPLICATE_REPORT`; tự report bài mình → `400`.
   - Admin `HIDE` bài viết → mất khỏi `/feed` và `GET /posts/{id}` trả `404`; `RESTORE` → xuất hiện lại; kiểm tra `social_moderation_logs` ghi đủ `actor`, `statusBefore`, `statusAfter`, `reason`.
7. **Feed Ranking & Pagination**:
   - `LATEST` sắp đúng `created_at DESC, id DESC`.
   - `RANKED` đặt bài tương tác cao trong 30 ngày lên hợp lý, tie-breaker theo `created_at DESC, id DESC`, bài `HIDDEN`/`DELETED` không xuất hiện.

---

## 6. CÁC ĐỀ XUẤT KỸ THUẬT CHƯA CHỐT & RỦI RO CÒN MỞ

| Hạng mục | Đề xuất kỹ thuật | Trạng thái & Rủi ro còn mở |
|---|---|---|
| **Rate Limiting (đặc biệt `POST /shares`)** | Filter/Bucket4j theo `userId` hoặc tại Nginx/API Gateway (ngưỡng do chủ dự án chốt) | **Chưa chốt** — nếu không giới hạn, user/bot có thể spam `POST /shares` đẩy điểm `RANKED` |
| **Trọng số `RANKED` Feed** | `w_r=1.0`, `w_c=2.0`, `w_s=1.5`, `alpha=1.5`, cửa sổ `30` ngày qua `SocialFeedProperties` | **Chưa kiểm chứng thực tế** — cần tinh chỉnh sau khi có dữ liệu hành vi thật |
| **Offset Pagination trên `RANKED`** | Frontend deduplicate theo `post.id` khi nối trang | **Rủi ro nhẹ** — có thể lệch 1-2 item giữa các trang khi điểm thay đổi liên tục |
| **`PENDING_ATTACH` trên R2 Public Bucket** | Dùng `UUID v4` key + `MediaCleanupJob` dọn sau 24h | **Chấp nhận cho MVP** — URL công khai tồn tại tối đa 24h nếu user bỏ dở |

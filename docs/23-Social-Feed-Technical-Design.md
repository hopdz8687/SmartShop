# SOCIAL-01A – THIẾT KẾ KỸ THUẬT CHI TIẾT MODULE SOCIAL FEED

**Phiên bản:** 1.0 – Technical Design  
**Ngày lập:** 04/12/2026  
**Căn cứ nghiệp vụ & phân tích:**
- [20-Social-Feed-Business-Design.md](file:///c:/Projects/SmartShop/docs/20-Social-Feed-Business-Design.md) (v1.1 – LOCKED)
- [21-Social-Feed-Technical-Analysis.md](file:///c:/Projects/SmartShop/docs/21-Social-Feed-Technical-Analysis.md) (v1.1)
- [22-Social-Feed-Design-Review.md](file:///c:/Projects/SmartShop/docs/22-Social-Feed-Design-Review.md) (v1.1)

**Trạng thái:** Tài liệu thiết kế kỹ thuật chi tiết sẵn sàng cho triển khai `SOCIAL-01` → `SOCIAL-06` (chưa chỉnh sửa source code hay tạo Flyway migration).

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
| `edited_at` | `DATETIME(3)` | `NULL` | |
| `deleted_at` | `DATETIME(3)` | `NULL` | |
| `created_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3)` | |
| `updated_at` | `DATETIME(3)` | `NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)` | |

- **Indexes**:
  - `idx_social_comments_roots (post_id, parent_comment_id, status, created_at, id)`
  - `idx_social_comments_tree (root_comment_id, status, depth, created_at, id)`
  - `idx_social_comments_author (author_user_id)`
- **Constraints**: `chk_social_comments_depth CHECK (depth >= 0)`
- **Quy tắc xóa/ẩn**: Khi tác giả xóa (`DELETED`) hoặc ADMIN ẩn (`HIDDEN`) 1 comment, toàn bộ hậu duệ đang `VISIBLE` bên dưới cũng chuyển trạng thái tương ứng; `social_posts.comment_count` trừ đi tổng số node vừa chuyển khỏi `VISIBLE`.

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

4. **`POST /api/v1/social/posts`** (`Authenticated`) → `201 Created`
   - Request: `{ "content": "...", "mediaIds": [55, 56], "productIds": [88] }` (`mediaIds` & `productIds` optional, mặc định `[]`).
   - Validation:
     - Phải có `content` (sau `trim()`) khác rỗng **hoặc** `mediaIds` khác rỗng (`400 POST_EMPTY_CONTENT`).
     - `content.length() <= 5000` (`400 POST_CONTENT_TOO_LONG`).
     - `mediaIds` không trùng lặp (`400 MEDIA_DUPLICATE_ID`), tổng `<= 5`, ảnh `<= 5`, video `<= 1` (`400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED`).
     - `productIds` không trùng lặp (`400 DUPLICATE_PRODUCT_TAG`), tối đa `5` (`400 PRODUCT_TAG_LIMIT_EXCEEDED`).
   - Errors: `403 ACCESS_DENIED` (media của người khác), `400 MEDIA_INVALID_STATUS` / `MEDIA_PURPOSE_ENTITY_MISMATCH`, `409 MEDIA_ALREADY_ATTACHED`, `404 PRODUCT_NOT_FOUND` (sản phẩm không thuộc Public Catalog).

5. **`PUT /api/v1/social/posts/{postId}`** (`Authenticated`, Author only) → `200 OK`
   - Request: `{ "content": "...", "mediaIds": [56, 57], "productIds": [88, 90] }`.
   - Validation tương tự `POST`, kiểm tra `post.authorUserId.equals(actorUserId)` (`403 ACCESS_DENIED`), `status != DELETED` (`404 POST_NOT_FOUND`).
   - Thực hiện diff `mediaIds` và replace `productIds` trong cùng transaction.

6. **`DELETE /api/v1/social/posts/{postId}`** (`Authenticated`, Author only) → `200 OK`
   - Soft delete `status = DELETED`, `deletedAt = now`; detach & đưa toàn bộ media của bài vào `media_delete_outbox` (kể cả khi có report `PENDING`).
   - Errors: `404 POST_NOT_FOUND`, `403 ACCESS_DENIED`.

#### B. Reaction
7. **`PUT /api/v1/social/posts/{postId}/reaction`** (`Authenticated`) → `200 OK`
   - Request: `{ "reactionType": "LOVE" }`.
   - Response: `{ "postId": 101, "myReaction": "LOVE", "reactionCount": 15, "reactionBreakdown": { "LIKE": 10, "LOVE": 5 } }`.
   - Idempotent; từ chối `404 POST_NOT_FOUND` nếu bài không `PUBLISHED`.

8. **`DELETE /api/v1/social/posts/{postId}/reaction`** (`Authenticated`) → `200 OK`
   - Gỡ reaction của `currentUserId` (idempotent nếu chưa reaction), trả `SocialReactionSummaryResponse` với `myReaction: null`.

#### C. Nested Comments
9. **`GET /api/v1/social/posts/{postId}/comments?page=0&size=10`** (`permitAll`) → `200 OK`
   - Phân trang theo comment gốc (`parent_comment_id IS NULL AND status = 'VISIBLE'`, `size` `[1..20]`), mỗi phần tử `SocialCommentTreeResponse` kèm mảng `replies: [...]` đã dựng cây đầy đủ từ `root_comment_id`.
   - Response node:
     ```json
     {
       "id": 301,
       "postId": 101,
       "rootCommentId": null,
       "parentCommentId": null,
       "depth": 0,
       "content": "Áo đẹp quá",
       "author": { "id": 15, "fullName": "Trần B", "avatarUrl": "..." },
       "editedAt": null,
       "createdAt": "2026-12-04T20:10:00",
       "replies": [ ... ]
     }
     ```

10. **`GET /api/v1/social/comments/{commentId}/replies`** (`permitAll`) → `200 OK`
    - Lấy cây hậu duệ đang `VISIBLE` của `commentId` (phục vụ tải trực tiếp nhánh con theo link hoặc refresh nhánh).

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

### 4.1. Transaction Boundaries & Row Lock Counter
- Mọi thao tác làm thay đổi `reaction_count`, `comment_count`, `share_count` đều **lock dòng `social_posts` bằng `SELECT ... FROM social_posts WHERE id = :id FOR UPDATE`** trước khi đọc/ghi bảng con và cập nhật counter.
- Không bắt `DataIntegrityViolationException` trong cùng `@Transactional` (tránh Hibernate `rollback-only`).
- Thứ tự lock chuẩn chống deadlock: `social_posts` → `social_comments` (nếu có) → `media_files` (theo `id ASC`).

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

### 4.4. Nested Comment Tree trên MariaDB 10.4.32
- **Tạo comment**:
  - Nếu `parentCommentId == null`: `rootCommentId = null`, `depth = 0`.
  - Nếu `parentCommentId != null`: lock `parent` → kiểm tra `parent.post.id == postId && parent.status == VISIBLE`; gán `rootCommentId = (parent.rootCommentId != null ? parent.rootCommentId : parent.id)`, `depth = parent.depth + 1`.
- **Batch-load cây (không N+1)**:
  - Phân trang `parent_comment_id IS NULL AND status = 'VISIBLE'` lấy `rootComments`.
  - Gom `rootIds`, chạy 1 query `findByRootCommentIdInAndStatusOrderByDepthAscCreatedAtAscIdAsc(rootIds, VISIBLE)`.
  - Dựng `Map<Long, SocialCommentTreeResponse>` theo `id`, gắn mỗi node vào `parent.replies` trong `O(N)`.
- **Xóa/ẩn toàn bộ hậu duệ**:
  - Nếu target là comment gốc (`parentCommentId == null`): lấy tất cả `id` có `(id = :targetId OR root_comment_id = :targetId) AND status = 'VISIBLE'`.
  - Nếu target là comment nhánh (`parentCommentId != null`): tải toàn bộ node `VISIBLE` có `root_comment_id = :rootId`, duyệt BFS từ `targetId` để thu thập đúng tập `subtreeIds` thuộc nhánh con, cập nhật hàng loạt sang `DELETED`/`HIDDEN` và trừ `subtreeIds.size()` khỏi `social_posts.comment_count`. Cách này không cần query đệ quy lặp, tương thích tuyệt đối MariaDB 10.4.32 và giữ chính xác `comment_count`.

### 4.5. Feed Ranking & Tie-breaker
- Công thức trong SQL (cửa sổ 30 ngày gần nhất cho `RANKED`):
  $$\text{Score} = \frac{1 + w_r \cdot \text{reaction\_count} + w_c \cdot \text{comment\_count} + w_s \cdot \text{share\_count}}{(\max(0, \text{TIMESTAMPDIFF(SECOND, created\_at, NOW())} / 3600.0) + 2)^{\alpha}}$$
- Tham số cấu hình mặc định trong `SocialFeedProperties`: `w_r = 1.0`, `w_c = 2.0`, `w_s = 1.5`, `alpha = 1.5`, `rankedWindowDays = 30`.
- **Tie-breaker bắt buộc**: `ORDER BY score DESC, p.created_at DESC, p.id DESC`.
- **Hydration chống N+1**: 1 query lấy `postIds` theo trang + batch-load `users`, `MediaLink`, `social_post_products` (`minPrice` + `primaryImage`), `myReaction`, `reactionBreakdown`.

### 4.6. Rủi ro spam Share & Rate Limiting
- Vì mỗi lần `POST /posts/{postId}/shares` đều tăng `share_count` (kể cả cùng 1 user), có rủi ro spam tăng điểm Feed `RANKED`.
- **Đề xuất kỹ thuật**: Thêm `SocialRateLimitFilter` (hoặc cấu hình ở Nginx/Gateway) giới hạn theo `userId` (ví dụ `POST /shares` tối đa 10 req/phút/user, `POST /posts` tối đa 5 req/10 phút/user, `POST /comments` tối đa 20 req/phút/user). Cần chủ dự án chốt ngưỡng và tầng đặt rate limiter trước khi implement `SOCIAL-05`.

---

## 5. THIẾT KẾ KIỂM THỬ (INTEGRATION & SECURITY TESTS)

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
5. **Nested Comment Tree**:
   - Tạo cây sâu 4 cấp (`depth = 0 -> 1 -> 2 -> 3`); `GET /comments` trả đúng cấu trúc cây và `comment_count == 4` với số query cố định (không N+1).
   - Xóa node cấp 1 (`depth = 1`) có 2 hậu duệ (`depth = 2, 3`) → cả 3 node chuyển `DELETED`, node `depth = 0` vẫn `VISIBLE`, `comment_count` giảm từ `4` xuống `1`.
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
| **Rate Limiting (đặc biệt `POST /shares`)** | Filter/Bucket4j in-memory theo `userId` (hoặc tầng Nginx) với ngưỡng gợi ý `POST /shares` ≤ 10 req/phút/user | **Chưa chốt** — nếu không giới hạn, user/bot có thể spam `POST /shares` đẩy điểm `RANKED` |
| **Trọng số `RANKED` Feed** | `w_r=1.0`, `w_c=2.0`, `w_s=1.5`, `alpha=1.5`, cửa sổ `30` ngày qua `SocialFeedProperties` | **Chưa kiểm chứng thực tế** — cần tinh chỉnh sau khi có dữ liệu hành vi thật |
| **Offset Pagination trên `RANKED`** | Frontend deduplicate theo `post.id` khi nối trang | **Rủi ro nhẹ** — có thể lệch 1-2 item giữa các trang khi điểm thay đổi liên tục |
| **`PENDING_ATTACH` trên R2 Public Bucket** | Dùng `UUID v4` key + `MediaCleanupJob` dọn sau 24h | **Chấp nhận cho MVP** — URL công khai tồn tại tối đa 24h nếu user bỏ dở |

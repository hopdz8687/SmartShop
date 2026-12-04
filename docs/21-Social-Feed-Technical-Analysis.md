# SOCIAL-00 – PHÂN TÍCH VÀ THIẾT KẾ KỸ THUẬT MODULE SOCIAL FEED

**Phiên bản:** 1.1 – Technical Analysis (Synced with LOCKED Business Decisions)  
**Ngày lập:** 04/12/2026  
**Căn cứ nghiệp vụ:** [20-Social-Feed-Business-Design.md](file:///c:/Projects/SmartShop/docs/20-Social-Feed-Business-Design.md)  
**Trạng thái:** Tài liệu phân tích kỹ thuật (READ-ONLY ANALYSIS) — đã đồng bộ quyết định LOCKED & kết quả Design Review (`docs/22`), chưa triển khai code hay migration  

> **Quy ước ký hiệu nguồn thông tin trong tài liệu:**
> - **[Đã xác minh trong source code]**: Đã đọc trực tiếp file/class/method thực tế trong repository.
> - **[Quyết định LOCKED]**: Quyết định nghiệp vụ đã được chủ dự án phê duyệt.
> - **[Đề xuất kỹ thuật]**: Kiến trúc, schema, API hoặc thuật toán đề xuất cho module Social Feed.
> - **[Vấn đề kỹ thuật còn mở]**: Rủi ro/chi tiết kỹ thuật cần lưu ý hoặc quyết định cấu hình khi triển khai.

---

## A. ĐÁNH GIÁ HIỆN TRẠNG

### A.1. Kiến trúc và quy ước hiện tại
1. **Kiến trúc tổng thể** **[Được ghi trong tài liệu] & [Đã xác minh trong source code]**:
   - Backend theo mô hình **Modular Monolith + Layered Architecture** (`Controller -> Service -> Repository -> Entity`), Java 21, Spring Boot, Spring Data JPA/Hibernate, Flyway (`spring.jpa.hibernate.ddl-auto=none`), MariaDB/MySQL.
   - Các module nghiệp vụ đặt tại `backend/src/main/java/com/smartshop/modules/*` gồm `address`, `ai`, `auth`, `cart`, `catalog`, `chat`, `media`, `order`, `payment`, `returns`, `review`, `shipment`, `store`, `user`, `video`, `voucher`.
   - Chuẩn response thống nhất dùng `ApiResponse<T>` ([ApiResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/common/response/ApiResponse.java)) với `success`, `message`, `errorCode`, `data`, `errors`.
   - Bảo mật stateless JWT qua `SecurityConfig` ([SecurityConfig.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/security/SecurityConfig.java)), `JwtAuthenticationFilter` và `@AuthenticationPrincipal CustomUserDetails`.
2. **Frontend** **[Được ghi trong tài liệu] & [Đã xác minh trong source code]**:
   - ReactJS + Vite, Tailwind CSS, shadcn/ui, Lucide React, React Router, Axios (`apiClient`), TanStack Query, React Hook Form + Zod (`frontend/package.json`).
   - Tổ chức theo feature (`frontend/src/features/chat`, `frontend/src/features/media`, `frontend/src/features/video`, ...).

### A.2. Những module có thể tái sử dụng trực tiếp
1. **Authentication, User & Role** **[Đã xác minh trong source code]**:
   - `SecurityConfig.securityFilterChain(...)` đã có pattern `permitAll()` cho endpoint đọc công khai (`GET /api/v1/videos/feed`, `GET /api/v1/products/{id}`, ...) và phân quyền theo role (`CUSTOMER`, `SELLER`, `ADMIN`) cho các endpoint ghi.
   - `CustomUserDetails` cung cấp `userId` và `roleNames` trực tiếp cho Controller.
2. **Store & Seller** **[Đã xác minh trong source code]**:
   - Theo quyết định LOCKED, Social Feed **không** dùng danh tính `STORE` nên không cần ánh xạ `Store` cho tác giả bài viết/bình luận. Tuy nhiên `StoreRepository` và `Product.store` vẫn được dùng gián tiếp qua `ProductService.getEligiblePublicProduct(...)` để xác minh Store của sản phẩm gắn thẻ đang `ACTIVE`.
3. **Catalog / Product & ProductVariant** **[Đã xác minh trong source code]**:
   - `ProductService.getEligiblePublicProduct(Long productId)` ([ProductService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/catalog/service/ProductService.java#L140-L144)) gọi `ProductRepository.findActivePublicById(id)` ([ProductRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/catalog/repository/ProductRepository.java#L25-L35)) kiểm tra đồng thời `product.deletedAt IS NULL`, `product.status = 'ACTIVE'`, `store.deletedAt IS NULL`, `store.status = 'ACTIVE'`, `category.status = 'ACTIVE'`.
   - `VideoService.hydrateVideos(...)` ([VideoService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/service/VideoService.java#L216-L338)) đã có sẵn pattern batch-load `minPrice` từ `ProductVariantRepository.findByProductIdInAndStatus(..., VariantStatus.ACTIVE)` và `primaryImageUrl` từ `ProductImageRepository` + fallback `MediaLink` (`PRODUCT_IMAGE`), tránh N+1.
4. **Media Management & Cloudflare R2** **[Đã xác minh trong source code]**:
   - `MediaController.uploadMedia(...)` (`POST /api/v1/media/upload`) và `MediaService.uploadMedia(...)` ([MediaService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaService.java)):
     - Upload 2 pha với `UPLOADING` -> `PENDING_ATTACH` (TTL mặc định 24h, quota tạm mặc định 20 file / 157,286,400 bytes per user trong `MediaUploadProperties`).
     - `MediaValidationService` ([MediaValidationService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaValidationService.java)) kiểm tra magic header 64 byte (JPG, PNG, WebP, MP4, WebM), đối chiếu MIME khai báo với MIME thực tế, giới hạn ảnh 5 MB (`5,242,880` bytes) và video 50 MB (`52,428,800` bytes).
   - `MediaLinkService` ([MediaLinkService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java)): hỗ trợ `attachMedia(...)` (lock entity + lock `media_files` theo thứ tự ID tăng dần, kiểm tra ownership & `PENDING_ATTACH` & `media_links` chống gắn trùng) và `detachMedia(...)` (xóa link + đẩy vào `media_delete_outbox` nếu không `snapshot_protected`).
   - `MediaCleanupService` & `MediaDeleteOutboxService` (`V6__add_media_management.sql`): tự động dọn media hết hạn hoặc bị detach ra khỏi R2.
   - `CloudflareR2StorageProvider.buildPublicUrl(storageKey)`: tạo URL công khai trực tiếp cho `MediaVisibility.PUBLIC` (không cần `access-url` signed URL như `CHAT_MEDIA`/`RETURN_EVIDENCE`).
5. **Review Moderation Pattern** **[Đã xác minh trong source code]**:
   - `V7__add_review_management.sql` (`review_reports`, `review_moderation_logs`) cùng `AdminReviewModerationController`, `ReviewModerationService`, `ReviewReportService` cung cấp mẫu chuẩn về quy trình báo cáo, chống báo cáo trùng (`UNIQUE(target, reporter)`), ẩn/khôi phục và lưu audit log kiểm duyệt.
6. **Frontend Media & Video Hooks** **[Đã xác minh trong source code]**:
   - `frontend/src/features/media/hooks/useMediaUpload.js`, `mediaValidation.js`, `chatMediaSelection.js` (quản lý slot preview, retry, giới hạn ảnh/video).

### A.3. Những phần còn thiếu
1. Chưa có module `social` trong Backend (`modules/social`) và Frontend (`features/social`).
2. `MediaPurpose` ([MediaPurpose.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/entity/MediaPurpose.java)) và `MediaEntityType` ([MediaEntityType.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/entity/MediaEntityType.java)) chưa có giá trị cho Social Post (ví dụ `SOCIAL_POST`).
3. `MediaValidationService.resolveVisibility(...)` và `validatePurposeCompatibility(...)`, `MediaLinkService.lockAndAuthorizeTargetEntity(...)`, `isPurposeCompatibleWithEntityType(...)`, `maxAllowedForPurposeAndType(...)` chưa có nhánh cho Social Post.
4. Chưa có cơ chế bảng/service hỗ trợ: bài viết công khai (`USER`/`ADMIN`), nhiều sản phẩm gắn trên 1 bài viết (tối đa 5, trong khi Video hiện chỉ gắn tối đa 1 `product_id`), 6 loại cảm xúc (`LIKE`, `LOVE`, `HAHA`, `WOW`, `SAD`, `ANGRY`), cây bình luận nhiều cấp (nested comment tree), share nội bộ, report & moderation cho bài viết/bình luận, và thuật toán xếp hạng Feed kết hợp độ mới + tương tác.
5. Chưa có rate limiting ở tầng ứng dụng/API gateway **[Đã xác minh trong source code]**: tìm kiếm toàn bộ `backend/src` chưa có filter/interceptor rate limit chung cho bài đăng/bình luận/upload.

### A.4. Những hạn chế kỹ thuật cần lưu ý
1. **Không giới hạn thời lượng video** **[Quyết định LOCKED] & [Đã xác minh trong source code]**: `MediaValidationService` kiểm tra magic header + dung lượng (tối đa 50 MB), không trích xuất duration. Chủ dự án đã chốt **không giới hạn thời lượng video** trong MVP.
2. **File `MediaUploadProperties.userTempMaxFiles = 20`** **[Đã xác minh trong source code]**: User chỉ giữ tối đa 20 file `UPLOADING` / `PENDING_ATTACH` cùng lúc; Frontend phải gọi cleanup/bỏ qua hoặc người dùng upload xong gắn ngay vào bài viết.
3. **Database tương thích MariaDB 10.4+ (XAMPP)** **[Được ghi trong tài liệu]**: Không dùng tính năng đặc thù MySQL 8.0-only (như `CHECK` phức tạp hoặc `JSON_TABLE` nếu MariaDB bản cũ không hỗ trợ). Cần viết SQL DDL & native query tương thích cả MariaDB 10.4+ và MySQL 8.
4. **Hạ tầng R2 runtime** **[Chưa xác minh]**: Cấu hình CORS/CDN cache header thực tế trên bucket public Cloudflare R2 phụ thuộc môi trường deploy ngoài repo.

---

## B. ĐỐI CHIẾU NGHIỆP VỤ (`docs/20-Social-Feed-Business-Design.md`)

| Hạng mục | Trạng thái | Phân tích đối chiếu với hệ thống hiện tại |
|---|---|---|
| **Vai trò USER, ADMIN, GUEST** | **LOCKED – Sẵn sàng triển khai** | Khớp `SecurityConfig` (`CUSTOMER`, `SELLER`, `ADMIN`, `permitAll()`). Chỉ sử dụng danh tính cá nhân `USER`; Seller đăng bài và tương tác bằng tài khoản `USER` của mình (không có danh tính `STORE`). ADMIN giữ quyền đăng bài thông báo và quyền kiểm duyệt (`HIDE`/`RESTORE`). |
| **Quyền đăng bài, sửa, xóa, xem** | **LOCKED – Sẵn sàng triển khai** | Xem công khai (`PUBLIC`). Chủ sở hữu (`author_user_id`) mới được sửa/xóa bài viết của mình; ADMIN không sửa/xóa qua luồng tác giả mà chỉ kiểm duyệt. |
| **Reaction (6 biểu cảm)** | **LOCKED – Sẵn sàng triển khai** | `LIKE`, `LOVE`, `HAHA`, `WOW`, `SAD`, `ANGRY`. Ràng buộc `UNIQUE (post_id, user_id)` giải quyết 1 user = 1 reaction/bài, đổi hoặc gỡ reaction an toàn đồng thời. |
| **Comment & Nested Tree** | **LOCKED – Sẵn sàng triển khai** | Hỗ trợ trả lời **không giới hạn cấp độ** (nested comment tree). Xóa/ẩn bình luận cha sẽ ẩn/xóa toàn bộ chuỗi hậu duệ bên dưới và trừ tương ứng `comment_count`. Thiết kế truy vấn dùng `root_comment_id` + `parent_comment_id` + `depth` tương thích MariaDB 10.4.32, tránh N+1. |
| **Product Tagging** | **LOCKED – Sẵn sàng triển khai** | Tối đa **5 sản phẩm/bài viết**. Mọi `USER` (bao gồm Seller) và `ADMIN` đều gắn được sản phẩm công khai hợp lệ qua `ProductService.getEligiblePublicProduct(...)` (không còn giới hạn theo Store vì không có danh tính `STORE`). |
| **Feed mixed ranking & Latest** | **LOCKED – Sẵn sàng triển khai** | Hỗ trợ 2 chế độ: `RANKED` (mặc định, kết hợp độ mới & tương tác) và `LATEST` (mới nhất). Dùng tie-breaker tất định `ORDER BY score DESC, created_at DESC, id DESC`. |
| **Share nội bộ & link công khai** | **LOCKED – Cần lưu ý chống spam** | Copy link công khai (`/feed/posts/{postId}`) và ghi nhận `social_post_shares`. **Mỗi lần chia sẻ hợp lệ đều tăng `share_count`** (kể cả cùng 1 USER nhiều lần). Cần áp dụng rate limiting để tránh spam điểm Feed. |
| **Moderation & Audit Log** | **LOCKED – Sẵn sàng triển khai** | Hiển thị ngay sau khi đăng (Post-moderation). Người dùng báo cáo qua `social_reports`; ADMIN ẩn/khôi phục và ghi `social_moderation_logs`. |
| **Media & Public Access** | **LOCKED – Còn lưu ý hạ tầng** | Tối đa **5 file/bài** (tối đa **5 ảnh** và **1 video**, được kết hợp, tổng ≤ 5). Ảnh ≤ 5 MB, video ≤ 50 MB, **không giới hạn thời lượng**. `MediaService.uploadMedia` cấp `publicUrl` (`UUID`) trên `publicBucket` từ lúc `PENDING_ATTACH` — chấp nhận cho MVP. |
| **Xóa bài viết & Cleanup Media** | **LOCKED – Sẵn sàng triển khai** | Soft delete bài viết (`DELETED`) và **detach/xóa media ngay** qua `MediaLinkService.detachMedia` kể cả khi đang có report `PENDING`; vẫn giữ dữ liệu `social_reports` & `social_moderation_logs` phục vụ kiểm toán. |
| **Thông báo tương tác** | **LOCKED – Hoãn khỏi MVP** | Không triển khai Notification trong Social Feed MVP. |

---

## C. ĐỀ XUẤT KIẾN TRÚC MODULE SOCIAL FEED

### C.1. Module Boundaries (`com.smartshop.modules.social`) **[Đề xuất mới]**
Tuân thủ Modular Monolith hiện hành, đặt tại `backend/src/main/java/com/smartshop/modules/social`:
- `controller/`:
  - `SocialPostController`: CRUD bài viết, Feed công khai, bài viết của tôi / theo Store.
  - `SocialInteractionController`: Reaction, Comment, Reply, Share.
  - `SocialModerationController`: User report bài viết/bình luận; Admin xem báo cáo, ẩn/khôi phục bài viết/bình luận, xem moderation logs.
- `service/`:
  - `SocialPostService`: Tạo, sửa, xóa mềm, lấy chi tiết & feed, batch hydration (tránh N+1).
  - `SocialFeedRankingService`: Tính điểm/truy vấn Feed kết hợp độ mới & tương tác.
  - `SocialReactionService`: Đặt/đổi/gỡ reaction, đếm tổng hợp theo loại.
  - `SocialCommentService`: Tạo/sửa/xóa bình luận & nested comment tree nhiều cấp, kiểm tra trạng thái bài viết cha.
  - `SocialShareService`: Ghi nhận lượt share hợp lệ.
  - `SocialModerationService`: Report + Admin hide/restore + audit log.
- `repository/`:
  - `SocialPostRepository`, `SocialPostProductRepository`, `SocialPostReactionRepository`, `SocialCommentRepository`, `SocialPostShareRepository`, `SocialReportRepository`, `SocialModerationLogRepository`.
- `entity/` & `dto/`:
  - Tách biệt Entity JPA và Request/Response DTO (không expose JPA entity ra Controller).

### C.2. Tích hợp với các module hiện tại
- **`user`**: Tác giả bài viết và bình luận gắn trực tiếp với `author_user_id` (`UserRepository`), áp dụng thống nhất cho mọi `CUSTOMER`, `SELLER` và `ADMIN` (không còn danh tính `STORE`).
- **`catalog`**: Xác minh mỗi `productId` qua `ProductService.getEligiblePublicProduct(productId)` (tối đa 5 sản phẩm/bài). Khi hydrate Feed/Detail, batch-load trạng thái sản phẩm, `minPrice` từ `ProductVariantRepository`, ảnh chính từ `ProductImageRepository` + `MediaLinkRepository` (tái sử dụng pattern của `VideoService`).
- **`media`**:
  - Mở rộng `MediaPurpose.SOCIAL_POST` (visibility `PUBLIC`, cho phép `IMAGE` + `VIDEO`) và `MediaEntityType.SOCIAL_POST`.
  - Gọi `MediaLinkService.attachMedia(...)` và `MediaLinkService.detachMedia(...)` trong cùng transaction ghi bài viết.

### C.3. Luồng xử lý chính & Transaction Boundaries
1. **Tạo bài viết (`@Transactional` trong `SocialPostService.createPost`)**:
   - Validate input (ít nhất phải có `content` không rỗng hoặc `mediaIds` không rỗng; `content <= 5000`; tối đa 5 `mediaIds` gồm ≤ 5 ảnh và ≤ 1 video; tối đa 5 `productIds`).
   - Verify tài khoản tác giả đang `ACTIVE` (`authorUserId` lấy từ `CustomUserDetails`, tuyệt đối không nhận từ client).
   - Verify toàn bộ `productIds` tồn tại và đủ điều kiện Public Catalog (`ProductService.getEligiblePublicProduct`).
   - Lưu `SocialPost` (`status = 'PUBLISHED'`, flush để lấy `postId`) + lưu `SocialPostProduct`.
   - Gọi `mediaLinkService.attachMedia(actorUserId, MediaEntityType.SOCIAL_POST, postId, attachItems)`. Nếu attach lỗi → rollback toàn bộ `SocialPost` & `SocialPostProduct`.
2. **Sửa bài viết (`@Transactional` trong `SocialPostService.updatePost`)**:
   - Lock `SocialPost` (`SELECT ... FOR UPDATE`), kiểm tra `author_user_id == actorUserId` và `status != 'DELETED'`.
   - Cập nhật `content`, `edited_at`.
   - Đồng bộ `SocialPostProduct` (diff/replace theo thứ tự mới, tối đa 5 sản phẩm).
   - **Đồng bộ Media (diff `mediaIds`)**: tránh gọi `attachMedia` cho media đã gắn (vốn sẽ bị `MediaLinkService` ném `409 MEDIA_ALREADY_ATTACHED`):
     1. `toDetach`: các `mediaId` đang gắn với `postId` nhưng không nằm trong `requestedMediaIds` → gọi `mediaLinkService.detachMedia(...)` **trước** để giải phóng slot.
     2. `toKeep`: các `mediaId` đã gắn với chính `postId` → cập nhật `displayOrder` trực tiếp trên `MediaLink`.
     3. `toAttach`: các `mediaId` mới → gọi `mediaLinkService.attachMedia(...)` (kiểm tra ownership, `PENDING_ATTACH`, tổng ≤ 5, ảnh ≤ 5, video ≤ 1).
   - Kiểm tra bất biến sau cùng: bài viết phải còn ít nhất `content` không rỗng hoặc 1 media.
3. **Xóa bài viết (`@Transactional` trong `SocialPostService.deletePost`)**:
   - Lock `SocialPost`, kiểm tra `author_user_id == actorUserId`.
   - Chuyển `status = 'DELETED'`, `deleted_at = now` (Soft Delete để giữ tính toàn vẹn cho `social_reports` & `social_moderation_logs`).
   - Detach toàn bộ `MediaLink` của bài viết qua `mediaLinkService.detachMedia(...)` ngay lập tức (kể cả khi đang có report `PENDING` theo Quyết định LOCKED #6), đưa vào `media_delete_outbox` để xóa file trên R2.
4. **Thả cảm xúc (`@Transactional` trong `SocialReactionService`)**:
   - Lock `SocialPost` bằng `lockByIdForUpdate(postId)` (hoặc lock tương đương) → kiểm tra `status == 'PUBLISHED' && deletedAt == null`.
   - Kiểm tra reaction hiện tại của `userId`:
     - Nếu chưa có và gọi `PUT`: insert mới và tăng `reaction_count` (`+1`).
     - Nếu đã có và gọi `PUT` với `reactionType` khác: cập nhật `reaction_type` (`reaction_count` giữ nguyên `+0`).
     - Nếu đã có và gọi `PUT` với cùng `reactionType`: idempotent (`+0`).
     - Nếu gọi `DELETE`: xóa row nếu tồn tại và giảm `reaction_count` (`-1`, tối thiểu 0); idempotent nếu chưa có.
   - Không bắt `DataIntegrityViolationException` trong cùng `@Transactional` để tránh làm transaction bị `rollback-only`.
5. **Bình luận & Xóa chuỗi bình luận (`@Transactional` trong `SocialCommentService`)**:
   - Tạo bình luận: lock `SocialPost` `FOR UPDATE`, kiểm tra `PUBLISHED`; nếu có `parentCommentId`, lock `parent` kiểm tra thuộc cùng `postId` và đang `VISIBLE`, tính `rootCommentId = parent.rootCommentId != null ? parent.rootCommentId : parent.id` và `depth = parent.depth + 1`. Lưu comment và tăng `social_posts.comment_count` lên `1`.
   - Xóa bình luận bởi tác giả (hoặc ADMIN `HIDE`): lock `SocialPost` `FOR UPDATE` (tránh deadlock và đồng bộ `comment_count`), tìm comment mục tiêu và **toàn bộ hậu duệ đang `VISIBLE`** (nếu là comment gốc: query theo `root_comment_id = :id AND status = 'VISIBLE'`; nếu là nhánh con: tải các node `VISIBLE` cùng `root_comment_id` và duyệt cây trong bộ nhớ hoặc dùng `WITH RECURSIVE` trên MariaDB 10.4.32), cập nhật `status = 'DELETED'` (hoặc `'HIDDEN'`), và trừ đúng tổng số lượng node bị ẩn/xóa khỏi `social_posts.comment_count`.

---

## D. THIẾT KẾ DATABASE SƠ BỘ

### D.1. Bảng hiện có tái sử dụng (không tạo trùng)
Theo SQL DDL v2.1 và Flyway `V1`–`V13`:
- `users`, `roles`, `user_roles` (`V1`) — tài khoản và phân quyền.
- `stores` (`V1`) — danh tính cửa hàng.
- `products`, `product_variants`, `product_images`, `categories` (`V1`) — dữ liệu sản phẩm công khai.
- `media_files`, `media_links`, `media_delete_outbox` (`V6`) — quản lý toàn bộ ảnh/video của Social Post với `entity_type = 'SOCIAL_POST'` và `purpose = 'SOCIAL_POST'`.

### D.2. Danh sách bảng mới đề xuất (Flyway `V14__add_social_feed.sql`) **[Đề xuất mới]**

1. **`social_posts`**
   - `id` `BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `author_user_id` `BIGINT NOT NULL` — FK → `users(id)` (tác giả là tài khoản `USER` hoặc `ADMIN` thực hiện)
   - `content` `TEXT NULL` (tối đa 5000 ký tự validate ở tầng Service)
   - `status` `VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED'` — `'PUBLISHED' | 'HIDDEN' | 'DELETED'`
   - `reaction_count` `INT NOT NULL DEFAULT 0` (counter cache phục vụ Feed ranking & hiển thị nhanh)
   - `comment_count` `INT NOT NULL DEFAULT 0` (đếm tổng bình luận `status = 'VISIBLE'` trên bài viết, gồm cả comment gốc và các reply hậu duệ)
   - `share_count` `INT NOT NULL DEFAULT 0`
   - `edited_at` `DATETIME(3) NULL`
   - `deleted_at` `DATETIME(3) NULL`
   - `created_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - `updated_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)`
   - **Indexes**:
     - `idx_social_posts_feed (status, created_at, id)`
     - `idx_social_posts_author_user (author_user_id, status, created_at, id)`

2. **`social_post_products`** (hỗ trợ gắn nhiều sản phẩm trên 1 bài viết)
   - `id` `BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `post_id` `BIGINT NOT NULL` — FK → `social_posts(id)`
   - `product_id` `BIGINT NOT NULL` — FK → `products(id)`
   - `display_order` `INT NOT NULL DEFAULT 0`
   - `created_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - **Constraints & Indexes**:
     - `uk_social_post_product (post_id, product_id)`
     - `idx_social_post_products_product (product_id)`

3. **`social_post_reactions`**
   - `id` `BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `post_id` `BIGINT NOT NULL` — FK → `social_posts(id)`
   - `user_id` `BIGINT NOT NULL` — FK → `users(id)`
   - `reaction_type` `VARCHAR(20) NOT NULL` — `'LIKE' | 'LOVE' | 'HAHA' | 'WOW' | 'SAD' | 'ANGRY'`
   - `created_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - `updated_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)`
   - **Constraints & Indexes**:
     - `uk_social_reaction_post_user (post_id, user_id)`
     - `idx_social_reaction_user (user_id)`

4. **`social_comments`** (hỗ trợ nested comment tree không giới hạn cấp độ, tương thích MariaDB 10.4.32)
   - `id` `BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `post_id` `BIGINT NOT NULL` — FK → `social_posts(id)`
   - `root_comment_id` `BIGINT NULL` — FK → `social_comments(id)` (`NULL` nếu là comment gốc cấp 0; trỏ tới ID comment gốc nếu là reply ở bất kỳ cấp độ nào → giúp batch-load toàn bộ cây con trong 1 query, không N+1)
   - `parent_comment_id` `BIGINT NULL` — FK → `social_comments(id)` (`NULL` nếu là comment gốc)
   - `depth` `INT NOT NULL DEFAULT 0` (`0` cho comment gốc, `parent.depth + 1` cho reply)
   - `author_user_id` `BIGINT NOT NULL` — FK → `users(id)`
   - `content` `VARCHAR(2000) NOT NULL`
   - `status` `VARCHAR(20) NOT NULL DEFAULT 'VISIBLE'` — `'VISIBLE' | 'HIDDEN' | 'DELETED'`
   - `edited_at` `DATETIME(3) NULL`
   - `deleted_at` `DATETIME(3) NULL`
   - `created_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - `updated_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)`
   - **Indexes**:
     - `idx_social_comments_post_parent_created (post_id, parent_comment_id, status, created_at, id)` (phân trang comment gốc nhanh)
     - `idx_social_comments_root_status_created (root_comment_id, status, created_at, id)` (batch-load toàn bộ cây hậu duệ của các comment gốc trong 1 query duy nhất, tránh N+1)
     - `idx_social_comments_author (author_user_id)`

5. **`social_post_shares`**
   - `id` `BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `post_id` `BIGINT NOT NULL` — FK → `social_posts(id)`
   - `user_id` `BIGINT NOT NULL` — FK → `users(id)`
   - `share_channel` `VARCHAR(30) NOT NULL DEFAULT 'INTERNAL_LINK'`
   - `created_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - **Indexes**:
     - `idx_social_shares_post_user (post_id, user_id, created_at)`

6. **`social_reports`** (theo mẫu `review_reports` ở `V7`)
   - `id` `BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `target_type` `VARCHAR(20) NOT NULL` — `'POST' | 'COMMENT'`
   - `target_id` `BIGINT NOT NULL`
   - `reporter_user_id` `BIGINT NOT NULL` — FK → `users(id)`
   - `reason_code` `VARCHAR(40) NOT NULL` — `'SPAM' | 'FALSE_ADVERTISING' | 'SCAM' | 'OFFENSIVE' | 'IP_VIOLATION' | 'OTHER'`
   - `reason_detail` `VARCHAR(1000) NULL`
   - `status` `VARCHAR(30) NOT NULL DEFAULT 'PENDING'` — `'PENDING' | 'RESOLVED_HIDDEN' | 'DISMISSED'`
   - `handled_by_user_id` `BIGINT NULL` — FK → `users(id)`
   - `resolution_note` `VARCHAR(1000) NULL`
   - `handled_at` `DATETIME(3) NULL`
   - `created_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - `updated_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)`
   - **Constraints & Indexes**:
     - `uk_social_report_unique_reporter (target_type, target_id, reporter_user_id)`
     - `idx_social_reports_status_created (status, created_at)`

7. **`social_moderation_logs`** (theo mẫu `review_moderation_logs` ở `V7`)
   - `id` `BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `target_type` `VARCHAR(20) NOT NULL` — `'POST' | 'COMMENT'`
   - `target_id` `BIGINT NOT NULL`
   - `target_author_user_id` `BIGINT NOT NULL` — FK → `users(id)`
   - `report_id` `BIGINT NULL` — FK → `social_reports(id) ON DELETE SET NULL`
   - `actor_user_id` `BIGINT NOT NULL` — FK → `users(id)`
   - `action` `VARCHAR(40) NOT NULL` — `'HIDE' | 'RESTORE' | 'RESOLVE_REPORT_HIDE' | 'DISMISS_REPORT'`
   - `status_before` `VARCHAR(20) NOT NULL`
   - `status_after` `VARCHAR(20) NOT NULL`
   - `reason` `VARCHAR(1000) NULL`
   - `created_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - **Indexes**:
     - `idx_social_mod_logs_target (target_type, target_id, created_at)`

### D.3. Xử lý xóa bài viết, bình luận, báo cáo và media
- **Xóa bài viết**: Soft delete bắt buộc (`status = 'DELETED'`, `deleted_at = now`). Không cho phép thêm reaction/comment/share/report mới vào bài `DELETED` hoặc `HIDDEN`; các endpoint công khai loại bỏ bài viết `DELETED`/`HIDDEN`. Reaction/comment cũ vẫn giữ nguyên trong DB phục vụ audit nhưng không xuất hiện công khai (`SOCIAL-BR-14`).
- **Xóa/Ẩn bình luận (cây nhiều cấp)**:
  - Theo Quyết định LOCKED #3 & #4: khi xóa hoặc ẩn bình luận cha bất kỳ (gốc hoặc nhánh giữa), **toàn bộ chuỗi phản hồi hậu duệ đang `VISIBLE` bên dưới cũng bị ẩn/xóa nhất quán** (`DELETED` nếu tác giả xóa, `HIDDEN` nếu ADMIN ẩn), và `social_posts.comment_count` trừ đi đúng tổng số bình luận vừa chuyển trạng thái.
  - Khi ADMIN `RESTORE` một bình luận `HIDDEN`, chỉ khôi phục những nút bị `HIDDEN` thuộc nhánh đó (không khôi phục các nút trước đó đã bị tác giả tự xóa `DELETED`).
- **Tính toàn vẹn `social_reports` (không có FK trực tiếp)**:
  - `social_reports.target_type` (`'POST' | 'COMMENT'`) + `target_id` không có FK ở tầng DB (theo mẫu `V7__add_review_management.sql`). Để đảm bảo không trỏ tới đối tượng không tồn tại: cấm hard delete `social_posts`/`social_comments`, và khi tạo report phải lock đối tượng đích bằng `SELECT ... FOR UPDATE` (`ReviewReportService.lockReviewTarget` pattern) trước khi `saveAndFlush`.
- **Media**: Gọi `MediaLinkService.detachMedia(...)` khi sửa (gỡ media) hoặc xóa bài viết — **thực hiện ngay cả khi bài viết đang có report `PENDING`** (Quyết định LOCKED #6), trong khi vẫn giữ lại `social_reports` và `social_moderation_logs`. Với ADMIN `HIDE` (tạm ẩn bài viết), **không** xóa media khỏi R2 để có thể `RESTORE` nguyên vẹn.

---

## E. THIẾT KẾ API SƠ BỘ (`/api/v1/social/...`) **[Đề xuất mới]**

Tất cả endpoint trả về `ApiResponse<T>` theo chuẩn dự án.

| # | Method | URL | Mục đích | Auth / Authz | Request / Query | Response (`data`) | Validation & Lỗi nghiệp vụ chính |
|---|---|---|---|---|---|---|---|
| 1 | `GET` | `/api/v1/social/feed` | Lấy danh sách bài viết công khai (`RANKED` hoặc `LATEST`) | `permitAll()` (optional JWT để trả `myReaction`) | `?page=0&size=10&sort=RANKED\|LATEST&authorUserId?` | `Page<SocialPostResponse>` | `size` bounded `[1..20]`, `page >= 0`; `400 INVALID_PAGE_SIZE` |
| 2 | `GET` | `/api/v1/social/posts/{postId}` | Xem chi tiết 1 bài viết công khai | `permitAll()` (optional JWT) | Path `postId` | `SocialPostResponse` | Trả `404 POST_NOT_FOUND` nếu `HIDDEN`/`DELETED` (trừ ADMIN xem kiểm duyệt ở endpoint admin) |
| 3 | `GET` | `/api/v1/social/posts/me` | Danh sách bài viết của user hiện tại | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `?page=0&size=10` | `Page<SocialPostResponse>` | Lọc theo `author_user_id = currentUserId` và `status != DELETED` |
| 4 | `POST` | `/api/v1/social/posts` | Tạo bài viết mới | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ content, mediaIds[], productIds[] }` | `201` `SocialPostResponse` | Phải có `content` hoặc `mediaIds`; `content <= 5000`; tối đa 5 `mediaIds` (≤ 5 ảnh, ≤ 1 video); tối đa 5 `productIds`; media phải `PENDING_ATTACH` & thuộc user; SP không active → `404/400` |
| 5 | `PUT` | `/api/v1/social/posts/{postId}` | Chỉnh sửa bài viết | Authenticated (Author) | `{ content, mediaIds[], productIds[] }` | `SocialPostResponse` | Không phải `author_user_id` → `403 ACCESS_DENIED`; bài đã xóa → `404 POST_NOT_FOUND`; diff `mediaIds` (`toDetach` → giữ `toKeep` cập nhật `displayOrder` → `toAttach`) & diff `productIds` |
| 6 | `DELETE` | `/api/v1/social/posts/{postId}` | Xóa bài viết (soft delete + detach media ngay) | Authenticated (Author) | Path `postId` | `ApiResponse<Void>` | Không phải `author_user_id` → `403 ACCESS_DENIED`; xóa media ngay kể cả khi có report `PENDING` |
| 7 | `PUT` | `/api/v1/social/posts/{postId}/reaction` | Đặt hoặc đổi reaction | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ reactionType: "LIKE\|LOVE\|..." }` | `SocialReactionSummaryResponse` | Bài `HIDDEN`/`DELETED` → `404 POST_NOT_FOUND`; `reactionType` invalid → `400 VALIDATION_ERROR`; idempotent |
| 8 | `DELETE` | `/api/v1/social/posts/{postId}/reaction` | Gỡ reaction của mình | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | Path `postId` | `SocialReactionSummaryResponse` | Idempotent nếu chưa có reaction |
| 9 | `GET` | `/api/v1/social/posts/{postId}/comments` | Lấy bình luận gốc kèm cây hậu duệ (batch-loaded theo `root_comment_id`) | `permitAll()` | `?page=0&size=10` | `Page<SocialCommentTreeResponse>` | Bài `HIDDEN`/`DELETED` → `404 POST_NOT_FOUND`; không N+1 |
| 10 | `GET` | `/api/v1/social/comments/{commentId}/replies` | Lấy cây hậu duệ của 1 bình luận gốc/cha | `permitAll()` | Path `commentId` | `List<SocialCommentTreeResponse>` | Comment không thuộc bài `PUBLISHED` hoặc đã ẩn/xóa → `404 COMMENT_NOT_FOUND` |
| 11 | `POST` | `/api/v1/social/posts/{postId}/comments` | Tạo bình luận gốc hoặc trả lời ở bất kỳ cấp độ nào | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ content, parentCommentId? }` | `201` `SocialCommentResponse` | `content` blank hoặc `> 2000` → `400`; `parentCommentId` (nếu có) phải thuộc cùng `postId` và đang `VISIBLE` (`404 COMMENT_NOT_FOUND`) |
| 12 | `PUT` | `/api/v1/social/comments/{commentId}` | Sửa bình luận của mình | Authenticated (Comment Author) | `{ content }` | `SocialCommentResponse` | Không phải `author_user_id` → `403 ACCESS_DENIED` |
| 13 | `DELETE` | `/api/v1/social/comments/{commentId}` | Xóa bình luận của mình & toàn bộ chuỗi hậu duệ | Authenticated (Comment Author) | Path `commentId` | `ApiResponse<Void>` | Không phải `author_user_id` → `403 ACCESS_DENIED`; trừ đúng tổng số node bị xóa khỏi `comment_count` |
| 14 | `POST` | `/api/v1/social/posts/{postId}/shares` | Ghi nhận chia sẻ nội bộ / copy link | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ channel?: "INTERNAL_LINK" }` | `{ shareCount }` | Bài không `PUBLISHED` → `404 POST_NOT_FOUND`; mỗi lần hợp lệ đều tăng `share_count` (cần rate limit) |
| 15 | `POST` | `/api/v1/social/reports` | Báo cáo bài viết / bình luận vi phạm | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ targetType, targetId, reasonCode, reasonDetail? }` | `201` `SocialReportResponse` | Không được report nội dung của chính mình (`400 CANNOT_REPORT_OWN_CONTENT`); trùng reporter → `409 DUPLICATE_REPORT` |
| 16 | `GET` | `/api/v1/admin/social/reports` | Danh sách báo cáo chờ/đã xử lý | `ROLE_ADMIN` | `?status=PENDING&page=0&size=20` | `Page<SocialReportResponse>` | `403` nếu không phải ADMIN |
| 17 | `POST` | `/api/v1/admin/social/reports/{reportId}/handle` | Xử lý báo cáo (ẩn hoặc bỏ qua) | `ROLE_ADMIN` | `{ action: "RESOLVE_HIDE\|DISMISS", note }` | `SocialReportResponse` | Bắt buộc có `note`/lý do; ghi `social_moderation_logs` |
| 18 | `POST` | `/api/v1/admin/social/posts/{postId}/moderate` | Ẩn hoặc khôi phục trực tiếp bài viết | `ROLE_ADMIN` | `{ action: "HIDE\|RESTORE", reason }` | `SocialPostResponse` | Không ẩn/khôi phục bài đã `DELETED` (`409`); ghi `social_moderation_logs` |
| 19 | `POST` | `/api/v1/admin/social/comments/{commentId}/moderate` | Ẩn hoặc khôi phục bình luận (và chuỗi hậu duệ) | `ROLE_ADMIN` | `{ action: "HIDE\|RESTORE", reason }` | `SocialCommentResponse` | Ghi `social_moderation_logs` và cập nhật `comment_count` |

---

## F. TÍCH HỢP MEDIA VÀ PRODUCT

### F.1. Media Integration
1. **Upload & Attach**:
   - Dùng trực tiếp `POST /api/v1/media/upload?purpose=SOCIAL_POST` ([MediaController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/controller/MediaController.java)).
   - `MediaValidationService.resolveVisibility(MediaPurpose.SOCIAL_POST)` trả `MediaVisibility.PUBLIC`.
   - `MediaValidationService.validatePurposeCompatibility(...)` cho phép `IMAGE` (JPG/PNG/WebP ≤ 5 MB) và `VIDEO` (MP4/WebM ≤ 50 MB, **không giới hạn thời lượng**).
   - `MediaLinkService.validateEntityMediaLimits(...)` bổ sung nhánh cho `MediaEntityType.SOCIAL_POST` tương tự `MESSAGE`: tối đa **5 file tổng cộng**, trong đó tối đa **5 ảnh** và **1 video** (được kết hợp ảnh + video miễn tổng ≤ 5).
   - Khi tạo/sửa bài viết, `SocialPostService` gọi `MediaLinkService.attachMedia(actorUserId, MediaEntityType.SOCIAL_POST, postId, items)` trong cùng transaction.
2. **Xác minh quyền sở hữu Media**:
   - `MediaLinkService.attachMedia` lock bản ghi `media_files` bằng `findAllByIdInForUpdateOrderByIdAsc` và kiểm tra:
     - `media.getOwner().getId().equals(actorUserId)` (chống IDOR: user A không thể lấy `mediaId` của user B gắn vào bài của mình).
     - `media.getStatus() == MediaStatus.PENDING_ATTACH` và `!mediaLinkRepository.existsByMediaId(mediaId)` (1 media chỉ gắn tối đa 1 entity).
     - `media.getPurpose() == MediaPurpose.SOCIAL_POST`.
   - `MediaLinkService.lockAndAuthorizeTargetEntity` với `SOCIAL_POST` lock `social_posts` và kiểm tra quyền sở hữu (`authorUserId == actorUserId`).
3. **Public Media Access**:
   - Do bài viết Social Feed có quyền xem `PUBLIC` (bao gồm Guest), URL hiển thị được tạo bằng `storageProvider.buildPublicUrl(media.getStorageKey())` khi hydrate `SocialPostResponse` (giống `VideoService.loadVideoMedia`), **không** dùng `GET /api/v1/media/{mediaId}/access-url` (endpoint đó dành cho `PRIVATE` bucket).
   - Frontend tuyệt đối không nhận `storageKey` thô; chỉ nhận `url` công khai đã build sẵn.
4. **Cleanup khi hủy hoặc xóa bài viết**:
   - Nếu user upload xong nhưng đóng tab / không bấm Đăng: `MediaCleanupJob` + `MediaCleanupService` tự dọn các bản ghi `PENDING_ATTACH` quá 24h (`pendingAttachTtlHours = 24`) qua `media_delete_outbox`.
   - Nếu user gỡ ảnh/video lúc sửa hoặc xóa bài viết: `MediaLinkService.detachMedia(...)` xóa `media_links`, chuyển `MediaFile.status = PENDING_DELETE` và ghi `media_delete_outbox` để `MediaDeleteOutboxJob` xóa file trên R2 (**thực hiện ngay cả khi bài viết đang có report `PENDING`** theo Quyết định LOCKED #6).

### F.2. Product Integration
1. **Tìm kiếm sản phẩm để gắn**: Tái sử dụng `GET /api/v1/products/search` cho mọi người dùng (USER, bao gồm Seller, và ADMIN).
2. **Xác minh sản phẩm**:
   - Tối đa **5 sản phẩm/bài viết**.
   - Với mỗi `productId` gửi lên, gọi `ProductService.getEligiblePublicProduct(productId)` để bảo đảm sản phẩm đang `ACTIVE`, chưa bị xóa, Store đang `ACTIVE` và Category đang `ACTIVE`. (Không phân biệt danh tính `STORE` nên không giới hạn gắn theo Store).
3. **Xử lý sản phẩm bị ẩn hoặc ngừng kinh doanh sau khi đã gắn**:
   - Áp dụng đúng pattern đã kiểm chứng ở `VideoService.hydrateVideos`:
     - **Không** xóa bản ghi `social_post_products` trong DB (để giữ lịch sử gắn kết nếu sản phẩm được mở lại).
     - Khi hydrate `SocialPostResponse`: kiểm tra `isProductPubliclyEligible(product)` (cả product, store và category còn `ACTIVE` và chưa xóa).
     - Nếu sản phẩm còn public → trả đầy đủ `id`, `name`, `slug`, `minPrice` (tính từ `ProductVariant` `ACTIVE` hiện tại, không lưu snapshot giá), `primaryImageUrl`, `available = true`.
     - Nếu sản phẩm đã bị ẩn/ngừng kinh doanh/hết hiệu lực → trả `available = false` (hoặc ẩn giá/link mua, hiển thị nhãn *"Sản phẩm hiện không khả dụng"* trên Frontend) thay vì hiển thị giá cũ hoặc làm lỗi cả Feed.

---

## G. FEED VÀ HIỆU NĂNG

### G.1. Đề xuất thuật toán xếp hạng Feed (MVP thực tế) **[Đề xuất mới]**
Để đảm bảo cân bằng giữa **độ mới** và **mức độ tương tác**, không quá phức tạp khi chưa có dữ liệu hành vi lớn, và chạy trực tiếp được trên SQL/MariaDB có index:
$$\text{FeedScore} = \frac{\text{EngagementScore}}{(\text{AgeHours} + 2)^{1.5}}$$
Trong đó:
- $\text{EngagementScore} = 1 + (1.0 \times \text{reaction\_count}) + (2.0 \times \text{comment\_count}) + (1.5 \times \text{share\_count})$.
- $\text{AgeHours} = \max(0, \text{TIMESTAMPDIFF(SECOND, created\_at, NOW()) / 3600.0})$.
- Bài viết mới tinh ($\text{AgeHours} = 0$, chưa có tương tác) có điểm gốc $\approx 0.35$, vẫn có cơ hội lên top khi vừa đăng; bài cũ nhiều ngày có mẫu số tăng theo hàm mũ $1.5$ nên tự động trôi xuống nhường chỗ cho nội dung mới.

2. **Hạn chế & Giải pháp phân trang**:
   - Với `RANKED`: dùng **cửa sổ thời gian 30 ngày gần nhất** (`created_at >= NOW() - INTERVAL 30 DAY`) kèm tie-breaker tất định `ORDER BY score DESC, p.created_at DESC, p.id DESC`, trọng số đưa vào `@ConfigurationProperties(prefix = "app.social.feed")` để dễ tinh chỉnh. Lưu ý: offset pagination trên danh sách có điểm biến động có thể lệch nhẹ 1-2 item khi cuộn chậm — Frontend deduplicate theo `post.id` khi nối trang.
   - Với `LATEST`: dùng index `(status, created_at, id)` sắp `ORDER BY created_at DESC, id DESC` ổn định tuyệt đối.
   - Giới hạn `size` tối đa `20` (mặc định `10`) giống `VideoService`.
3. **Chống N+1 khi hydrate Feed & Comment Tree**:
   - **Feed**: Batch-load `users`, `MediaLink`, `social_post_products` + `minPrices` + `primaryImages`, `myReaction`, và reaction breakdown theo `postIds` của trang hiện tại (tổng ~6 queries cố định, không N+1).
   - **Comment Tree (nhiều cấp, không N+1)**:
     1. Query 1: Phân trang comment gốc (`WHERE post_id = :postId AND parent_comment_id IS NULL AND status = 'VISIBLE' ORDER BY created_at ASC, id ASC`).
     2. Query 2: Dùng `rootIds` của trang hiện tại để batch-load **toàn bộ hậu duệ** bằng 1 query `WHERE root_comment_id IN (:rootIds) AND status = 'VISIBLE' ORDER BY depth ASC, created_at ASC, id ASC`.
     3. Query 3: Batch-load `users` tác giả của toàn bộ comment + hậu duệ, rồi dựng cây trong bộ nhớ `O(N)`. Hoàn toàn không chạy query đệ quy cho từng node và tương thích 100% MariaDB 10.4.32.

---

## H. BẢO MẬT VÀ KIỂM THỬ

1. **IDOR (Insecure Direct Object Reference)**:
   - Sửa/xóa bài viết, sửa/xóa bình luận, attach/detach media đều phải kiểm tra `actorUserId` khớp với chủ sở hữu tài nguyên trong DB (không tin `userId`/`storeId` từ body).
   - Truy cập chi tiết bài viết hoặc bình luận của bài `HIDDEN`/`DELETED` qua URL trực tiếp phải trả `404 POST_NOT_FOUND` (trừ endpoint `/api/v1/admin/social/...` có `@PreAuthorize`/URL role `ADMIN`).
2. **XSS (Cross-Site Scripting)**:
   - Backend validate độ dài, chuẩn hóa control characters; Frontend React mặc định escape text khi render `{post.content}` và `{comment.content}` (tuyệt đối không dùng `dangerouslySetInnerHTML` hoặc render Markdown thô không sanitize cho nội dung Social).
3. **Upload file độc hại**:
   - Đã được bảo vệ bởi `MediaValidationService` (đọc 64 byte magic header, kiểm tra MIME thực tế khớp declared MIME, sanitize filename, giới hạn 5 MB ảnh / 50 MB video, lưu key UUID trên R2).
4. **Spam & Rate Limiting (Rủi ro kỹ thuật cần giải quyết)**:
   - Hiện repo **chưa có** rate limiter chung **[Đã xác minh trong source code]**. Đặc biệt vì `share_count` tăng sau mỗi lần `POST /shares` (kể cả cùng 1 USER nhiều lần) và được dùng trong công thức `RANKED`, nếu không có rate limiting thì bot/user có thể spam tăng điểm Feed.
   - Cần bổ sung rate limit ở tầng Filter/Bucket4j hoặc Nginx/API Gateway cho `POST /social/posts`, `POST /social/posts/{id}/comments`, `POST /social/posts/{id}/shares`, `POST /social/reports`, `POST /media/upload` (cần chốt ngưỡng cụ thể trước khi code).
5. **Authorization**:
   - Guest chỉ gọi được `GET /feed`, `GET /posts/{id}`, `GET /posts/{id}/comments`, `GET /comments/{id}/replies`. Mọi hành động ghi trả `401 Unauthorized` nếu chưa đăng nhập.
   - Seller đăng và tương tác hoàn toàn bằng tài khoản `USER` của mình. ADMIN dùng quyền `ADMIN` cho thông báo chính thức và moderation (`HIDE`/`RESTORE`).
6. **Transaction Consistency**:
   - Tạo/sửa/xóa bài viết + attach/detach media nằm trong cùng `@Transactional`.
   - Reaction dùng `UNIQUE(post_id, user_id)` + lock/xử lý `DataIntegrityViolationException` trong transaction riêng hoặc lock dòng `social_posts` để counter `reaction_count` không bị lệch khi 2 request đồng thời.
   - Tương tự, `comment_count` và `share_count` cập nhật nguyên tử (`UPDATE social_posts SET comment_count = comment_count + 1 WHERE id = :id`) để tránh lost update.
7. **Kế hoạch kiểm thử bắt buộc**:
   - **Integration tests**: Phân quyền Guest/USER/ADMIN; tạo bài viết kèm tối đa 5 tệp (kết hợp ảnh + video) và tối đa 5 sản phẩm; sản phẩm ẩn/ngừng bán vẫn hiển thị bài viết an toàn; `PUT /posts/{id}` diff `mediaIds` (giữ, sắp xếp lại, gỡ, thêm mới); Reaction toggle/đổi/xóa đồng thời; Nested comment tree nhiều cấp + xóa/ẩn nút cha làm ẩn/xóa toàn bộ hậu duệ và trừ đúng `comment_count`; Share tăng `share_count` mỗi lần hợp lệ; Soft delete bài viết detach media sang `media_delete_outbox` ngay cả khi có report `PENDING`; Report trùng bị chặn `409`; Admin Hide/Restore ghi audit log và ẩn bài khỏi Feed công khai.
   - **Security tests**: IDOR media (`mediaId` của user khác), IDOR edit/delete post/comment, ADMIN không dùng endpoint author để sửa/xóa bài người khác.

---

## I. LỘ TRÌNH TRIỂN KHAI ĐỀ XUẤT

| Giai đoạn | Nội dung chính | Phụ thuộc | Tiêu chí nghiệm thu chính |
|---|---|---|---|
| **SOCIAL-01: Schema & Post Core** | Flyway `V14__add_social_feed.sql`; Entity/Repo; CRUD `SocialPost` (chỉ `USER`/`ADMIN`); Feed `LATEST` | Đã chốt quyết định LOCKED | Migration sạch trên MariaDB; CRUD đúng quyền `USER`/`ADMIN`; Guest xem được Feed công khai; Integration test pass |
| **SOCIAL-02: Media Integration** | Mở rộng `MediaPurpose.SOCIAL_POST` & `MediaEntityType.SOCIAL_POST` trong `MediaValidationService` & `MediaLinkService` (tổng ≤ 5, ảnh ≤ 5, video ≤ 1); gắn/gỡ/diff khi sửa/xóa bài | SOCIAL-01 | Upload ảnh/video qua `/api/v1/media/upload`, attach & diff thành công, từ chối media người khác, xóa bài đẩy media vào `media_delete_outbox` |
| **SOCIAL-03: Reaction & Nested Comment** | Reaction 6 biểu cảm + counter; Nested comment tree không giới hạn cấp độ (`root_comment_id`, `depth`), xóa/ẩn chuỗi hậu duệ nhất quán | SOCIAL-01 | `UNIQUE(post_id, user_id)` không trùng khi đồng thời; không bình luận được vào bài `HIDDEN`/`DELETED`; load cây comment không N+1; xóa cha ẩn/xóa toàn bộ hậu duệ |
| **SOCIAL-04: Product Tagging & Feed Ranking** | `social_post_products` (tối đa 5 SP), kiểm tra Public Catalog, xử lý sản phẩm không khả dụng, áp dụng thuật toán `RANKED` + `LATEST` | SOCIAL-01, SOCIAL-02 | Gắn tối đa 5 SP công khai; không N+1 khi hydrate Feed; bài mới & bài tương tác cao xếp hạng hợp lý với tie-breaker |
| **SOCIAL-05: Share, Report & Moderation** | `social_post_shares`, `social_reports`, `social_moderation_logs`, Admin Hide/Restore & xử lý report | SOCIAL-01, SOCIAL-03 | Share hợp lệ tăng `share_count`; report trùng trả `409`; bài/bình luận `HIDDEN` biến mất khỏi Feed; xóa bài vẫn xóa media nhưng giữ report/audit log |
| **SOCIAL-06: Frontend UI & E2E Verification** | Trang Feed (`RANKED`/`LATEST`), composer đăng bài (preview media + chọn tối đa 5 SP), reaction bar, nested comment tree UI, trang chi tiết `/feed/posts/{id}`, Admin moderation UI | SOCIAL-01..05 | `oxlint` 0 errors, `vite build` pass, responsive Desktop/Mobile, kiểm thử đầy đủ security & concurrency |

---

## J. CÁC VẤN ĐỀ KỸ THUẬT CÒN MỞ (SAU KHI ĐÃ CHỐT NGHIỆP VỤ)

Các quyết định nghiệp vụ từ `docs/20` và `docs/22` đã được chốt LOCKED. Chỉ còn **2 điểm kỹ thuật/cấu hình** cần lưu ý hoặc chốt trước khi implement:

1. **Ngưỡng Rate Limiting cụ thể (đặc biệt cho `POST /shares`, `POST /posts`, `POST /comments`)**:
   - Vì `share_count` tăng sau mỗi lần chia sẻ hợp lệ (kể cả cùng 1 user) và ảnh hưởng tới thứ tự `RANKED` Feed, cần quyết định có thêm rate limit trong backend (ví dụ Bucket4j / filter in-memory theo `userId` cho `POST /shares` như tối đa 10 lần/phút/user) trong giai đoạn `SOCIAL-05` hay để ở tầng Reverse Proxy/Nginx.
2. **Hành vi `PENDING_ATTACH` trên Public Bucket Cloudflare R2**:
   - Đã ghi nhận trong source code: `MediaService.uploadMedia` trả `publicUrl` (`UUID`) ngay khi upload xong. Với MVP, chấp nhận mức an toàn từ `UUID v4` không thể đoán + `MediaCleanupJob` dọn sau 24h; chưa cần thêm bước upload vào bucket private rồi `CopyObject` sang public khi attach.

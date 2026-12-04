# SOCIAL-00 – PHÂN TÍCH VÀ THIẾT KẾ KỸ THUẬT MODULE SOCIAL FEED

**Phiên bản:** 1.0 – Technical Analysis  
**Ngày lập:** 04/12/2026  
**Căn cứ nghiệp vụ:** [20-Social-Feed-Business-Design.md](file:///c:/Projects/SmartShop/docs/20-Social-Feed-Business-Design.md)  
**Trạng thái:** Tài liệu phân tích kỹ thuật (READ-ONLY ANALYSIS) — chưa triển khai code hay migration  

> **Quy ước ký hiệu nguồn thông tin trong tài liệu:**
> - **[Đã xác minh trong source code]**: Đã đọc trực tiếp file/class/method thực tế trong repository.
> - **[Được ghi trong tài liệu]**: Tham chiếu từ `AGENTS.md`, `README.md`, hoặc `docs/*`.
> - **[Đề xuất mới]**: Kiến trúc, schema, API hoặc thuật toán đề xuất cho module Social Feed.
> - **[Chưa xác minh]**: Chưa có điều kiện kiểm tra trực tiếp ở thời điểm phân tích (ví dụ cấu hình hạ tầng runtime).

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
   - `StoreRepository.findByUserId(Long userId)` và `findByIdAndStatusAndDeletedAtIsNull(Long id, StoreStatus status)` ([StoreRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/store/repository/StoreRepository.java)) cho phép backend tự suy ra Store duy nhất của Seller (tuân thủ quy tắc MVP: 1 Seller sở hữu tối đa 1 Store), không cần tin `storeId` từ client.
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
4. Chưa có cơ chế bảng/service hỗ trợ: multi-identity author (`USER` / `STORE` / `ADMIN`) cho bài đăng công khai, nhiều sản phẩm gắn trên 1 bài viết (Video hiện chỉ gắn tối đa 1 `product_id`), 6 loại cảm xúc (`LIKE`, `LOVE`, `HAHA`, `WOW`, `SAD`, `ANGRY`), reply bình luận, share nội bộ, report & moderation cho bài viết/bình luận, và thuật toán xếp hạng Feed kết hợp độ mới + tương tác.
5. Chưa có rate limiting ở tầng ứng dụng/API gateway **[Đã xác minh trong source code]**: tìm kiếm toàn bộ `backend/src` chưa có filter/interceptor rate limit chung cho bài đăng/bình luận/upload.

### A.4. Những hạn chế kỹ thuật cần lưu ý
1. **Không tự động trích xuất thời lượng video (duration) ở Backend** **[Đã xác minh trong source code]**: `MediaValidationService` kiểm tra magic header + size (tối đa 50 MB), không chạy `ffprobe`/parser container MP4/WebM để đọc duration. Nếu nghiệp vụ yêu cầu giới hạn thời lượng video (ví dụ 60s), cần chốt rõ: kiểm tra ở Frontend metadata + giới hạn dung lượng 50 MB ở Backend, hoặc bổ sung parser riêng.
2. **File `MediaUploadProperties.userTempMaxFiles = 20`** **[Đã xác minh trong source code]**: User chỉ giữ tối đa 20 file `UPLOADING` / `PENDING_ATTACH` cùng lúc; Frontend phải gọi cleanup/bỏ qua hoặc người dùng upload xong gắn ngay vào bài viết.
3. **Database tương thích MariaDB 10.4+ (XAMPP)** **[Được ghi trong tài liệu]**: Không dùng tính năng đặc thù MySQL 8.0-only (như `CHECK` phức tạp hoặc `JSON_TABLE` nếu MariaDB bản cũ không hỗ trợ). Cần viết SQL DDL & native query tương thích cả MariaDB 10.4+ và MySQL 8.
4. **Hạ tầng R2 runtime** **[Chưa xác minh]**: Cấu hình CORS/CDN cache header thực tế trên bucket public Cloudflare R2 phụ thuộc môi trường deploy ngoài repo.

---

## B. ĐỐI CHIẾU NGHIỆP VỤ (`docs/20-Social-Feed-Business-Design.md`)

| Hạng mục | Phân loại | Phân tích đối chiếu với hệ thống hiện tại |
|---|---|---|
| **Vai trò USER, STORE, ADMIN, GUEST** | **Đã rõ & có thể triển khai** | Khớp `SecurityConfig` (`CUSTOMER`, `SELLER`, `ADMIN`, `permitAll()`). `STORE` là danh tính cửa hàng suy từ tài khoản `SELLER` qua `StoreRepository.findByUserId(...)` và phải xác minh `store.status == ACTIVE && deletedAt == null`. |
| **Quyền đăng bài, sửa, xóa, xem** | **Đã rõ & có thể triển khai** | Xem công khai (`PUBLIC`). Chủ sở hữu bài viết (hoặc Seller sở hữu Store của bài `STORE`) mới được sửa/xóa; ADMIN không mạo danh USER/STORE. |
| **Reaction (6 biểu cảm)** | **Đã rõ & có thể triển khai** | `LIKE`, `LOVE`, `HAHA`, `WOW`, `SAD`, `ANGRY`. Ràng buộc `UNIQUE (post_id, user_id)` giải quyết 1 user = 1 reaction/bài, đổi hoặc gỡ reaction an toàn đồng thời. |
| **Comment & 1-level Reply** | **Cần bổ sung quyết định nghiệp vụ** | `docs/20` đề xuất MVP 1 cấp reply (`parent_comment_id`), mục 8 hỏi có giới hạn 1 cấp hay nhiều cấp. Kỹ thuật 1 cấp rất gọn với `parent_comment_id` + `root_comment_id` (hoặc tự tham chiếu 1 tầng); nhiều cấp đòi hỏi CTE/closure table. |
| **Product Tagging** | **Đã rõ & có thể triển khai** | `STORE` chỉ gắn sản phẩm thuộc `store.id` của mình; `USER`/`ADMIN` gắn bất kỳ sản phẩm hợp lệ trong Public Catalog (`ProductService.getEligiblePublicProduct`). Khi sản phẩm bị ẩn/ngừng kinh doanh, lúc hydrate trả trạng thái ẩn/ngừng bán hoặc ẩn thẻ sản phẩm mà không làm hỏng bài viết. Cần chốt thêm **số lượng sản phẩm tối đa trên 1 bài viết** (đề xuất MVP: tối đa 5). |
| **Feed mixed ranking** | **Cần bổ sung quyết định nghiệp vụ** | `docs/20` chưa chốt công thức/trọng số cụ thể giữa độ mới và tương tác, và cần lưu ý tương tác với **keyset/offset pagination** để tránh trùng hoặc sót bài khi điểm số thay đổi theo thời gian thực. |
| **Share nội bộ & link công khai** | **Cần bổ sung quyết định nghiệp vụ** | `docs/20` mục 3.7 nêu MVP chia sẻ nội bộ + link công khai + đếm lượt share, nhưng mục 8 liệt kê lại là điểm cần chốt. Về kỹ thuật: link công khai là route `/feed/posts/{postId}` trên Frontend; còn "chia sẻ nội bộ" cần chốt rõ là **repost thành bài viết mới (quote/repost)** hay **chỉ đếm lượt share + copy link** (hoặc gửi vào Chat). |
| **Moderation & Audit Log** | **Cần bổ sung quyết định nghiệp vụ** | `docs/20` mục 8 hỏi bài viết mới **hiển thị ngay (post-moderation)** hay **chờ ADMIN duyệt (pre-moderation)**. Thiết kế hiện tại của Review & Video trong SmartShop đều dùng **hiển thị ngay + Report/Hide/Unhide + Audit Log**. |
| **Media & Public Access** | **Có rủi ro cần giải quyết** | `docs/20` yêu cầu *"Không công khai media chưa được gắn vào bài viết"*. Hiện tại `MediaService.uploadMedia` trả `publicUrl` ngay khi trạng thái là `PENDING_ATTACH` với key `public/...` trên R2 public bucket **[Đã xác minh trong source code]**. Nếu `publicBucket` cho phép truy cập trực tiếp không qua signed URL, ai biết `storageKey` (UUID) đều có thể tải trước khi attach. Rủi ro thực tế là thấp vì key chứa `UUID.randomUUID()`, nhưng cần ghi nhận rõ ràng (không thể chặn 100% ở R2 public bucket nếu đã upload thẳng vào `publicBucket`, trừ khi upload vào private rồi copy sang public khi attach — vốn phát sinh chi phí/độ trễ không cần thiết cho MVP). |
| **Xóa nội dung & dữ liệu liên quan** | **Cần bổ sung quyết định nghiệp vụ** | `SOCIAL-BR-14` yêu cầu không để dữ liệu tương tác tồn tại như dữ liệu hợp lệ sau khi nội dung cha bị xóa. Cần chốt: **Soft Delete** (`deleted_at` + status `DELETED`) cho Post & Comment để giữ audit moderation log, đồng thời detach & dọn media qua `MediaLinkService.detachMedia` hay giữ media nếu bài đang bị điều tra vi phạm. |
| **Tương tác dưới danh nghĩa STORE** | **Cần bổ sung quyết định nghiệp vụ** | `docs/20` mục 2.2 cho phép STORE *"Đăng bài dưới danh nghĩa cửa hàng"* và *"Tương tác và phản hồi bình luận"*. Cần chốt: khi Seller thả reaction hoặc bình luận ở bài viết, họ tương tác với tư cách `USER` cá nhân hay có thể chọn danh tính `STORE` (như Chat `senderIdentityType`)? |
| **Giới hạn media trên 1 bài viết** | **Cần bổ sung quyết định nghiệp vụ** | `docs/20` mục 8 yêu cầu chốt số ảnh, số video, dung lượng, thời lượng. Hiện `MediaValidationService` khóa 5 MB/ảnh, 50 MB/video; `MediaLinkService` dùng giới hạn 5 ảnh + 1 video (tổng tối đa 5 tệp với `MESSAGE`) cho các entity hỗn hợp. |
| **Thông báo tương tác** | **Cần bổ sung quyết định nghiệp vụ** | SmartShop hiện chưa có module Notification chung (`modules/` không có `notification`). Đề xuất hoãn sang giai đoạn sau để không phình scope MVP. |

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
  - `SocialCommentService`: Tạo/sửa/xóa bình luận & reply 1 cấp, kiểm tra trạng thái bài viết cha.
  - `SocialShareService`: Ghi nhận lượt share hợp lệ.
  - `SocialModerationService`: Report + Admin hide/restore + audit log.
- `repository/`:
  - `SocialPostRepository`, `SocialPostProductRepository`, `SocialPostReactionRepository`, `SocialCommentRepository`, `SocialPostShareRepository`, `SocialReportRepository`, `SocialModerationLogRepository`.
- `entity/` & `dto/`:
  - Tách biệt Entity JPA và Request/Response DTO (không expose JPA entity ra Controller).

### C.2. Tích hợp với các module hiện tại
- **`user` & `store`**: Xác thực author `USER`/`ADMIN` từ `UserRepository`; với author `STORE`, backend tự resolve `StoreRepository.findByUserId(actorUserId)` và kiểm tra `StoreStatus.ACTIVE && deletedAt == null`.
- **`catalog`**: Xác minh `productId` qua `ProductService.getEligiblePublicProduct(productId)`; nếu author là `STORE`, kiểm tra thêm `product.getStore().getId().equals(authorStore.getId())`. Khi hydrate Feed/Detail, batch-load trạng thái sản phẩm, `minPrice` từ `ProductVariantRepository`, ảnh chính từ `ProductImageRepository` + `MediaLinkRepository` (tái sử dụng pattern của `VideoService`).
- **`media`**:
  - Mở rộng `MediaPurpose.SOCIAL_POST` (visibility `PUBLIC`, cho phép `IMAGE` + `VIDEO`) và `MediaEntityType.SOCIAL_POST`.
  - Gọi `MediaLinkService.attachMedia(...)` và `MediaLinkService.detachMedia(...)` trong cùng transaction ghi bài viết.

### C.3. Luồng xử lý chính & Transaction Boundaries
1. **Tạo bài viết (`@Transactional` trong `SocialPostService.createPost`)**:
   - Validate input (ít nhất phải có `content` không rỗng hoặc `mediaIds` không rỗng; độ dài `content`; giới hạn số `mediaIds` và `productIds`).
   - Resolve & verify danh tính tác giả (`USER` / `STORE` / `ADMIN`).
   - Verify toàn bộ `productIds` (tồn tại, public catalog eligible, và thuộc `storeId` nếu tác giả là `STORE`).
   - Lưu `SocialPost` (flush để lấy `postId`) + lưu `SocialPostProduct`.
   - Gọi `mediaLinkService.attachMedia(actorUserId, MediaEntityType.SOCIAL_POST, postId, attachItems)`. Nếu attach lỗi (media không thuộc user, sai purpose, đã gắn nơi khác, vượt quota) → rollback toàn bộ `SocialPost` & `SocialPostProduct`.
2. **Sửa bài viết (`@Transactional`)**:
   - Lock `SocialPost` (`SELECT ... FOR UPDATE`), kiểm tra ownership và bài viết chưa bị xóa (`status != DELETED`).
   - Cập nhật `content`, `edited_at`.
   - Đồng bộ `SocialPostProduct` (thêm/xóa tag sản phẩm).
   - Đồng bộ media: xác định `toDetach` và `toAttach` → gọi `mediaLinkService.detachMedia(...)` và `mediaLinkService.attachMedia(...)` theo thứ tự tránh vi phạm giới hạn tạm.
3. **Xóa bài viết (`@Transactional`)**:
   - Lock `SocialPost`, kiểm tra ownership (hoặc quyền xóa của tác giả).
   - Chuyển `status = DELETED`, `deleted_at = now` (Soft Delete để giữ tính toàn vẹn cho report/moderation log).
   - Detach toàn bộ `MediaLink` của bài viết qua `mediaLinkService.detachMedia(...)` (tự động đưa vào `media_delete_outbox` để xóa file trên R2).
4. **Thả cảm xúc (`@Transactional`)**:
   - Lock/kiểm tra `SocialPost` đang `PUBLISHED` (`deleted_at IS NULL`).
   - Nếu user đã có reaction với cùng `reactionType` (khi gọi toggle) hoặc gọi `DELETE`: xóa row; nếu khác `reactionType`: update; nếu chưa có: insert (kết hợp xử lý race condition `UNIQUE(post_id, user_id)`).
   - Cập nhật counter cache (nếu dùng denormalized counters trên `social_posts` cho Feed ranking) đồng bộ trong transaction hoặc tính lại an toàn.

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
   - `author_user_id` `BIGINT NOT NULL` — FK → `users(id)` (luôn ghi nhận user thực hiện dù đăng dưới danh nghĩa `STORE`)
   - `author_identity_type` `VARCHAR(20) NOT NULL` — `'USER' | 'STORE' | 'ADMIN'`
   - `author_store_id` `BIGINT NULL` — FK → `stores(id)` (`NOT NULL` khi `author_identity_type = 'STORE'`)
   - `content` `TEXT NULL` (tối đa 5000 ký tự validate ở tầng Service)
   - `status` `VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED'` — `'PUBLISHED' | 'HIDDEN' | 'DELETED'`
   - `reaction_count` `INT NOT NULL DEFAULT 0` (counter cache phục vụ Feed ranking & hiển thị nhanh)
   - `comment_count` `INT NOT NULL DEFAULT 0`
   - `share_count` `INT NOT NULL DEFAULT 0`
   - `edited_at` `DATETIME(3) NULL`
   - `deleted_at` `DATETIME(3) NULL`
   - `created_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - `updated_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)`
   - **Indexes**:
     - `idx_social_posts_feed (status, created_at, id)`
     - `idx_social_posts_author_user (author_user_id, status, created_at, id)`
     - `idx_social_posts_author_store (author_store_id, status, created_at, id)`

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

4. **`social_comments`**
   - `id` `BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `post_id` `BIGINT NOT NULL` — FK → `social_posts(id)`
   - `parent_comment_id` `BIGINT NULL` — FK → `social_comments(id)` (reply 1 cấp)
   - `author_user_id` `BIGINT NOT NULL` — FK → `users(id)`
   - `author_identity_type` `VARCHAR(20) NOT NULL DEFAULT 'USER'` — `'USER' | 'STORE' | 'ADMIN'`
   - `author_store_id` `BIGINT NULL` — FK → `stores(id)`
   - `content` `VARCHAR(2000) NOT NULL`
   - `status` `VARCHAR(20) NOT NULL DEFAULT 'VISIBLE'` — `'VISIBLE' | 'HIDDEN' | 'DELETED'`
   - `edited_at` `DATETIME(3) NULL`
   - `deleted_at` `DATETIME(3) NULL`
   - `created_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - `updated_at` `DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)`
   - **Indexes**:
     - `idx_social_comments_post_parent_created (post_id, parent_comment_id, status, created_at, id)`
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

### D.3. Xử lý xóa bài viết, bình luận và media
- **Xóa bài viết**: Soft delete (`status = 'DELETED'`, `deleted_at = now`). Không cho phép thêm reaction/comment/share mới vào bài `DELETED` hoặc `HIDDEN`; các endpoint công khai loại bỏ bài viết `DELETED`/`HIDDEN`. Reaction/comment cũ vẫn giữ nguyên trong DB phục vụ audit nhưng không xuất hiện công khai (`SOCIAL-BR-14`).
- **Xóa bình luận**:
  - Nếu là comment gốc đang có reply `VISIBLE`: soft delete (`status = 'DELETED'`, `deleted_at = now`), giảm `social_posts.comment_count` tương ứng (hoặc ẩn cả reply con — cần chốt ở mục J).
  - Nếu là reply: soft delete (`status = 'DELETED'`), giảm `comment_count`.
- **Media**: Gọi `MediaLinkService.detachMedia(...)` khi sửa (gỡ media) hoặc xóa bài viết. Với ADMIN `HIDE` (tạm ẩn chờ khiếu nại), **không** xóa media khỏi R2 để có thể `RESTORE` nguyên vẹn.

---

## E. THIẾT KẾ API SƠ BỘ (`/api/v1/social/...`) **[Đề xuất mới]**

Tất cả endpoint trả về `ApiResponse<T>` theo chuẩn dự án.

| # | Method | URL | Mục đích | Auth / Authz | Request / Query | Response (`data`) | Validation & Lỗi nghiệp vụ chính |
|---|---|---|---|---|---|---|---|
| 1 | `GET` | `/api/v1/social/feed` | Lấy danh sách bài viết công khai (mixed ranking) | `permitAll()` (optional JWT để trả `myReaction`) | `?page=0&size=10&sort=RANKED\|LATEST` | `Page<SocialPostResponse>` | `size` bounded `[1..20]`, `page >= 0`; `400 INVALID_PAGE_SIZE` |
| 2 | `GET` | `/api/v1/social/posts/{postId}` | Xem chi tiết 1 bài viết công khai | `permitAll()` (optional JWT) | Path `postId` | `SocialPostResponse` | Trả `404 POST_NOT_FOUND` nếu `HIDDEN`/`DELETED` (trừ ADMIN xem kiểm duyệt ở endpoint admin) |
| 3 | `GET` | `/api/v1/social/posts/me` | Danh sách bài viết của user/store hiện tại | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `?identityType=USER\|STORE&page=0&size=10` | `Page<SocialPostResponse>` | Nếu `STORE` mà user không có Store active → `403 STORE_NOT_FOUND_OR_INACTIVE` |
| 4 | `POST` | `/api/v1/social/posts` | Tạo bài viết mới | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ authorIdentityType, content, mediaIds[], productIds[] }` | `201` `SocialPostResponse` | Phải có `content` hoặc `mediaIds`; `content <= 5000`; media phải `PENDING_ATTACH` & thuộc user; `STORE` chỉ gắn SP thuộc Store của mình (`403 PRODUCT_NOT_OWNED_BY_STORE`); SP không active → `404/400` |
| 5 | `PUT` | `/api/v1/social/posts/{postId}` | Chỉnh sửa bài viết | Authenticated (Author / Store Owner) | `{ content, mediaIds[], productIds[] }` | `SocialPostResponse` | Không phải chủ sở hữu → `403 ACCESS_DENIED`; bài đã xóa → `404 POST_NOT_FOUND`; không cho đổi `authorIdentityType` |
| 6 | `DELETE` | `/api/v1/social/posts/{postId}` | Xóa bài viết (soft delete + detach media) | Authenticated (Author / Store Owner) | Path `postId` | `ApiResponse<Void>` | Không phải chủ sở hữu → `403 ACCESS_DENIED` |
| 7 | `PUT` | `/api/v1/social/posts/{postId}/reaction` | Đặt hoặc đổi reaction | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ reactionType: "LIKE\|LOVE\|..." }` | `SocialReactionSummaryResponse` | Bài `HIDDEN`/`DELETED` → `404 POST_NOT_FOUND`; `reactionType` invalid → `400 VALIDATION_ERROR` |
| 8 | `DELETE` | `/api/v1/social/posts/{postId}/reaction` | Gỡ reaction của mình | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | Path `postId` | `SocialReactionSummaryResponse` | Idempotent nếu chưa có reaction |
| 9 | `GET` | `/api/v1/social/posts/{postId}/comments` | Lấy bình luận gốc (kèm preview/count reply) | `permitAll()` | `?page=0&size=10` | `Page<SocialCommentResponse>` | Bài `HIDDEN`/`DELETED` → `404 POST_NOT_FOUND` |
| 10 | `GET` | `/api/v1/social/comments/{commentId}/replies` | Lấy danh sách reply của 1 bình luận gốc | `permitAll()` | `?page=0&size=10` | `Page<SocialCommentResponse>` | Comment không thuộc bài `PUBLISHED` hoặc đã xóa → `404 COMMENT_NOT_FOUND` |
| 11 | `POST` | `/api/v1/social/posts/{postId}/comments` | Tạo bình luận hoặc reply 1 cấp | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ content, parentCommentId?, authorIdentityType? }` | `201` `SocialCommentResponse` | `content` blank hoặc `> 2000` → `400`; `parentCommentId` phải thuộc cùng `postId` và chính nó phải có `parent_comment_id IS NULL` (`400 NESTED_REPLY_NOT_ALLOWED`) |
| 12 | `PUT` | `/api/v1/social/comments/{commentId}` | Sửa bình luận của mình | Authenticated (Comment Author) | `{ content }` | `SocialCommentResponse` | Không phải tác giả → `403 ACCESS_DENIED` |
| 13 | `DELETE` | `/api/v1/social/comments/{commentId}` | Xóa bình luận của mình | Authenticated (Comment Author) | Path `commentId` | `ApiResponse<Void>` | Không phải tác giả → `403 ACCESS_DENIED` |
| 14 | `POST` | `/api/v1/social/posts/{postId}/shares` | Ghi nhận chia sẻ nội bộ / copy link | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ channel?: "INTERNAL_LINK" }` | `{ shareCount }` | Bài không `PUBLISHED` → `404 POST_NOT_FOUND` |
| 15 | `POST` | `/api/v1/social/reports` | Báo cáo bài viết / bình luận vi phạm | Authenticated (`CUSTOMER\|SELLER\|ADMIN`) | `{ targetType, targetId, reasonCode, reasonDetail? }` | `201` `SocialReportResponse` | Không được report nội dung của chính mình (`400 CANNOT_REPORT_OWN_CONTENT`); trùng reporter → `409 DUPLICATE_REPORT` |
| 16 | `GET` | `/api/v1/admin/social/reports` | Danh sách báo cáo chờ/đã xử lý | `ROLE_ADMIN` | `?status=PENDING&page=0&size=20` | `Page<SocialReportResponse>` | `403` nếu không phải ADMIN |
| 17 | `POST` | `/api/v1/admin/social/reports/{reportId}/handle` | Xử lý báo cáo (ẩn hoặc bỏ qua) | `ROLE_ADMIN` | `{ action: "RESOLVE_HIDE\|DISMISS", note }` | `SocialReportResponse` | Bắt buộc có `note`/lý do; ghi `social_moderation_logs` |
| 18 | `POST` | `/api/v1/admin/social/posts/{postId}/moderate` | Ẩn hoặc khôi phục trực tiếp bài viết | `ROLE_ADMIN` | `{ action: "HIDE\|RESTORE", reason }` | `SocialPostResponse` | Không ẩn/khôi phục bài đã `DELETED` (`409`); ghi `social_moderation_logs` |
| 19 | `POST` | `/api/v1/admin/social/comments/{commentId}/moderate` | Ẩn hoặc khôi phục bình luận | `ROLE_ADMIN` | `{ action: "HIDE\|RESTORE", reason }` | `SocialCommentResponse` | Ghi `social_moderation_logs` |

---

## F. TÍCH HỢP MEDIA VÀ PRODUCT

### F.1. Media Integration
1. **Upload & Attach**:
   - Dùng trực tiếp `POST /api/v1/media/upload?purpose=SOCIAL_POST` ([MediaController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/controller/MediaController.java)).
   - `MediaValidationService.resolveVisibility(MediaPurpose.SOCIAL_POST)` trả `MediaVisibility.PUBLIC` (tương tự `PRODUCT_REVIEW`, `STORE_REVIEW`, `VIDEO_SHOPPING`).
   - `MediaValidationService.validatePurposeCompatibility(...)` cho phép `IMAGE` (JPG/PNG/WebP ≤ 5 MB) và `VIDEO` (MP4/WebM ≤ 50 MB).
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
   - Nếu user gỡ ảnh/video lúc sửa hoặc xóa bài viết: `MediaLinkService.detachMedia(...)` xóa `media_links`, chuyển `MediaFile.status = PENDING_DELETE` và ghi `media_delete_outbox` để `MediaDeleteOutboxJob` xóa file trên R2.

### F.2. Product Integration
1. **Tìm kiếm sản phẩm để gắn**: Tái sử dụng `GET /api/v1/products/search` (đối với USER/ADMIN) hoặc endpoint sản phẩm của Seller (`GET /api/v1/seller/products?status=ACTIVE` đối với STORE).
2. **Xác minh sản phẩm & Store ownership**:
   - Với mỗi `productId` gửi lên, gọi `ProductService.getEligiblePublicProduct(productId)` để bảo đảm sản phẩm đang `ACTIVE`, chưa bị xóa, Store đang `ACTIVE` và Category đang `ACTIVE`.
   - Nếu tác giả đăng dưới danh nghĩa `STORE`: kiểm tra thêm `product.getStore().getId().equals(authorStore.getId())`.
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

### G.2. Phân trang, Index, Truy vấn và Chống N+1
1. **Hạn chế của công thức ranking động với phân trang**:
   - Nếu chạy `ORDER BY score DESC` trên toàn bộ bảng `social_posts`, khi bảng lớn (>100k dòng) sẽ phải filesort toàn bộ bảng, và khi tương tác tăng giữa lúc user cuộn trang có thể bị lệch trang.
   - **Giải pháp MVP thực tế**:
     - **Cửa sổ thời gian (Time-window candidate)**: Chỉ tính ranking trên các bài viết `PUBLISHED` trong N ngày gần nhất (ví dụ 30 ngày gần nhất) hoặc dùng tab/filter `?sort=RANKED` (mặc định) và `?sort=LATEST` (keyset/index `(status, created_at, id)` thuần túy).
     - Giới hạn `size` tối đa `20` (mặc định `10`) giống `VideoService`.
2. **Chống N+1 khi hydrate Feed** (áp dụng triệt để pattern `VideoService.hydrateVideos`):
   - Query 1: Lấy danh sách `postIds` theo trang (`Page<SocialPost>`).
   - Query 2: Batch-load tác giả (`users`, `stores`) qua `JOIN FETCH` hoặc `IN (...)`.
   - Query 3: Batch-load media qua `MediaLinkRepository.findEntityMediaLinksByEntityIds(MediaEntityType.SOCIAL_POST, postIds, ...)`.
   - Query 4: Batch-load `social_post_products` + `products` + `minPrices` (`ProductVariantRepository.findByProductIdInAndStatus`) + `primaryImages`.
   - Query 5: Nếu user đã đăng nhập, batch-load `myReaction` qua `SocialPostReactionRepository.findByUserIdAndPostIdIn(viewerUserId, postIds)`.
   - Query 6: Batch-load breakdown số reaction theo loại (`GROUP BY post_id, reaction_type`) cho `postIds` của trang hiện tại.
   - **Không** load danh sách comment khi tải Feed; comment chỉ tải lazy khi user mở chi tiết/bấm xem bình luận (`GET /posts/{postId}/comments`).

---

## H. BẢO MẬT VÀ KIỂM THỬ

1. **IDOR (Insecure Direct Object Reference)**:
   - Sửa/xóa bài viết, sửa/xóa bình luận, attach/detach media đều phải kiểm tra `actorUserId` khớp với chủ sở hữu tài nguyên trong DB (không tin `userId`/`storeId` từ body).
   - Truy cập chi tiết bài viết hoặc bình luận của bài `HIDDEN`/`DELETED` qua URL trực tiếp phải trả `404 POST_NOT_FOUND` (trừ endpoint `/api/v1/admin/social/...` có `@PreAuthorize`/URL role `ADMIN`).
2. **XSS (Cross-Site Scripting)**:
   - Backend validate độ dài, chuẩn hóa control characters; Frontend React mặc định escape text khi render `{post.content}` và `{comment.content}` (tuyệt đối không dùng `dangerouslySetInnerHTML` hoặc render Markdown thô không sanitize cho nội dung Social).
3. **Upload file độc hại**:
   - Đã được bảo vệ bởi `MediaValidationService` (đọc 64 byte magic header, kiểm tra MIME thực tế khớp declared MIME, sanitize filename, giới hạn 5 MB ảnh / 50 MB video, lưu key UUID trên R2).
4. **Spam & Rate Limiting**:
   - Hiện repo **chưa có** rate limiter chung **[Đã xác minh trong source code]**. Cần thiết lập rate limit ở tầng Filter/Bucket4j hoặc Nginx/API Gateway cho `POST /social/posts`, `POST /social/posts/{id}/comments`, `POST /social/reports`, `POST /media/upload` (và chống double-submit ở Frontend).
5. **Authorization**:
   - Guest chỉ gọi được `GET /feed`, `GET /posts/{id}`, `GET /posts/{id}/comments`, `GET /comments/{id}/replies`. Mọi hành động ghi trả `401 Unauthorized` nếu chưa đăng nhập.
   - `STORE` identity chỉ hợp lệ khi tài khoản có role `SELLER` và có `Store` đang `ACTIVE`.
6. **Transaction Consistency**:
   - Tạo/sửa/xóa bài viết + attach/detach media nằm trong cùng `@Transactional`.
   - Reaction dùng `UNIQUE(post_id, user_id)` + lock/xử lý `DataIntegrityViolationException` trong transaction riêng hoặc lock dòng `social_posts` để counter `reaction_count` không bị lệch khi 2 request đồng thời.
   - Tương tự, `comment_count` và `share_count` cập nhật nguyên tử (`UPDATE social_posts SET comment_count = comment_count + 1 WHERE id = :id`) để tránh lost update.
7. **Kế hoạch kiểm thử bắt buộc**:
   - **Integration tests**: Phân quyền Guest/USER/STORE/ADMIN; tạo bài viết kèm nhiều ảnh/video + nhiều sản phẩm; STORE gắn sản phẩm của Store khác bị từ chối `403`; sản phẩm ẩn/ngừng bán vẫn hiển thị bài viết an toàn; Reaction toggle/đổi/xóa đồng thời; Reply 1 cấp & từ chối reply cấp 2; Soft delete bài viết detach media sang `media_delete_outbox`; Report trùng bị chặn `409`; Admin Hide/Restore ghi audit log và ẩn bài khỏi Feed công khai.
   - **Security tests**: IDOR media (`mediaId` của user khác), IDOR edit/delete post/comment, giả mạo `authorIdentityType = STORE` khi không phải Seller active.

---

## I. LỘ TRÌNH TRIỂN KHAI ĐỀ XUẤT

| Giai đoạn | Nội dung chính | Phụ thuộc | Tiêu chí nghiệm thu chính |
|---|---|---|---|
| **SOCIAL-01: Schema & Post Core** | Flyway `V14__add_social_feed.sql`; Entity/Repo; CRUD `SocialPost` (chưa gồm media/product phức tạp hoặc ghép sẵn core); Feed `LATEST` | Đã chốt quyết định mục J | Migration sạch trên MariaDB; CRUD đúng quyền `USER`/`STORE`/`ADMIN`; Guest xem được Feed công khai; Integration test pass |
| **SOCIAL-02: Media Integration** | Mở rộng `MediaPurpose.SOCIAL_POST` & `MediaEntityType.SOCIAL_POST` trong `MediaValidationService` & `MediaLinkService`; gắn/gỡ/dọn media khi tạo/sửa/xóa bài | SOCIAL-01 | Upload ảnh/video qua `/api/v1/media/upload`, attach thành công, từ chối media người khác, xóa bài đẩy media vào `media_delete_outbox` |
| **SOCIAL-03: Reaction & Comment** | Reaction 6 biểu cảm + counter; Comment & Reply 1 cấp + sửa/xóa bình luận | SOCIAL-01 | `UNIQUE(post_id, user_id)` không trùng khi đồng thời; không bình luận được vào bài `HIDDEN`/`DELETED`; chặn reply cấp 2 |
| **SOCIAL-04: Product Tagging & Feed Ranking** | `social_post_products`, kiểm tra Catalog & Store ownership, xử lý sản phẩm không khả dụng, áp dụng thuật toán `RANKED` Feed | SOCIAL-01, SOCIAL-02 | `STORE` bị chặn gắn SP Store khác; không N+1 khi hydrate Feed; bài mới & bài tương tác cao xếp hạng hợp lý |
| **SOCIAL-05: Share, Report & Moderation** | `social_post_shares`, `social_reports`, `social_moderation_logs`, Admin Hide/Restore & xử lý report | SOCIAL-01, SOCIAL-03 | Report trùng trả `409`; bài/bình luận `HIDDEN` biến mất khỏi Feed; Admin log ghi đủ actor, time, reason |
| **SOCIAL-06: Frontend UI & E2E Verification** | Trang Feed, composer đăng bài (preview media + chọn SP), reaction bar, comment/reply drawer, trang chi tiết `/feed/posts/{id}`, Admin moderation UI | SOCIAL-01..05 | `oxlint` 0 errors, `vite build` pass, responsive Desktop/Mobile, kiểm thử đầy đủ security & concurrency |

---

## J. CÁC CÂU HỎI CẦN NGƯỜI DÙNG QUYẾT ĐỊNH

| # | Điểm chưa chốt | Phương án đề xuất (Recommended) | Các phương án khác | Ưu / Nhược điểm & Tác động kỹ thuật |
|---|---|---|---|---|
| 1 | **Số lượng media tối đa trên 1 bài viết** (`docs/20` mục 8.2) | Tối đa **5 ảnh + 1 video (tổng tối đa 5 tệp)** giống quy chuẩn `CHAT_MEDIA`/`PRODUCT_REVIEW` hiện có trong `MediaLinkService`; ảnh ≤ 5 MB, video ≤ 50 MB | Cho phép tối đa 10 ảnh + 1 video; hoặc chỉ 1 video riêng | Dùng ngưỡng 5 tệp tái sử dụng ngay UI preview strip & giới hạn R2 hiện tại; nâng lên 10 ảnh dễ hơn nếu chỉ đổi `maxAllowedForPurposeAndType` |
| 2 | **Giới hạn thời lượng video** (`docs/20` mục 8.2) | MVP **giới hạn theo dung lượng 50 MB** ở Backend (đã có sẵn) + kiểm tra **duration ≤ 60s** ở Frontend bằng HTML5 `<video>` metadata trước khi upload | Tích hợp `ffprobe` / thư viện parse MP4/WebM ở Backend | Backend hiện chưa có `ffprobe` (`MediaValidationService` chỉ đọc 64 byte header). Chốt theo dung lượng 50 MB + check client giúp không cần cài thêm binary ngoài hệ thống |
| 3 | **Số lượng sản phẩm tối đa gắn trên 1 bài viết** | Tối đa **5 sản phẩm** trên 1 bài viết | Tối đa 1 sản phẩm (như Video Shopping) hoặc không giới hạn | Tối đa 5 sản phẩm vừa đủ cho bài review/mix-match, vừa giữ payload Feed gọn và kiểm soát truy vấn hydrate |
| 4 | **Độ sâu bình luận (Reply)** (`docs/20` mục 8.3) | **1 cấp reply** (`parent_comment_id` trỏ tới comment gốc; không cho reply của reply) | Nhiều cấp (lồng vô hạn) | 1 cấp dễ phân trang (`GET /comments/{id}/replies`), UX rõ ràng trên mobile, không cần recursive CTE trên MariaDB |
| 5 | **Cơ chế Share** (`docs/20` mục 8.4) | **Copy link công khai (`/feed/posts/{postId}`) + ghi nhận lượt share (`share_count`)** cho MVP | Làm thêm **Repost** (đăng lại bài viết của người khác lên tường mình như Facebook) | Copy link + đếm share cực gọn; Repost phát sinh thêm UI nested post card và bài toán xử lý khi bài gốc bị ẩn/xóa |
| 6 | **Danh tính khi tương tác (Reaction / Comment) của Seller** | Người dùng luôn reaction/comment bằng **danh tính cá nhân (`USER`)**, ngoại trừ khi **đăng bài dưới danh nghĩa `STORE`** hoặc **chủ Store trả lời bình luận trên chính bài của Store** có thể gắn badge "Cửa hàng" | Cho phép chọn `USER` / `STORE` ở mọi bình luận & reaction trên toàn bộ Feed | Giữ đơn giản cho `uk_social_reaction_post_user (post_id, user_id)` (1 tài khoản = 1 reaction/bài, tránh 1 Seller vừa like bằng USER vừa like bằng STORE) |
| 7 | **Chế độ kiểm duyệt bài viết mới** (`docs/20` mục 8.5) | **Hiển thị ngay (Post-moderation)** kết hợp Report + Admin Hide/Restore (giống `Review` & `Video`) | Chờ Admin duyệt trước (`Pre-moderation`: `PENDING_REVIEW`) | Post-moderation giúp trải nghiệm Social Feed tức thì; Pre-moderation làm chậm tương tác và tăng tải cho Admin |
| 8 | **Công thức & tùy chọn sắp xếp Feed** (`docs/20` mục 8.1) | Mặc định **`RANKED`** ($\frac{\text{EngagementScore}}{(\text{AgeHours}+2)^{1.5}}$ trên cửa sổ 30 ngày gần nhất) kèm tab chuyển sang **`LATEST`** | Chỉ `LATEST` hoặc dùng cron tính điểm định kỳ | Kết hợp `RANKED` + `LATEST` đáp ứng đúng `SOCIAL-BR-12` mà vẫn đơn giản, không cần Redis/cron phức tạp cho MVP |
| 9 | **Xử lý khi xóa bài viết / bình luận có reply** (`docs/20` mục 8.6) | **Soft Delete** (`DELETED`) giữ record phục vụ audit log; bài viết `DELETED` detach media khỏi R2; comment gốc bị xóa nếu có reply thì ẩn cả cụm (hoặc hiển thị placeholder *"Bình luận đã bị xóa"*) | Hard Delete (mất dấu vết moderation) | Soft Delete đáp ứng `SOCIAL-BR-14` và yêu cầu không làm mất dữ liệu kiểm toán |
| 10 | **Thông báo tương tác (Notification)** (`docs/20` mục 8.7) | **Để giai đoạn sau** (ngoài phạm vi Social Feed MVP) | Xây dựng thêm bảng `notifications` + polling ngay trong Social | SmartShop chưa có module Notification chung; hoãn lại giúp tập trung hoàn thiện Social Feed ổn định trước |

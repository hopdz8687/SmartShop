# ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN

- **Task ID:** `ADMIN-CONTENT-01`
- **Loại task:** Audit & Master Design Only (không sửa source code, không tạo migration)
- **Trạng thái:** `AWAITING PO REVIEW`
- **Branch đối chiếu:** `main` (migration mới nhất hiện có: `V23__add_google_sub_to_users.sql`)
- **Ngày lập:** 2026-12-08

> **Quy ước nhãn bằng chứng trong tài liệu:**
> - `[Đã xác minh từ source code]`: Đọc trực tiếp từ mã nguồn trên branch `main`.
> - `[Chỉ được xác định từ tài liệu]`: Ghi nhận từ `docs/*`, chưa có hoặc khác với code hiện tại.
> - `[Đề xuất thiết kế]`: Phương án kiến trúc/thiết kế đề xuất, chưa triển khai.
> - `[Chưa đủ thông tin, cần xác minh]`: Điểm còn thiếu dữ liệu thực tế cần kiểm tra thêm.
> - `[Cần Project Owner phê duyệt]`: Quyết định nghiệp vụ/schema/UX cần PO chốt trước khi code.

---

## 1. Mục tiêu và phạm vi

### 1.1. Mục tiêu nghiệp vụ
Xây dựng thiết kế tổng thể cho khu vực **Quản trị nội dung cấp ADMIN (Admin Content Management)** trên nền tảng SmartShop, bao gồm 4 trụ cột:
1. **Quản lý Bảng tin (Social Feed Management):** Xem toàn bộ bài đăng/bình luận hệ thống, tìm kiếm/lọc/phân trang, xem chi tiết (tác giả, Media, bình luận), xóa bài đăng/bình luận, điều chỉnh thứ tự ưu tiên, theo dõi lịch sử thao tác quản trị.
2. **Quản lý Sản phẩm & Đánh giá (Product & Review Management):** Xem toàn bộ sản phẩm hệ thống, tìm kiếm/lọc/phân trang, xem chi tiết (Seller, Store, hình ảnh, biến thể), xóa sản phẩm, xóa đánh giá sản phẩm, điều chỉnh thứ tự ưu tiên sản phẩm, theo dõi lịch sử thao tác quản trị.
3. **Quản lý Video ngắn (Short Video Management):** Xem toàn bộ video hệ thống, tìm kiếm/lọc/phân trang, xem chi tiết (người đăng, Media, bình luận), xóa video/bình luận video, điều chỉnh thứ tự ưu tiên video, theo dõi lịch sử thao tác quản trị.
4. **Tận dụng nền tảng Media Storage đã triển khai (`/admin/media-storage`):** Mọi thao tác xóa nội dung nghiệp vụ phải tích hợp an toàn với `MediaLinkService`, `MediaReferenceSafetyService`, `MediaDeleteOutboxService` và Pre-Delete Verification Gate trước khi xóa vật lý trên Cloudflare R2.

### 1.2. Phạm vi của task `ADMIN-CONTENT-01`
- `[Đã xác minh từ source code]` Chỉ audit và thiết kế tài liệu tổng thể; tuyệt đối không sửa Java, SQL, React, CSS, cấu hình, test, không tạo Flyway migration, không thêm dependency, không commit/push Git.
- Không xây dựng lại module Media Storage; giữ nguyên các quy tắc an toàn R2 đã nghiệm thu.

---

## 2. Hiện trạng kiến trúc và source code

### 2.1. Kiến trúc tổng thể
- `[Đã xác minh từ source code]` **Backend:** Java 21, Spring Boot (Modular Monolith + Layered Architecture), Spring Security + JWT, Spring Data JPA/Hibernate (`ddl-auto=none`), Flyway (`V1`–`V23`), MariaDB/MySQL, AWS SDK S3 cho Cloudflare R2.
- `[Đã xác minh từ source code]` **Frontend:** React 19, Vite 8, Tailwind CSS v4, shadcn/ui, TanStack Query v5, React Router v7, React Hook Form + Zod, Axios (`apiClient`), Lucide React.
- `[Đã xác minh từ source code]` **Bảo mật URL (`backend/src/main/java/com/smartshop/security/SecurityConfig.java`):**
  - `/api/v1/admin/**` yêu cầu `hasRole("ADMIN")`.
  - Các controller Admin hiện đại dùng thêm `@PreAuthorize("hasRole('ADMIN')")` ở mức class (`AdminSocialModerationController`, `AdminReviewModerationController`, `AdminMediaController`). Riêng `AdminProductController` và `AdminCategoryController` dựa vào `SecurityConfig` và chưa gắn `@PreAuthorize`.
- `[Đã xác minh từ source code]` **Audit log cấp hệ thống:** Không có bảng/entity `AuditLog` hay `AdminAuditLog` dùng chung. Hiện tại:
  - Social có `social_moderation_logs` (`SocialModerationLog`).
  - Review có `review_moderation_logs` (`ReviewModerationLog`).
  - Media có SLF4J structured log (`ADMIN_MEDIA_OUTBOX_RETRY`).
  - Product và Video chưa có bảng audit log.

### 2.2. Hiện trạng Social Feed (`com.smartshop.modules.social`)
- `[Đã xác minh từ source code]` **Backend Controller:** `AdminSocialModerationController` (`/api/v1/admin/social`, `@PreAuthorize("hasRole('ADMIN')")`) đã có 5 endpoints:
  - `GET /api/v1/admin/social/reports` (`status?`, `page`, `size`) -> `Page<AdminSocialReportResponse>` (kèm `SocialReportTargetPreview`).
  - `POST /api/v1/admin/social/reports/{reportId}/handle` (`RESOLVE_HIDE` | `DISMISS`, `note`).
  - `POST /api/v1/admin/social/posts/{postId}/moderate` (`HIDE` | `RESTORE`, `reason`).
  - `POST /api/v1/admin/social/comments/{commentId}/moderate` (`HIDE` | `RESTORE`, `reason`).
  - `GET /api/v1/admin/social/moderation-logs` (`targetType?`, `targetId?`, `actorUserId?`, `page`, `size`).
- `[Đã xác minh từ source code]` **Entities & Enums:**
  - `SocialPost` (`social_posts`): `id`, `authorUser`, `content`, `status` (`SocialPostStatus`: `PUBLISHED`, `HIDDEN`, `DELETED`), `reactionCount`, `commentCount`, `shareCount`, `editedAt`, `deletedAt`, `createdAt`, `updatedAt`.
  - `SocialComment` (`social_comments`): `id`, `post`, `rootCommentId`, `parentCommentId`, `depth`, `authorUser`, `content`, `status` (`SocialCommentStatus`: `VISIBLE`, `HIDDEN`, `DELETED`), `hiddenByLogId`, `editedAt`, `deletedAt`, `createdAt`, `updatedAt`.
  - `SocialReport` (`social_reports`): `PENDING`, `RESOLVED_HIDDEN`, `DISMISSED`.
  - `SocialModerationLog` (`social_moderation_logs`): `SocialModerationAction` (`HIDE`, `RESTORE`, `RESOLVE_REPORT_HIDE`, `DISMISS_REPORT`).
- `[Đã xác minh từ source code]` **Luồng xóa hiện tại (chỉ tác giả):**
  - `SocialPostService.deletePost`: kiểm tra `post.authorUser.id == actorUserId` (`403 ACCESS_DENIED` nếu khác). Khóa `SocialPost` -> khóa toàn bộ `SocialComment` IDs (`ORDER BY id ASC`) -> gọi `mediaLinkService.detachAllMediaForCascadeCleanup(SOCIAL_POST, ...)` và `detachAllMediaForCascadeCleanup(SOCIAL_COMMENT, ...)` -> chuyển `SocialPost.status = DELETED`, `deletedAt = now`. Báo cáo và moderation log được giữ nguyên.
  - `SocialCommentService.deleteComment`: kiểm tra `target.authorUser.id == actorUserId`. Khóa `SocialPost` -> khóa target `SocialComment` -> khóa toàn bộ cây `rootCommentId` (`ORDER BY id ASC`). Thu thập subtree chưa `DELETED` bằng BFS -> gọi `detachAllMediaForCascadeCleanup(SOCIAL_COMMENT, deletedCommentIds)` -> đánh dấu `DELETED`, xóa `hiddenByLogId = null`, trừ `post.commentCount` đúng theo số node trước đó đang `VISIBLE` (không trừ trùng node đã `HIDDEN`).
- `[Đã xác minh từ source code]` **Frontend hiện tại:**
  - `frontend/src/features/social/api/adminSocialApi.js`, `hooks/useAdminSocialModeration.js`, `pages/AdminSocialModerationPage.jsx` và 5 component `AdminSocial*` đã được triển khai đầy đủ cho **Báo cáo** và **Nhật ký kiểm duyệt**, gắn vào route `/admin/social` trong `AppRouter.jsx` và menu `Kiểm duyệt Social` trong `navigationConfig.js`.
  - File `frontend/src/features/social/pages/SocialRoutePlaceholders.jsx` vẫn còn tồn tại nhưng không còn được import ở bất kỳ đâu (dead code).
  - `[Chỉ được xác định từ tài liệu]` `docs/28-Social-Admin-Moderation-Frontend-Implementation-Plan.md` (§11) ghi nhận chưa có endpoint liệt kê toàn bộ bài đăng/bình luận cho Admin; header tài liệu vẫn ghi `Status: Analysis completed` dù frontend moderation đã code xong.

### 2.3. Hiện trạng Product, Catalog & Review (`catalog`, `review`)
- `[Đã xác minh từ source code]` **Backend Product (`AdminProductController`, `/api/v1/admin/products`):**
  - `GET /api/v1/admin/products` (`status?`, `storeId?`, `categoryId?`, `Pageable`): lọc `p.deletedAt IS NULL`, sắp xếp cố định `p.createdAt DESC`. Không có tham số `keyword`/search.
  - `PUT /api/v1/admin/products/{id}/status`: cập nhật `ProductStatus` (`DRAFT`, `PENDING`, `ACTIVE`, `REJECTED`, `INACTIVE`), không lưu lý do hay audit log.
  - Không có `GET /api/v1/admin/products/{id}` (chi tiết cho Admin, kể cả sản phẩm chưa `ACTIVE`) và không có `DELETE /api/v1/admin/products/{id}`.
  - Xóa sản phẩm hiện chỉ có ở `SellerProductController` (`DELETE /api/v1/seller/products/{id}`) -> gọi `ProductService.deleteProduct`: **soft delete** (`deletedAt = now`, `status = INACTIVE`).
  - Ràng buộc dữ liệu đơn hàng (`OrderItem`): `order_items` có FK bắt buộc `fk_order_items_variant -> product_variants` và cột snapshot `product_name`, `product_image`, `variant_description`, `sku`, `unit_price`. Vì vậy **không thể hard delete** `Product` hoặc `ProductVariant` đã phát sinh đơn hàng.
- `[Đã xác minh từ source code]` **Backend Review (`AdminReviewModerationController`, `/api/v1/admin/reviews`, `@PreAuthorize("hasRole('ADMIN')")`):**
  - `GET /api/v1/admin/reviews/reports`
  - `PUT /api/v1/admin/reviews/reports/{reportId}` (`RESOLVE_HIDE` | `DISMISS`)
  - `PUT /api/v1/admin/reviews/{reviewType}/{reviewId}/moderation` (`HIDE` | `UNHIDE`)
  - Admin chỉ có `HIDE`/`UNHIDE` (`ReviewStatus`: `VISIBLE`, `HIDDEN`), không có endpoint xóa đánh giá hay endpoint liệt kê toàn bộ review / `ReviewModerationLog`.
  - Customer tự xóa (`CustomerReviewController` -> `ProductReviewService.deleteProductReview`): detach `MediaLink` (`PRODUCT_REVIEW` / `STORE_REVIEW`), xóa `ReviewReply` & `ReviewReport` (giữ `ReviewModerationLog` với `report_id` `ON DELETE SET NULL`), hard delete row review.
- `[Đã xác minh từ source code]` **Frontend Product & Review:**
  - Chưa có `AdminProductsPage`, chưa có route `/admin/products`, chưa có hàm `/admin/products` trong `catalogApi.js`, chưa có mục menu Quản lý Sản phẩm trong `navigationConfig.js`.
  - `AdminReviewModerationPage.jsx` (`/admin/reviews`) đã có giao diện xử lý báo cáo và `HIDE`/`UNHIDE` từ báo cáo, nhưng thiếu danh sách tất cả review/lịch sử moderation log (UI hiện có banner ghi chú backend chưa cung cấp).

### 2.4. Hiện trạng Short Video (`com.smartshop.modules.video`)
- `[Đã xác minh từ source code]` **Backend:** Chỉ có `VideoController` (`/api/v1`) cho public và `CUSTOMER`/`SELLER`. **Chưa có `AdminVideoController` hay bất kỳ endpoint `/api/v1/admin/videos/**` nào.**
- `[Đã xác minh từ source code]` **Entities & Schema (`V9`, `V15`):**
  - `Video` (`videos`): `id`, `user`, `product` (nullable), `caption`, `createdAt`, `updatedAt`. **Không có `status`, không có `deletedAt`, không có `viewCount`, không có `video_reports`.**
  - `VideoComment` (`video_comments`): `id`, `video`, `user`, `parentCommentId`, `depth` (`0` hoặc `1`), `content`, `createdAt`, `updatedAt`. Không có `status` hay `deletedAt`.
  - `VideoLike`, `VideoCommentLike`.
- `[Đã xác minh từ source code]` **Luồng xóa hiện tại (chỉ tác giả):**
  - `VideoService.deleteVideo(actorUserId, videoId)`: khóa video, kiểm tra `video.user.id == actorUserId`. Gọi `mediaLinkService.detachMedia(actorUserId, VIDEO, videoId, mediaIds)` (**lưu ý:** `detachMedia` khóa và kiểm tra lại ownership `actorUserId` nên **Admin không thể gọi trực tiếp hàm này**), sau đó gọi `detachAllMediaForCascadeCleanup(VIDEO_COMMENT, commentIds)` rồi **hard delete** toàn bộ `video_likes`, `video_comment_likes`, replies, root comments, và `videos`.
  - `VideoInteractionService.deleteComment(userId, videoId, commentId)`: kiểm tra `comment.user.id == userId`, nếu là comment gốc thì khóa thêm toàn bộ replies, gọi `detachAllMediaForCascadeCleanup(VIDEO_COMMENT, commentIdsToDelete)`, xóa `video_comment_likes`, xóa replies, xóa comment.
- `[Chỉ được xác định từ tài liệu]` `docs/15-Video-Shopping-Technical-Design.md` §15 (02/12/2026) từng hoãn tính năng report và Admin moderation cho MVP (`Deferred to a later phase`), không có bảng `video_reports`.
- `[Đã xác minh từ source code]` **Frontend:** `features/video/` có feed, detail, create, my videos, delete dialog cho người dùng; chưa có Admin Video UI, route `/admin/videos` hay menu item.

### 2.5. Hiện trạng Media Storage (`com.smartshop.modules.media`)
- `[Đã xác minh từ source code]` **Entities & Enums:**
  - `MediaFile` (`media_files`): `status` (`UPLOADING`, `PENDING_ATTACH`, `ATTACHED`, `RETAINED`, `PENDING_DELETE`, `DELETED`), `snapshotProtected` (`Boolean`), `storageKey`, `visibility` (`PUBLIC`, `PRIVATE`), `purpose` (`MediaPurpose`).
  - `MediaLink` (`media_links`): `entityType` (`USER`, `STORE`, `PRODUCT`, `PRODUCT_REVIEW`, `STORE_REVIEW`, `RETURN_REQUEST`, `VIDEO`, `MESSAGE`, `SOCIAL_POST`, `SOCIAL_COMMENT`, `VIDEO_COMMENT`), `entityId`, `displayOrder`.
  - `MediaDeleteOutbox` (`media_delete_outbox`): `PENDING`, `PROCESSING`, `DONE`, `FAILED`, cơ chế lease (`lockedUntil`, `claimToken`, `lockedBy`) và exponential backoff (`outboxMaxRetries = 10`).
- `[Đã xác minh từ source code]` **Bảo vệ xóa vật lý R2 (`MediaReferenceSafetyService.verifyBeforePhysicalDelete`):**
  1. Còn `MediaLink` -> `REATTACHED_ACTIVE` (khôi phục `ATTACHED`, đánh dấu outbox `DONE`).
  2. `snapshotProtected == true` -> `RETAIN_SNAPSHOT` (chuyển `RETAINED`, đánh dấu outbox `DONE`).
  3. Kiểm tra legacy references trong `order_items.product_image`, `product_images.image_url`, `users.avatar_url`, `stores.logo_url/cover_url`, `return_requests.evidence_urls`:
     - Nếu còn trong `order_items` -> `RETAIN_SNAPSHOT` (bật `snapshotProtected = true`, `RETAINED`).
     - Nếu còn trong các bảng legacy khác -> `ABORT_REFERENCED` (outbox chuyển `FAILED`, từ chối xóa R2).
  4. Chỉ khi không còn bất kỳ tham chiếu nào -> `SAFE_TO_DELETE` -> `MediaDeleteOutboxService` gọi `storageProvider.deleteObject(...)` và đánh dấu `DELETED`.
- `[Đã xác minh từ source code]` **Admin Media UI:** Đã hoàn chỉnh tại `/admin/media-storage` (`AdminMediaStoragePage.jsx`) với Stats Dashboard, Media List + Filter + Detail Dialog, Outbox List + Retry `FAILED` có xác nhận.

---

## 3. Bảng phân biệt chức năng đã có / chưa có / cần bổ sung

| Phân hệ | Chức năng | Trạng thái hiện tại | Ghi chú bằng chứng |
|---|---|---|---|
| **Social Feed** | Xem & xử lý báo cáo (`PENDING`/`RESOLVED_HIDDEN`/`DISMISSED`) | **Đã có (BE + FE)** | `[Đã xác minh từ source code]` `AdminSocialModerationController`, `AdminSocialModerationPage.jsx` |
| **Social Feed** | `HIDE` / `RESTORE` bài đăng & bình luận (kèm batch restore & `commentCount`) | **Đã có (BE + FE từ card báo cáo)** | `[Đã xác minh từ source code]` `SocialModerationService` |
| **Social Feed** | Xem lịch sử kiểm duyệt (`moderation-logs`) | **Đã có (BE + FE)** | `[Đã xác minh từ source code]` Chỉ trả `actorUserId`/`targetAuthorUserId` (chưa có tên hiển thị) |
| **Social Feed** | Danh sách toàn bộ bài đăng toàn hệ thống + tìm kiếm/lọc/phân trang | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` |
| **Social Feed** | Xem chi tiết bài đăng + danh sách bình luận cho Admin (kể cả `HIDDEN`) | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` |
| **Social Feed** | Admin xóa bài đăng / xóa bình luận (kèm cascade & Media cleanup) | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` Hiện chỉ tác giả xóa được |
| **Social Feed** | Điều chỉnh thứ tự ưu tiên bài đăng | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` |
| **Product & Review** | Danh sách sản phẩm Admin (`status`, `storeId`, `categoryId`, `page`) | **Đã có BE / Chưa có FE** | `[Đã xác minh từ source code]` `AdminProductController.listAll` (thiếu `keyword`) |
| **Product & Review** | Đổi trạng thái sản phẩm (`ACTIVE`/`INACTIVE`/`REJECTED`...) | **Đã có BE / Chưa có FE** | `[Đã xác minh từ source code]` `AdminProductController.updateStatus` |
| **Product & Review** | Xem chi tiết sản phẩm Admin (Seller, Store, ảnh, biến thể, kể cả `DRAFT`/`PENDING`/`INACTIVE`) | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` |
| **Product & Review** | Tìm kiếm theo từ khóa (`keyword`) & Admin xóa sản phẩm | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` |
| **Product & Review** | Quản lý & xử lý báo cáo đánh giá, `HIDE`/`UNHIDE` review | **Đã có (BE + FE)** | `[Đã xác minh từ source code]` `AdminReviewModerationController`, `AdminReviewModerationPage.jsx` |
| **Product & Review** | Liệt kê tất cả đánh giá sản phẩm cho Admin & Admin xóa đánh giá | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` |
| **Product & Review** | Lịch sử thao tác quản trị sản phẩm & xem log kiểm duyệt review | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` Review có bảng log nhưng chưa có API GET |
| **Product & Review** | Điều chỉnh thứ tự ưu tiên sản phẩm | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` |
| **Short Video** | Toàn bộ phân hệ Admin Video (list, filter, detail, comments, delete, priority, audit) | **Chưa có (BE + FE)** | `[Đã xác minh từ source code]` Chưa có `AdminVideoController` hay `/admin/videos` |
| **Media Storage** | Dashboard, List, Detail, Outbox, Retry, Safety Gate, R2 Delete | **Đã có (BE + FE)** | `[Đã xác minh từ source code]` Không xây dựng lại |

---

## 4. Thiết kế Admin Social Feed Management

### 4.1. Danh sách & tìm kiếm bài đăng toàn hệ thống
- `[Đề xuất thiết kế]` Bổ sung API `GET /api/v1/admin/social/posts` hỗ trợ lọc:
  - `keyword` (tìm theo nội dung bài viết hoặc tên/email tác giả),
  - `status` (`PUBLISHED`, `HIDDEN`, `DELETED` — mặc định có thể xem `PUBLISHED` + `HIDDEN`, hoặc tùy chọn xem cả `DELETED`),
  - `authorUserId`,
  - `hasMedia` (tùy chọn),
  - `priorityOnly` (chỉ xem bài đang được ưu tiên),
  - `sort` (`newest`, `priority_desc`, `most_reported`, `most_engaged`), phân trang (`page`, `size <= 50`).
- `[Đề xuất thiết kế]` Bổ sung `GET /api/v1/admin/social/posts/{postId}` trả về đầy đủ thông tin bài đăng, tác giả, danh sách `MediaLink` (URL, `mediaId`, `mediaType`, `status`), sản phẩm gắn thẻ, trạng thái ưu tiên, số lượng báo cáo đang `PENDING`, và danh sách bình luận gốc.
- `[Đề xuất thiết kế]` Bổ sung `GET /api/v1/admin/social/posts/{postId}/comments` cho Admin xem cây bình luận (bao gồm cả `VISIBLE` và `HIDDEN`, đánh dấu rõ `DELETED` nếu cần giữ cấu trúc cây).

### 4.2. Kiểm duyệt & Xóa bài đăng / bình luận bởi Admin
- `[Đã xác minh từ source code]` Hiện tại `SocialModerationService` đã hỗ trợ `HIDE` / `RESTORE` với `SocialModerationLog` và xử lý `hiddenByLogId` + `commentCount` rất chặt chẽ.
- `[Đề xuất thiết kế]` Admin cần có **hai cấp độ thao tác** rõ ràng:
  1. **Ẩn / Khôi phục (`HIDE` / `RESTORE`):** Tái sử dụng hoàn toàn `POST /api/v1/admin/social/posts/{postId}/moderate` và `.../comments/{commentId}/moderate` hiện có (có thể khôi phục nếu khiếu nại hợp lệ, giữ nguyên Media).
  2. **Xóa bởi Admin (`ADMIN_DELETE`):**
     - Bổ sung `DELETE /api/v1/admin/social/posts/{postId}` (kèm body/param `reason` bắt buộc hoặc khuyến nghị).
     - Bổ sung `DELETE /api/v1/admin/social/comments/{commentId}` (kèm `reason`).
     - **Chính sách xóa đề xuất cho Social:** Dùng **Business Soft Delete** (`status = DELETED`, `deletedAt = now`, giống cơ chế hiện tại của tác giả) để **không làm mất** `social_reports` và `social_moderation_logs` (vốn tham chiếu theo `targetId` và `report_id`), đồng thời **cascade** tách toàn bộ Media của bài đăng và bình luận con qua `MediaLinkService.detachAllMediaForCascadeCleanup`.
     - Ghi nhận thêm giá trị enum `ADMIN_DELETE_POST` / `ADMIN_DELETE_COMMENT` (hoặc `DELETE`) vào `SocialModerationAction` để lưu vết trong `social_moderation_logs`. `[Cần Project Owner phê duyệt]`

### 4.3. Dọn dẹp kỹ thuật
- `[Đề xuất thiết kế]` Mở rộng `SocialModerationLogResponse` bổ sung `actorName`, `targetAuthorName` (batch load từ `UserRepository` để tránh N+1) giúp Admin UI hiển thị tên thay vì chỉ `#ID`.
- `[Đề xuất thiết kế]` Xóa file dead code `SocialRoutePlaceholders.jsx` khi triển khai `ADMIN-SOCIAL-02`.

---

## 5. Thiết kế Admin Product Management (gồm Product & Review)

### 5.1. Quản lý Sản phẩm
- `[Đề xuất thiết kế]` Mở rộng `AdminProductController` (`/api/v1/admin/products`):
  - Cập nhật `GET /api/v1/admin/products`: bổ sung tham số `keyword` (tìm theo tên sản phẩm, SKU biến thể, tên Store), `includeDeleted` (mặc định `false`), `priorityOnly`, và `sort`.
  - Bổ sung `GET /api/v1/admin/products/{id}`: trả về `AdminProductDetailResponse` (thông tin Product, Store, Seller, Category, danh sách Variants, danh sách `ProductImage` legacy + `MediaLink`, trạng thái ưu tiên, thống kê đơn hàng/đánh giá).
  - Bổ sung `DELETE /api/v1/admin/products/{id}` (kèm `reason`): thực hiện **Soft Delete** (`status = INACTIVE`, `deletedAt = now`) và xử lý Media theo quy tắc ở Mục 7 (tuyệt đối không hard delete `products` / `product_variants` để bảo vệ FK của `order_items` và lịch sử mua hàng).
  - Cập nhật `PUT /api/v1/admin/products/{id}/status`: cho phép truyền `reason` tùy chọn để ghi vào lịch sử thao tác quản trị.

### 5.2. Quản lý Đánh giá sản phẩm (Review)
- `[Đã xác minh từ source code]` Hiện tại `AdminReviewModerationController` chỉ thao tác trên báo cáo (`review_reports`) hoặc `HIDE`/`UNHIDE` khi biết `reviewId`.
- `[Đề xuất thiết kế]` Bổ sung cho Admin Review:
  - `GET /api/v1/admin/reviews`: liệt kê toàn bộ đánh giá (lọc theo `reviewType`, `productId`, `storeId`, `status` `VISIBLE`/`HIDDEN`, `rating`, `keyword`, `page`, `size`).
  - `GET /api/v1/admin/reviews/moderation-logs`: truy vấn bảng `review_moderation_logs` hiện có (lọc theo `reviewType`, `reviewId`, `actorUserId`).
  - `DELETE /api/v1/admin/reviews/{reviewType}/{reviewId}` (kèm `reason`):
    - `[Cần Project Owner phê duyệt]` Chọn một trong hai cơ chế xóa đánh giá bởi Admin:
      - **Phương án A (Khuyên dùng - Soft Delete / Hidden vĩnh viễn hoặc `DELETED`):** Thêm trạng thái `DELETED` (hoặc `REMOVED`) vào `ReviewStatus`, ẩn khỏi public & không tính vào điểm trung bình sao (`rating`), tách `MediaLink` (`PRODUCT_REVIEW`/`STORE_REVIEW`), **giữ lại** `ReviewReport` và `ReviewModerationLog` để kiểm toán.
      - **Phương án B (Hard Delete như Customer hiện tại):** Tách `MediaLink`, xóa `ReviewReply` & `ReviewReport`, hard delete dòng `ProductReview`/`StoreReview`, giữ `ReviewModerationLog` (`report_id` set `NULL`). Nhược điểm: mất nội dung vi phạm gốc nếu cần đối chiếu khiếu nại.

---

## 6. Thiết kế Admin Short Video Management

### 6.1. Hiện trạng & Vấn đề cần quyết định
- `[Đã xác minh từ source code]` Bảng `videos` và `video_comments` hiện **chưa có cột `status` hay `deletedAt`**, và chưa có `video_reports`. Luồng `VideoService.deleteVideo` hiện tại là **hard delete** toàn bộ video, likes và comments.
- `[Chỉ được xác định từ tài liệu]` Tài liệu `15-Video-Shopping-Technical-Design.md` trước đây hoãn Admin moderation ở giai đoạn MVP. Nay Project Owner đã xác nhận bổ sung **Admin Short Video Management** vào phạm vi `ADMIN-CONTENT-01`.

### 6.2. Thiết kế đề xuất
- `[Đề xuất thiết kế]` Tạo `AdminVideoController` (`/api/v1/admin/videos`, `@PreAuthorize("hasRole('ADMIN')")`) và `AdminVideoService`:
  - `GET /api/v1/admin/videos`: danh sách video toàn hệ thống, lọc theo `keyword` (caption, tên người đăng, tên sản phẩm gắn thẻ), `userId`, `productId`, `status` (nếu bổ sung), `priorityOnly`, phân trang.
  - `GET /api/v1/admin/videos/{videoId}`: chi tiết video, người đăng, sản phẩm gắn thẻ, `MediaLink` (`VIDEO`), thống kê like/comment, trạng thái ưu tiên.
  - `GET /api/v1/admin/videos/{videoId}/comments`: danh sách bình luận & replies của video (kèm `MediaLink` `VIDEO_COMMENT`).
  - `DELETE /api/v1/admin/videos/{videoId}` (kèm `reason`): Admin xóa video.
  - `DELETE /api/v1/admin/videos/{videoId}/comments/{commentId}` (kèm `reason`): Admin xóa bình luận video (kèm replies nếu là comment gốc).
- `[Cần Project Owner phê duyệt]` **Chính sách xóa Video & Bình luận Video:**
  - **Phương án A (Khuyên dùng):** Bổ sung `status` (`ACTIVE`, `HIDDEN`, `DELETED`) + `deletedAt` vào `videos` và `video_comments` (qua migration mới) -> cho phép Admin Soft Delete (`DELETED`) giống Social Feed để giữ lịch sử audit log và hỗ trợ `HIDE`/`RESTORE` nếu cần, đồng thời vẫn gọi `detachAllMediaForCascadeCleanup` để giải phóng file R2.
  - **Phương án B (Giữ schema hiện tại không thêm status):** Admin thực hiện **Hard Delete** giống `VideoService.deleteVideo` nhưng **bắt buộc sửa cách gọi Media cleanup**: dùng `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO, List.of(videoId))` thay vì `detachMedia(actorUserId, ...)` (vì `detachMedia` chặn người không phải tác giả). Ghi audit log vào bảng audit chung (với `targetId` và snapshot caption ngắn trước khi xóa).

---

## 7. Thiết kế quy trình xóa nghiệp vụ và Media/R2

Đây là quy trình bắt buộc để bảo đảm **không bao giờ xóa nhầm file R2** còn được tham chiếu bởi bất kỳ thực thể hoặc snapshot đơn hàng nào.

### 7.1. Phân biệt 5 khái niệm xóa
1. **Business Deletion (Xóa nghiệp vụ):** Hành động xóa từ góc độ người dùng/Admin (ví dụ: xóa bài đăng, xóa sản phẩm, xóa video). Tùy module mà ánh xạ sang Soft Delete hoặc Hard Delete.
2. **Soft Delete:** Đánh dấu `status = DELETED` (hoặc `INACTIVE`) và `deletedAt = now`; bản ghi vẫn nằm trong DB để bảo toàn khóa ngoại (`order_items`, `social_moderation_logs`, `social_reports`) và lịch sử kiểm toán, không hiển thị trên public UI.
3. **Hard Delete:** Xóa vật lý bản ghi khỏi bảng DB (`DELETE FROM ...`). Chỉ áp dụng cho thực thể không bị khóa ngoại lịch sử/tài chính ràng buộc (ví dụ: `video_likes`, `video_comments`, `review_replies`, hoặc `videos` nếu chọn Phương án B).
4. **Detach Media (`MediaLinkService`):** Xóa các dòng liên kết trong `media_links` giữa thực thể nghiệp vụ (`entityType`, `entityId`) và `MediaFile`. Việc detach **không xóa file trên R2**; nó chỉ chuyển `MediaFile` sang `RETAINED` (nếu `snapshotProtected == true`), giữ `ATTACHED` (nếu còn `MediaLink` khác), hoặc chuyển `PENDING_DELETE` + tạo dòng `MediaDeleteOutbox` (`PENDING`, `nextRetryAt = now + deleteGraceMinutes`).
5. **Physical Delete trên R2 (`MediaDeleteOutboxService`):** Chỉ xảy ra bất đồng bộ bởi worker sau thời gian grace period, và **chỉ sau khi vượt qua Pre-Delete Verification Gate** (`MediaReferenceSafetyService.verifyBeforePhysicalDelete`).

### 7.2. Ma trận chính sách xóa theo từng loại nội dung

| Nội dung | Kiểu xóa DB | Cascade dữ liệu phụ thuộc | Detach Media | Physical Delete R2 | Dữ liệu giữ lại |
|---|---|---|---|---|---|
| **Social Post** (`[Đã xác minh từ source code]`) | Soft Delete (`DELETED`, `deletedAt`) | Giữ `social_comments` (hoặc ẩn theo post), giữ `social_reports` & `social_moderation_logs` | `detachAllMediaForCascadeCleanup(SOCIAL_POST, [postId])` & `(SOCIAL_COMMENT, commentIds)` | Qua `MediaDeleteOutbox` + Safety Gate | `social_posts` (metadata), `social_reports`, `social_moderation_logs` |
| **Social Comment** (`[Đã xác minh từ source code]`) | Soft Delete (`DELETED`, `deletedAt`) | BFS subtree chưa `DELETED`; trừ `post.commentCount` đúng số node đang `VISIBLE` | `detachAllMediaForCascadeCleanup(SOCIAL_COMMENT, deletedIds)` | Qua `MediaDeleteOutbox` + Safety Gate | `social_comments`, `social_reports`, `social_moderation_logs` |
| **Product** (`[Đề xuất thiết kế]`) | **Bắt buộc Soft Delete** (`INACTIVE`, `deletedAt`) | Vô hiệu hóa `ProductVariant` (`INACTIVE`) hoặc giữ nguyên để tra cứu đơn cũ; ẩn khỏi public catalog | **Cần cân nhắc:** Giữ `MediaLink` nếu dùng cho lịch sử, hoặc detach `PRODUCT` -> Safety Gate tự giữ lại nếu `order_items.product_image` còn tham chiếu (`RETAIN_SNAPSHOT`) | Chỉ xóa R2 nếu **không** còn `order_items` / `product_images` / `snapshotProtected` | `products`, `product_variants`, `order_items` snapshots, `reviews` |
| **Product Review** (`[Cần PO duyệt]`) | Đề xuất Soft Delete (`DELETED`) hoặc Hard Delete | Tính lại rating summary của Product; xóa/ẩn `ReviewReply` | `detachAllMediaForCascadeCleanup(PRODUCT_REVIEW, [reviewId])` | Qua `MediaDeleteOutbox` + Safety Gate | `review_moderation_logs` (luôn giữ) |
| **Short Video** (`[Cần PO duyệt]`) | Hard Delete (hiện tại) hoặc Soft Delete (nếu thêm `status`) | Xóa/ẩn `video_likes`, `video_comment_likes`, `video_comments` | `detachAllMediaForCascadeCleanup(VIDEO, [videoId])` & `(VIDEO_COMMENT, commentIds)` | Qua `MediaDeleteOutbox` + Safety Gate | Audit log quản trị |
| **Video Comment** (`[Cần PO duyệt]`) | Hard Delete (hiện tại) hoặc Soft Delete (nếu thêm `status`) | Nếu là comment gốc (`parentCommentId == null`), cascade toàn bộ replies & `video_comment_likes` | `detachAllMediaForCascadeCleanup(VIDEO_COMMENT, deletedIds)` | Qua `MediaDeleteOutbox` + Safety Gate | Audit log quản trị |

### 7.3. Luồng thực thi chuẩn khi Admin xóa nội dung (End-to-End Safe R2 Flow)
```text
Admin UI (Confirm + Reason)
  -> Admin Controller (@PreAuthorize("hasRole('ADMIN')"))
    -> Admin Service (@Transactional)
      1. Lock thực thể nghiệp vụ (FOR UPDATE) theo thứ tự chuẩn để tránh deadlock
      2. Kiểm tra trạng thái hợp lệ (chưa bị xóa trước đó / idempotency)
      3. Xử lý cascade nghiệp vụ (comments, counts, replies, likes...)
      4. Gọi MediaLinkService.detachAllMediaForCascadeCleanup(entityType, entityIds)
         -> Xóa MediaLink
         -> Nếu còn MediaLink khác: giữ ATTACHED
         -> Nếu snapshotProtected == true: chuyển RETAINED
         -> Ngược lại: chuyển PENDING_DELETE + enqueue MediaDeleteOutbox (PENDING, grace 60m)
      5. Cập nhật trạng thái Soft Delete (hoặc Hard Delete theo policy module)
      6. Ghi Audit Log quản trị (actor, target, action, reason, before/after)
    <- Commit Transaction

[Worker Bất Đồng Bộ - MediaDeleteOutboxService]
  -> Claim row (PROCESSING + claimToken + lease)
  -> Gọi MediaReferenceSafetyService.verifyBeforePhysicalDelete(media):
     - Còn MediaLink? -> REATTACHED_ACTIVE (giữ file, outbox DONE)
     - snapshotProtected? -> RETAIN_SNAPSHOT (giữ file, outbox DONE)
     - Còn trong order_items.product_image? -> RETAIN_SNAPSHOT (bật snapshotProtected, giữ file)
     - Còn trong product_images / users / stores / return_requests? -> ABORT_REFERENCED (từ chối xóa, outbox FAILED)
     - Sạch tham chiếu? -> SAFE_TO_DELETE -> Gọi StorageProvider.deleteObject() (Cloudflare R2) -> MediaStatus.DELETED, Outbox DONE.
  -> Nếu lỗi R2/mạng: retry với exponential backoff; quá 10 lần -> FAILED -> Admin có thể kiểm tra và Retry an toàn tại /admin/media-storage.
```

> **Lưu ý đặc biệt cho Product (`product_images` legacy):** `[Đã xác minh từ source code]` Hiện tại `MediaReferenceSafetyService` kiểm tra `product_images.image_url` và trả về `ABORT_REFERENCED` nếu URL vẫn nằm trong `product_images`. Do đó, nếu sản phẩm dùng bảng `product_images` cũ mà Admin xóa sản phẩm (soft delete), `product_images` không bị xóa thì file R2 cũng sẽ được giữ lại an toàn (hoặc nếu muốn cho phép dọn ảnh sản phẩm không có đơn hàng, phải có quy trình tách `product_images` rõ ràng — `[Cần Project Owner phê duyệt]`).

---

## 8. Thiết kế điều chỉnh thứ tự ưu tiên

### 8.1. Khảo sát thuật toán sắp xếp hiện tại (`[Đã xác minh từ source code]`)
1. **Social Feed (`SocialPostService.getPublicFeed`):**
   - `LATEST`: `ORDER BY createdAt DESC, id DESC`.
   - `RANKED` (mặc định, trong cửa sổ `rankedWindowDays = 30` ngày):
     $$\text{Score} = \frac{1.0 + 1.0 \cdot \text{reaction} + 2.0 \cdot \text{comment} + 1.5 \cdot \text{share}}{(\max(0, \text{age\_hours}) + 2.0)^{1.5}}$$
     Tie-breaker: `ORDER BY score DESC, sp.created_at DESC, sp.id DESC`.
2. **Product (`ProductService.searchPublicProducts`):**
   - `newest` (mặc định): `ORDER BY p.createdAt DESC`.
   - `price_asc` / `price_desc`: `ORDER BY MIN(v.price) ASC/DESC, p.createdAt DESC`.
   - `best_selling`: tổng `oi.quantity` của đơn `DELIVERED` (chưa `REFUNDED`) `DESC, p.createdAt DESC, p.id DESC`.
3. **Short Video (`VideoService.getPublicFeed`):**
   - Keyset cursor pagination thuần thời gian: `ORDER BY v.createdAt DESC, v.id DESC`.

### 8.2. Cơ chế kết hợp Ghim (Pin) và Mức ưu tiên (Priority)
- `[PO ĐÃ CHỐT – ADMIN SOCIAL]` **Quyết định đã được PO chốt:** sử dụng kết hợp hai cơ chế độc lập:
  1. **Ghim (`is_pinned`):** cờ Boolean để đưa bài viết vào nhóm ghim, đứng trước toàn bộ bài không ghim khi cơ chế ưu tiên được áp dụng.
  2. **Mức ưu tiên (`priority_level`):** số nguyên từ `0..1000`; giá trị càng cao thì thứ tự càng cao trong cùng nhóm ghim/không ghim. Giá trị `0` là mức mặc định, không có điểm ưu tiên bổ sung.
- **Quy tắc sắp xếp đề xuất cho Social:**
  - `[Đề xuất thiết kế]` Khóa sắp xếp: `effective_pinned DESC` -> `effective_priority_level DESC` -> thuật toán sắp xếp hiện tại của Feed (`score DESC` đối với `RANKED`, `createdAt DESC` đối với `LATEST`) -> `id DESC`.
  - `effective_pinned = true` chỉ khi `is_pinned = true` và chưa hết hạn; bài hết hạn ghim tự động trở về nhóm không ghim.
  - `effective_priority_level = priority_level` chỉ khi thời hạn ưu tiên còn hiệu lực; nếu hết hạn thì coi như `0`. Như vậy ghim và điểm ưu tiên có thể được đặt/tắt độc lập.
  - Khi nhiều bài cùng trạng thái ghim và cùng mức ưu tiên, giữ tie-breaker của thuật toán Feed hiện tại; không dùng thời điểm Admin chỉnh sửa để âm thầm đảo thứ tự.
- **Thời hạn:**
  - `[Đề xuất thiết kế]` Dùng `priority_until DATETIME(3) NULL` làm thời hạn chung cho cả ghim và mức ưu tiên của bài viết. `NULL` nghĩa là vô thời hạn cho đến khi Admin chủ động bỏ ghim/đặt điểm về 0; thời điểm hết hạn được đánh giá khi truy vấn, không cần cron job để reset dữ liệu.
  - Yêu cầu `priority_until > now` khi tạo/cập nhật thời hạn. Nếu hết hạn, hệ thống chỉ vô hiệu hóa hiệu lực sắp xếp, không tự xóa lịch sử thao tác.
- **Validation và audit:**
  - `[Đề xuất thiết kế]` Chỉ `ROLE_ADMIN` được thay đổi `is_pinned`, `priority_level`, `priority_until`; validate `0 <= priority_level <= 1000`.
  - Lưu `priority_updated_by`, `priority_updated_at` và audit log trước/sau (bao gồm trạng thái ghim, mức điểm, thời hạn, lý do nếu có).
  - Reset ưu tiên đặt `is_pinned = false`, `priority_level = 0`, `priority_until = NULL`, đồng thời ghi audit log.
- **Phạm vi đã chốt và phạm vi chưa chốt:**
  - `[Cần Project Owner phê duyệt]` PO đã chốt **mô hình kết hợp Pin + Priority cho Admin Social**, chưa đồng nghĩa đã phê duyệt áp dụng thuật toán này lên mọi chế độ Feed. Phạm vi áp dụng cụ thể trên `RANKED`, `LATEST`, profile cá nhân và phân trang cần được thiết kế/kiểm thử trước khi triển khai.
  - `[Đề xuất thiết kế]` Với Product, giữ khuyến nghị chỉ áp dụng priority trên sort mặc định (`newest` / `featured`), không phá vỡ `price_asc`, `price_desc`, `best_selling`; quyết định này chưa được PO chốt cho Product.
  - `[Đề xuất thiết kế]` Với Short Video, nếu áp dụng Pin/Priority vào keyset cursor hiện tại `createdAt|id`, phải nâng cấp cursor tương ứng (ví dụ `effectivePinned|effectivePriority|createdAt|id`) hoặc thiết kế nhóm pinned riêng để tránh trùng/sót khi phân trang; chưa nằm trong quyết định PO dành cho Social.

---

## 9. API hiện có và API dự kiến bổ sung

### 9.1. API đã có (`[Đã xác minh từ source code]`)
- **Social:** `GET /api/v1/admin/social/reports`, `POST /api/v1/admin/social/reports/{reportId}/handle`, `POST /api/v1/admin/social/posts/{postId}/moderate`, `POST /api/v1/admin/social/comments/{commentId}/moderate`, `GET /api/v1/admin/social/moderation-logs`.
- **Product:** `GET /api/v1/admin/products`, `PUT /api/v1/admin/products/{id}/status`, CRUD `/api/v1/admin/categories`.
- **Review:** `GET /api/v1/admin/reviews/reports`, `PUT /api/v1/admin/reviews/reports/{reportId}`, `PUT /api/v1/admin/reviews/{reviewType}/{reviewId}/moderation`.
- **Media:** `GET /api/v1/admin/media/stats`, `GET /api/v1/admin/media`, `GET /api/v1/admin/media/{mediaId}`, `GET /api/v1/admin/media/outbox`, `POST /api/v1/admin/media/outbox/{outboxId}/retry`.

### 9.2. API dự kiến bổ sung (`[Đề xuất thiết kế]`)
Tất cả đều nằm dưới `/api/v1/admin/...` và gắn `@PreAuthorize("hasRole('ADMIN')")`:

1. **Admin Social:**
   - `GET /api/v1/admin/social/posts` (danh sách toàn bộ bài đăng, lọc & tìm kiếm)
   - `GET /api/v1/admin/social/posts/{postId}` (chi tiết bài đăng, media, tags)
   - `GET /api/v1/admin/social/posts/{postId}/comments` (danh sách bình luận cho Admin)
   - `DELETE /api/v1/admin/social/posts/{postId}` (Admin xóa bài đăng)
   - `DELETE /api/v1/admin/social/comments/{commentId}` (Admin xóa bình luận)
   - `PUT /api/v1/admin/social/posts/{postId}/priority` (cập nhật / reset thứ tự ưu tiên)
2. **Admin Product & Review:**
   - Mở rộng `GET /api/v1/admin/products` (thêm `keyword`, `includeDeleted`, `priorityOnly`, `sort`)
   - `GET /api/v1/admin/products/{id}` (chi tiết sản phẩm, store, seller, variants, media)
   - `DELETE /api/v1/admin/products/{id}` (Admin soft-delete sản phẩm)
   - `PUT /api/v1/admin/products/{id}/priority` (cập nhật / reset thứ tự ưu tiên)
   - `GET /api/v1/admin/reviews` (danh sách toàn bộ đánh giá)
   - `DELETE /api/v1/admin/reviews/{reviewType}/{reviewId}` (Admin xóa đánh giá)
   - `GET /api/v1/admin/reviews/moderation-logs` (lịch sử kiểm duyệt đánh giá)
3. **Admin Short Video:**
   - `GET /api/v1/admin/videos` (danh sách video toàn hệ thống, lọc & tìm kiếm)
   - `GET /api/v1/admin/videos/{videoId}` (chi tiết video, media, người đăng, sản phẩm)
   - `GET /api/v1/admin/videos/{videoId}/comments` (danh sách bình luận video)
   - `DELETE /api/v1/admin/videos/{videoId}` (Admin xóa video)
   - `DELETE /api/v1/admin/videos/{videoId}/comments/{commentId}` (Admin xóa bình luận video)
   - `PUT /api/v1/admin/videos/{videoId}/priority` (cập nhật / reset thứ tự ưu tiên)
4. **Admin Content Audit Log (tùy chọn dùng chung cho Product/Video/Priority):**
   - `GET /api/v1/admin/content/audit-logs` (lọc theo `domain`: `SOCIAL`/`PRODUCT`/`REVIEW`/`VIDEO`, `targetId`, `actorUserId`, `action`).

---

## 10. DTO, Entity, Repository và Service dự kiến thay đổi

### 10.1. Entity & Schema (chỉ đề xuất cho các giai đoạn sau, cần migration `V24+`)
- `[Đề xuất thiết kế]` **Bảng mới đề xuất `admin_content_audit_logs`** (hoặc bổ sung log riêng từng module): lưu `id`, `domain` (`SOCIAL`, `PRODUCT`, `REVIEW`, `VIDEO`), `targetType`, `targetId`, `actorUserId`, `action` (`DELETE`, `STATUS_CHANGE`, `PRIORITY_UPDATE`, `PRIORITY_RESET`), `beforeState` (JSON/text ngắn), `afterState`, `reason`, `createdAt`.
  - *Lý do:* Product và Video hiện chưa có bảng audit log; gộp chung hoặc tách giúp truy vết thống nhất thao tác xóa và chỉnh ưu tiên.
- `[Đề xuất thiết kế – Admin Social đã được PO chốt về mô hình]` **Cột ưu tiên dự kiến trên `social_posts`:**
  - `is_pinned BOOLEAN NOT NULL DEFAULT FALSE`
  - `priority_level INT NOT NULL DEFAULT 0` (validate `0..1000`)
  - `priority_until DATETIME(3) NULL` (thời hạn chung cho ghim và điểm ưu tiên)
  - `priority_updated_at DATETIME(3) NULL`
  - `priority_updated_by BIGINT NULL`
  - Index cần được thiết kế theo truy vấn thực tế; ví dụ có thể cân nhắc `(status, deleted_at, is_pinned, priority_level, created_at, id)` sau khi đánh giá execution plan.
- `[Đề xuất thiết kế – chưa được PO chốt cho Product/Video]` Không tự động thêm các cột này vào `products` hoặc `videos`; cần quyết định và khảo sát riêng theo từng feed/query.
- `[Cần Project Owner phê duyệt]` **Trạng thái Soft Delete trên `videos` và `video_comments`** (nếu chọn Phương án A ở mục 6.2): `status`, `deleted_at`.
- `[Cần Project Owner phê duyệt]` **Trạng thái `DELETED` trong `ReviewStatus`** (nếu chọn Phương án A ở mục 5.2).

### 10.2. DTOs, Repositories & Services dự kiến
- **Social:** `AdminSocialPostSummaryResponse`, `AdminSocialPostDetailResponse`, `AdminSocialCommentResponse`, `UpdateContentPriorityRequest`, `AdminContentDeleteRequest` (`reason`); mở rộng `SocialPostRepository`, `SocialCommentRepository`, `SocialModerationService` (hoặc `AdminSocialContentService`).
- **Product & Review:** `AdminProductDetailResponse`, `AdminReviewListResponse`; mở rộng `ProductRepository`, `ProductService`, `ProductReviewRepository`, `ReviewModerationService`.
- **Video:** `AdminVideoSummaryResponse`, `AdminVideoDetailResponse`, `AdminVideoCommentResponse`; tạo `AdminVideoController`, `AdminVideoService`, mở rộng `VideoRepository`, `VideoCommentRepository`.

---

## 11. Thiết kế giao diện và navigation

### 11.1. Tuân thủ chuẩn Admin UI hiện tại (`[Đã xác minh từ source code]`)
- Bố cục bọc trong `<AppShell>`, header có icon `lucide-react` + `<h1>` + mô tả ngắn.
- Sử dụng `TanStack Query v5` (`keepPreviousData`, `retry: false` cho mutation, invalidate query keys sau thao tác), `React Hook Form + Zod` cho form modal (xác nhận xóa có nhập lý do, form chỉnh độ ưu tiên), `Skeleton` loading, `Alert` error/feedback, modal dựa trên `AdminUserModalFrame` hoặc `Dialog` chuẩn `components/ui/*`.
- Không hiển thị/cho phép gọi xóa R2 trực tiếp từ Frontend; mọi nút xóa chỉ gọi API nghiệp vụ và dẫn link sang `/admin/media-storage` nếu Admin muốn kiểm tra trạng thái Outbox.

### 11.2. Cấu trúc Route & Navigation (`AppRouter.jsx` & `navigationConfig.js`)
Trong nhóm `<ProtectedRoute allowedRoles={['ADMIN']} />` và nhóm menu `admin` (`Quản trị`):
- `/admin/social` (`Kiểm duyệt Social`, icon `ShieldAlert`) — **Mở rộng `AdminSocialModerationPage.jsx`:** bổ sung tab **Quản lý Bài đăng** (bên cạnh 2 tab hiện có *Báo cáo* và *Nhật ký kiểm duyệt*), tích hợp modal chi tiết bài đăng + bình luận, nút Ẩn/Khôi phục, Xóa bài/bình luận và chỉnh Độ ưu tiên.
- `/admin/products` (`Quản lý Sản phẩm`, icon `Package`) — **Tạo mới `AdminProductsPage.jsx`:** danh sách sản phẩm toàn hệ thống, tìm kiếm/lọc, modal chi tiết (Store, Seller, Variants, Ảnh), đổi trạng thái, xóa sản phẩm, chỉnh Độ ưu tiên, tab hoặc link nhanh sang `/admin/reviews`.
- `/admin/reviews` (`Kiểm duyệt Đánh giá`, icon `MessageSquareWarning` hoặc hiện có) — **Mở rộng `AdminReviewModerationPage.jsx`:** bổ sung tab **Tất cả Đánh giá** (có nút Xóa/Ẩn/Hiện) và tab **Nhật ký kiểm duyệt**.
- `/admin/videos` (`Quản lý Video`, icon `Video`) — **Tạo mới `AdminVideosPage.jsx`:** danh sách video ngắn toàn hệ thống, tìm kiếm/lọc, modal xem trước video + chi tiết + bình luận, nút Xóa video/bình luận, chỉnh Độ ưu tiên.
- `/admin/media-storage` (`Quản lý Media`, icon `HardDrive`) — **Giữ nguyên.**

---

## 12. Phân quyền và bảo mật

- `[Đã xác minh từ source code]` Mọi endpoint mới dưới `/api/v1/admin/**` phải được bảo vệ bởi cả `SecurityConfig` (`hasRole("ADMIN")`) và annotation `@PreAuthorize("hasRole('ADMIN')")` ở mức class Controller (khắc phục việc `AdminProductController` hiện thiếu `@PreAuthorize`).
- `[Đề xuất thiết kế]` Bắt buộc xác thực `@AuthenticationPrincipal CustomUserDetails currentUser` tại Service để lấy `adminUserId` cho audit log; tuyệt đối không tin `adminUserId` từ request body.
- `[Đề xuất thiết kế]` Frontend chỉ ẩn/hiện route qua `ProtectedRoute allowedRoles={['ADMIN']}`; Backend luôn là nguồn sự thật kiểm tra quyền.
- `[Đã xác minh từ source code]` Không để lộ `storageKey` nội bộ hay endpoint xóa R2 trực tiếp ra ngoài quyền Admin Media; Admin Content chỉ thao tác ở tầng thực thể nghiệp vụ và `MediaLinkService`.

---

## 13. Transaction, concurrency, idempotency và rollback

- `[Đề xuất thiết kế]` **Thứ tự khóa (`FOR UPDATE`) chống deadlock:**
  - Social: khóa `SocialPost` -> khóa `SocialComment` theo `id ASC` -> khóa `SocialReport` (nếu có) -> `MediaLinkService.detachAllMediaForCascadeCleanup` (bên trong tự khóa `MediaFile` theo `id ASC`).
  - Product: khóa `Product` -> cập nhật `ProductVariant` theo `id ASC` -> `MediaLinkService.detachAllMediaForCascadeCleanup` -> ghi audit log.
  - Video: khóa `Video` -> khóa `VideoComment` theo `id ASC` -> `MediaLinkService.detachAllMediaForCascadeCleanup` -> xóa/ẩn likes, comments, video.
- `[Đề xuất thiết kế]` **Idempotency:**
  - Xóa nội dung đã ở trạng thái `DELETED` (hoặc không còn tồn tại) -> trả `409 Conflict` (ví dụ `POST_ALREADY_DELETED`, `PRODUCT_ALREADY_DELETED`, `VIDEO_ALREADY_DELETED`) để UI tự làm mới danh sách, tránh trừ trùng `commentCount` hoặc tạo lỗi 500.
  - Cập nhật `priority_level` lặp lại cùng giá trị -> idempotent, cập nhật timestamp hoặc bỏ qua ghi log trùng nếu không đổi.
- `[Đề xuất thiết kế]` **Rollback:** Toàn bộ thao tác xóa nghiệp vụ + cascade + `MediaLinkService.detachAllMediaForCascadeCleanup` + ghi audit log nằm trong **một `@Transactional` duy nhất**. Nếu bất kỳ bước nào lỗi, toàn bộ thay đổi DB (kể cả `MediaDeleteOutbox` vừa insert) đều rollback, bảo đảm không bao giờ tạo outbox mồ côi.

---

## 14. Test Matrix

| Nhóm kiểm thử | Nội dung bắt buộc kiểm tra |
|---|---|
| **Unit Test** | Validate `priority_level` (0..1000), `priority_until` phải ở tương lai, `reason` length; logic tính `commentCount` khi xóa comment có lẫn node `HIDDEN`/`VISIBLE`; logic chọn tie-breaker. |
| **Integration Test** | API list/filter/search/detail/delete/priority cho Social, Product, Review, Video; kiểm tra giữ nguyên `social_reports`, `moderation_logs`, `order_items` snapshots sau khi xóa; kiểm tra hết hạn `priority_until` tự động rớt về thứ tự mặc định. |
| **Security Test** | User `CUSTOMER`, `SELLER`, hoặc guest gọi bất kỳ endpoint `/api/v1/admin/social/**`, `/admin/products/**`, `/admin/reviews/**`, `/admin/videos/**` phải nhận `401` hoặc `403`. |
| **Concurrency Test** | 2 Admin cùng xóa 1 bài đăng/video/sản phẩm đồng thời -> chỉ 1 thành công, 1 nhận `409`; tác giả sửa/comment đồng thời khi Admin xóa -> khóa `FOR UPDATE` tuần tự hóa, không sai lệch `commentCount`; không deadlock khi khóa `MediaFile` theo `id ASC`. |
| **Media Cleanup & R2 Safety** | Sau khi Admin xóa Social Post/Comment, Product, Review, Video: xác nhận `MediaLink` bị xóa, `MediaFile` chuyển `PENDING_DELETE` (hoặc `RETAINED` nếu `snapshotProtected`), tạo `MediaDeleteOutbox` (`PENDING`). Chạy `MediaReferenceSafetyService`: nếu còn `order_items.product_image` hoặc `product_images` -> **tuyệt đối không gọi** `storageProvider.deleteObject()`. |
| **Frontend & Browser E2E** | `oxlint` 0 errors, `vite build` pass; kiểm tra hiển thị, lọc, phân trang, modal chi tiết, confirm xóa + lỗi `409`, chỉnh priority, và kiểm tra không lộ nút xóa khi không phải `ADMIN`. |

---

## 15. Rủi ro và phương án xử lý

1. **Rủi ro mất dữ liệu đơn hàng khi xóa Sản phẩm (`Product`):**
   - *Xử lý:* Cấm tuyệt đối hard delete `Product` / `ProductVariant`; chỉ Soft Delete (`INACTIVE` + `deletedAt`). Luôn giữ `MediaReferenceSafetyService` bảo vệ ảnh đã có trong `order_items.product_image`.
2. **Rủi ro `VideoService.deleteVideo` chặn Admin do `detachMedia`:**
   - *Xử lý:* `[Đã xác minh từ source code]` `MediaLinkService.detachMedia` kiểm tra ownership tác giả. Admin Video delete **bắt buộc** dùng `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO, List.of(videoId))`.
3. **Rủi ro hỏng Keyset Cursor Pagination của Video Feed khi thêm Priority:**
   - *Xử lý:* Nếu áp dụng `priority_level` cho Video Feed, phải nâng cấp cấu trúc cursor (`effectivePriority|createdAt|id`) hoặc tách nhóm pinned để tránh trùng/sót video khi cuộn trang.
4. **Rủi ro thay đổi thứ tự ưu tiên làm sai lệch bộ lọc giá của khách hàng:**
   - *Xử lý:* Chỉ áp dụng `priority_level` cho chế độ sắp xếp mặc định (`newest`/`RANKED`), không áp dụng khi khách chọn `price_asc` / `price_desc`.
5. **Rủi ro xóa nhầm file R2 còn tham chiếu từ bảng legacy (`product_images`):**
   - *Xử lý:* Giữ nguyên `MediaReferenceSafetyService`; không tự ý bỏ kiểm tra `product_images`. Nếu Admin muốn xóa ảnh legacy, cần bước detach `product_images` có chủ đích.

---

## 16. Các quyết định cần Project Owner phê duyệt

Trước khi bắt đầu các task liên quan, Project Owner cần chốt các quyết định còn mở dưới đây (`[Cần Project Owner phê duyệt]`). Mục 16.4 đã được chốt một phần cho Admin Social; các quyết định về phạm vi áp dụng Feed và chính sách module khác vẫn còn mở:

1. **Chính sách xóa Short Video (`videos` & `video_comments`):**
   - `[PO ĐÃ CHỐT – ADMIN VIDEO]` Admin sử dụng **Hard Delete** cho Video và Comment subtree (xóa `video_likes`, `video_comment_likes`, replies, root comments, `videos`), ghi audit log vào bảng `video_moderation_logs` riêng trước/cùng transaction khi xóa, và dọn Media qua `MediaLinkService.detachAllMediaForCascadeCleanup` + `MediaDeleteOutbox`.
   - `[CẦN PO DUYỆT TIẾP]` Chi tiết thiết kế schema `V25`, API `/api/v1/admin/videos/**` và nâng cấp Keyset Cursor v2 trong [ADMIN-VIDEO-01-AUDIT-DESIGN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-01-AUDIT-DESIGN.md).
2. **Chính sách xóa Đánh giá (`ProductReview` / `StoreReview`) bởi Admin:**
   - *Lựa chọn A (Khuyên dùng):* Thêm `ReviewStatus.DELETED` để ẩn vĩnh viễn khỏi public & rating nhưng vẫn giữ dữ liệu đối chiếu báo cáo/audit.
   - *Lựa chọn B:* Hard Delete giống Customer hiện tại.
3. **Chính sách Media khi Admin xóa Sản phẩm (Soft Delete):**
   - Khi Admin xóa sản phẩm, có detach `MediaLink` (`PRODUCT`) ngay để `MediaDeleteOutbox` dọn các ảnh **chưa từng nằm trong đơn hàng** hay giữ nguyên `MediaLink` (chỉ ẩn sản phẩm)?
4. **Thiết kế Thứ tự ưu tiên:**
   - `[PO ĐÃ CHỐT – ADMIN SOCIAL]` Dùng kết hợp `is_pinned` (Boolean) + `priority_level` (số nguyên `0..1000`) + `priority_until` (nullable, thời hạn chung). Ghim là nhóm đứng trước; trong mỗi nhóm, điểm ưu tiên cao đứng trước; khi bằng nhau giữ thuật toán/tie-breaker hiện tại.
   - `[PO ĐÃ CHỐT – ADMIN SOCIAL]` Reset đặt `is_pinned = false`, `priority_level = 0`, `priority_until = NULL`; mọi thay đổi phải có audit trail.
   - `[CẦN PO DUYỆT TIẾP]` Phạm vi áp dụng lên `RANKED`, `LATEST`, profile cá nhân và pagination của Social. Quyết định Pin + Priority không tự động phê duyệt thay đổi thuật toán Feed.
   - `[CHƯA ĐƯỢC PO CHỐT]` Không suy rộng quyết định này sang Product hoặc Short Video; hai module cần quyết định riêng.
5. **Audit Log quản trị:**
   - Tạo 1 bảng dùng chung `admin_content_audit_logs` cho Product, Video, Priority (giữ nguyên `social_moderation_logs` & `review_moderation_logs` hiện có), hay tạo bảng log riêng cho từng module?
6. **Xử lý `SocialModerationAction` khi Admin xóa bài/bình luận Social:**
   - Chấp nhận bổ sung giá trị enum `ADMIN_DELETE` (hoặc `ADMIN_DELETE_POST` / `ADMIN_DELETE_COMMENT`) vào `social_moderation_logs` (cần kiểm tra/mở rộng CHECK constraint nếu DB có CHECK trên cột `action`).

---

## 17. Roadmap triển khai theo task nhỏ

Dựa trên thực tế source code đã kiểm tra (Social đã có phần Moderation/Reports/Logs; Product mới có 2 API backend cơ bản; Video chưa có gì cho Admin), đề xuất chia làm **8 task tuần tự theo dependency** (trong đó nhánh Admin Social tách rõ `01A` Read APIs và `01B` Write APIs):

```text
ADMIN-CONTENT-01 (Audit & Master Design)  [HOÀN THÀNH TÀI LIỆU]
   ├──> ADMIN-SOCIAL-01A (Admin Social Backend Read APIs: list/detail/comments/log names) [ĐÃ HOÀN THÀNH]
   │       ├──> ADMIN-SOCIAL-02 (Admin Social Frontend: Read-only Posts Management) [ĐÃ TRIỂN KHAI - AWAITING PO REVIEW]
   │       └──> ADMIN-SOCIAL-01B (Admin Social Backend Write APIs: Delete & Pin/Priority - chờ PO duyệt đầy đủ) [CHƯA TRIỂN KHAI]
   │               └──> ADMIN-SOCIAL-03 (Social Integration, Browser/E2E & Media Cleanup Verification) [CHƯA TRIỂN KHAI]
   ├──> ADMIN-PRODUCT-01 (Admin Product & Review Backend Audit & Design) [DONE]
   │       └──> ADMIN-PRODUCT-02A (Admin Product & Review Backend + V26) [ĐÃ TRIỂN KHAI - AWAITING PO REVIEW]
   │               └──> ADMIN-PRODUCT-02B (Admin Product Frontend /admin/products) [ĐÃ TRIỂN KHAI - AWAITING PO REVIEW]
   ├──> ADMIN-VIDEO-01 (Audit & Design Admin Video Management) [ĐÃ HOÀN THÀNH TÀI LIỆU - AWAITING PO REVIEW]
   │       └──> ADMIN-VIDEO-02A (Admin Video Backend Read/Write + V25 + Cursor v2) [ĐÃ HOÀN THÀNH]
   │               └──> ADMIN-VIDEO-02B (Admin Video Frontend /admin/videos) [ĐÃ TRIỂN KHAI - AWAITING PO REVIEW]
   │                       └──> ADMIN-VIDEO-03 (Video Integration, Media Cleanup & Browser/E2E) [CHƯA TRIỂN KHAI]
   └──> ADMIN-CONTENT-FINAL (Cross-module Integration, Security, R2 Safety & E2E Acceptance)
```

*(Ghi chú điều chỉnh: Tách `ADMIN-SOCIAL-01` thành `01A` (Read APIs, không cần migration) và `01B` (Write APIs Delete & Pin/Priority, phụ thuộc quyết định PO và migration); tách `ADMIN-PRODUCT` thành `01` (Backend) và `02` (Frontend); giữ `ADMIN-VIDEO-01` gọn thành 1 hoặc 2 sub-task tùy quyết định schema ở mục 16.1).*

---

## 18. Tiêu chí nghiệm thu cho từng task

Mỗi task triển khai phải có tài liệu task riêng trong `docs/admin-content-management/` và đạt đủ các tiêu chí:
- **`ADMIN-CONTENT-01`:** Hoàn thành Master Plan đầy đủ 19 mục, chính xác 100% theo code `main`, phân tách rõ code vs đề xuất, `git diff --check` sạch, không sửa source code.
- **`ADMIN-SOCIAL-01A`:** Hoàn thành các Read API cấp `ROLE_ADMIN`: danh sách bài viết (`GET /api/v1/admin/social/posts` với filter `keyword`, `status`, `authorUserId`, `hasMedia` nhất quán với `mediaCount`, `sort`, `size <= 50`), chi tiết bài viết (`GET /api/v1/admin/social/posts/{postId}`), cây bình luận (`GET /api/v1/admin/social/posts/{postId}/comments` gồm `VISIBLE`/`HIDDEN`/`DELETED`), và bổ sung `actorName`/`targetAuthorName` trong `moderation-logs`; không N+1, không lộ token/signedUrl, có integration tests.
- **`ADMIN-SOCIAL-01B`:** Hoàn thành Write APIs cho Admin Delete (Post/Comment) và Pin/Priority (`is_pinned` + `priority_level` + `priority_until`) theo đúng quyết định PO đã chốt ở Mục 16; tuân thủ chính sách xóa Media/R2 (`detachAllMediaForCascadeCleanup` + `MediaDeleteOutbox` + Safety Gate), giữ `social_reports`/`social_moderation_logs`, có audit trail, concurrency control và unit/integration tests.
- **`ADMIN-SOCIAL-02`:** Mở rộng `/admin/social` thành 3 tab (*Bài viết* mặc định, *Báo cáo*, *Nhật ký kiểm duyệt*) với giao diện **Read-only Posts Management** (tìm kiếm, lọc, phân trang server-side, modal chi tiết + cây bình luận đa tầng); không có chức năng Delete/Priority; giữ nguyên hoạt động tab Báo cáo & Nhật ký; `oxlint` & `vite build` pass.
- **`ADMIN-SOCIAL-03`:** Kiểm thử tích hợp toàn diện Social + Media Cleanup (kể cả concurrency và R2 safety) và kiểm thử trình duyệt/E2E cho `/admin/social`.
- **`ADMIN-PRODUCT-01` & `02`:** Admin tìm kiếm/xem chi tiết/xóa mềm sản phẩm (không ảnh hưởng `order_items`), chỉnh ưu tiên sản phẩm, xem toàn bộ review/log & xóa review theo policy đã duyệt; có route `/admin/products` + menu `Quản lý Sản phẩm`; test đầy đủ.
- **`ADMIN-VIDEO-01`:** Hoàn thành Audit & Design [ADMIN-VIDEO-01-AUDIT-DESIGN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-01-AUDIT-DESIGN.md) (bao gồm Hard Delete, Pin/Priority, Cursor v2, `video_moderation_logs`, Media/R2 Safety), không sửa source code.
- **`ADMIN-VIDEO-02A`, `02B`, `03`:** Triển khai Backend (`V25`, `/api/v1/admin/videos/**`, Cursor v2, `video_moderation_logs`), Frontend (`/admin/videos`), và kiểm thử tích hợp/Media Cleanup/Browser cho Video.
- **`ADMIN-CONTENT-FINAL`:** Kiểm thử chéo toàn bộ 4 khu vực (`/admin/social`, `/admin/products`, `/admin/reviews`, `/admin/videos`, `/admin/media-storage`), xác nhận Pre-Delete Verification Gate hoạt động đúng, bảo mật `ROLE_ADMIN` 100%, cập nhật đồng bộ tài liệu & Progress Log.

---

## 19. Progress Checklist

- [x] `ADMIN-CONTENT-01` – Audit & Master Design (`AWAITING PO REVIEW`)
- [ ] PO phê duyệt các quyết định còn mở tại Mục 16 (mô hình Pin + Priority cho Admin Social đã được chốt; phạm vi Feed và các quyết định khác vẫn còn mở)
- [x] `ADMIN-SOCIAL-01A` – Admin Social Backend Read APIs (`AWAITING PO REVIEW`)
- [ ] `ADMIN-SOCIAL-01B` – Admin Social Backend Write APIs (delete, priority - chờ PO duyệt)
  - [x] Đã triển khai Backend `ADMIN-SOCIAL-01B` (`AWAITING PO REVIEW`)
- [x] `ADMIN-SOCIAL-02` – Admin Social Frontend (Read-only Posts Management – `AWAITING PO REVIEW`)
- [x] `ADMIN-SOCIAL-02B` – Admin Social Frontend Write Controls (Delete & Pin/Priority – `AWAITING PO REVIEW`)
- [ ] `ADMIN-SOCIAL-03` – Admin Social Integration & Verification
- [x] `ADMIN-PRODUCT-01` – Admin Product & Review Backend Audit & Design (`DONE`)
- [x] `ADMIN-PRODUCT-02A` – Admin Product & Review Backend + `V26` (`AWAITING PO REVIEW`)
- [x] `ADMIN-PRODUCT-02B` – Admin Product Frontend (`/admin/products`) (`AWAITING PO REVIEW`)
- [ ] `ADMIN-PRODUCT-02C` – Admin Review Frontend mở rộng (`/admin/reviews`)
- [x] `ADMIN-VIDEO-01` – Audit & Design Admin Video Management (`AWAITING PO REVIEW`)
- [x] `ADMIN-VIDEO-02A` – Admin Video Backend (Read/Write APIs, `V25`, Cursor v2, `video_moderation_logs`) (`DONE`)
- [x] `ADMIN-VIDEO-02B` – Admin Video Frontend (`/admin/videos`) (`AWAITING PO REVIEW`)
- [ ] `ADMIN-VIDEO-03` – Admin Video Integration, Media Cleanup & Browser/E2E Verification
- [ ] `ADMIN-CONTENT-FINAL` – Cross-module Integration & Acceptance
# SOCIAL-00B – RÀ SOÁT VÀ HOÀN THIỆN THIẾT KẾ KỸ THUẬT SOCIAL FEED

**Phiên bản:** 1.1 – Design Review (Synced with LOCKED Decisions)  
**Ngày lập:** 04/12/2026  
**Tài liệu được rà soát:**
- [20-Social-Feed-Business-Design.md](file:///c:/Projects/SmartShop/docs/20-Social-Feed-Business-Design.md) (v1.1)
- [21-Social-Feed-Technical-Analysis.md](file:///c:/Projects/SmartShop/docs/21-Social-Feed-Technical-Analysis.md) (v1.1)

**Trạng thái:** READ-ONLY REVIEW — đã đánh dấu trạng thái sau khi chủ dự án chốt 11 quyết định LOCKED và đồng bộ tài liệu 20 & 21; chưa chỉnh sửa source code, chưa tạo migration.

---

## 1. TỔNG HỢP VẤN ĐỀ PHÁT HIỆN THEO MỨC ĐỘ

| Mã | Mức độ | Nhóm | Trạng thái | Tóm tắt vấn đề |
|---|---|---|---|---|
| **REV-01** | **Critical** | Media | **Đã giải quyết (LOCKED)** | Chốt **không giới hạn thời lượng video**; giữ nguyên kiểm tra định dạng & dung lượng 50 MB của `MediaValidationService` |
| **REV-02** | **Critical** | Identity | **Đã giải quyết (LOCKED)** | Bỏ hoàn toàn danh tính `STORE`; chỉ dùng `USER` (và `ADMIN`); `author_user_id` luôn lấy từ `CustomUserDetails` |
| **REV-03** | **High** | Database | **Còn mở khi code (Đã có thiết kế)** | Counter cache (`reaction_count`, `comment_count`, `share_count`) cần row lock `social_posts FOR UPDATE` / atomic update trong giai đoạn implement, tránh nuốt `DataIntegrityViolationException` |
| **REV-04** | **High** | Database | **Đã giải quyết (LOCKED)** | Chốt nested comment tree **không giới hạn cấp độ**; xóa/ẩn cha sẽ ẩn/xóa toàn bộ hậu duệ; `comment_count` đếm tổng comment `VISIBLE` (gồm gốc + hậu duệ); thiết kế `root_comment_id` + `depth` |
| **REV-05** | **High** | Database | **Còn mở khi code (Đã có thiết kế)** | `social_reports.target_type + target_id` không có FK DB → bắt buộc enforce Soft Delete + `SELECT ... FOR UPDATE` trên đối tượng đích khi implement |
| **REV-06** | **High** | API | **Còn mở khi code (Đã có thiết kế)** | `PUT /posts/{postId}` phải triển khai thuật toán diff `mediaIds` (`toDetach` → `toKeep` reorder → `toAttach`) để tránh lỗi `409 MEDIA_ALREADY_ATTACHED` |
| **REV-07** | **High** | Identity | **Đã giải quyết (LOCKED)** | Không còn danh tính `STORE` nên hết mâu thuẫn reaction/comment `USER` vs `STORE`; ADMIN vẫn giữ quyền đăng bài và chỉ moderation qua `/admin/social/...` |
| **REV-08** | **High** | Feed Ranking | **Còn mở rủi ro vận hành** | Đã bổ sung tie-breaker `ORDER BY score DESC, created_at DESC, id DESC` và giữ cả `RANKED` & `LATEST`; nhưng trọng số chưa tối ưu thực nghiệm và offset pagination có thể lệch nhẹ khi điểm biến động |
| **REV-09** | **Medium** | Media | **Còn lưu ý hạ tầng** | Đã chốt tối đa 5 file (≤ 5 ảnh, ≤ 1 video, được kết hợp); vẫn cần implement check tổng 5 file cho `SOCIAL_POST` trong `MediaLinkService` và chấp nhận rủi ro `PENDING_ATTACH` UUID trên R2 public bucket |
| **REV-10** | **Medium** | Database / Moderation | **Đã giải quyết (LOCKED)** | Chốt Chọn B: xóa bài viết (soft delete) sẽ detach/xóa media ngay cả khi đang có report `PENDING`, đồng thời giữ lại `social_reports` & `social_moderation_logs` |
| **REV-11** | **Medium** | API / Anti-spam | **Còn mở rủi ro spam** | Chốt mỗi lần share hợp lệ đều tăng `share_count` (kể cả cùng 1 user) → **rủi ro spam tăng điểm `RANKED` Feed nếu chưa có rate limiting**; đồng thời đã bổ sung `?authorUserId` và cây comment không N+1 |
| **REV-12** | **Low** | Database | **Đã giải quyết (LOCKED)** | Đã bỏ cột `author_identity_type` và `author_store_id` khỏi `social_posts` & `social_comments` |

---

## 2. CHI TIẾT PHÂN TÍCH VÀ PHƯƠNG ÁN ĐỀ XUẤT

### 2.1. Nhóm Database

#### REV-03 (High) – Counter cache & Xử lý đồng thời khi Reaction / Comment / Share
- **Căn cứ**:
  - `docs/21` mục D.2 đặt `reaction_count`, `comment_count`, `share_count` trên `social_posts`.
  - Trong source code hiện tại, `VideoInteractionService.likeVideo(...)` ([VideoInteractionService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/service/VideoInteractionService.java#L54-L70)) dùng `videoRepository.lockByIdForUpdate(videoId)` + `insertIgnore(...)` để chống race condition và không lưu counter cache trên bảng `videos`.
  - Tại `AGENTS.md` / `ChatService` (MSG-04B), đã từng ghi nhận rủi ro: bắt `DataIntegrityViolationException` trong cùng `@Transactional` có thể khiến JPA/Hibernate đánh dấu transaction `rollback-only`.
- **Vấn đề**:
  - Nếu 2 request `PUT /reaction` hoặc `POST /comments` đến đồng thời mà chỉ đọc rồi `save()`, counter sẽ bị lost update.
  - Nếu `PUT /reaction` đổi từ `LIKE` sang `LOVE`, `reaction_count` không được tăng thêm `+1`; nếu gọi `PUT` với cùng `LIKE`, `reaction_count` cũng không được tăng.
  - Nếu bắt `DataIntegrityViolationException` trong cùng transaction mà không lock trước hoặc không dùng native `INSERT IGNORE` / `ON DUPLICATE KEY UPDATE`, transaction sẽ rollback ngoài ý muốn.
- **Phương án đề xuất & lý do**:
  - **Không** bắt `DataIntegrityViolationException` để nuốt lỗi trong cùng `@Transactional`.
  - Với `PUT/DELETE /reaction`:
    1. Lock dòng `social_posts` bằng `lockByIdForUpdate(postId)` (hoặc `SELECT ... FOR UPDATE` trên `social_posts`) → kiểm tra `status = 'PUBLISHED' && deletedAt IS NULL`.
    2. Thực hiện `findByPostIdAndUserIdForUpdate(postId, userId)` (dưới lock của `social_posts`, các reaction trên cùng `postId` đã được tuần tự hóa, hoặc dùng native `INSERT ... ON DUPLICATE KEY UPDATE` kết hợp `COUNT(*)` / cập nhật `reaction_count` nguyên tử).
    3. Với `comment_count` và `share_count`: cập nhật nguyên tử trong cùng transaction đã lock `social_posts` hoặc dùng `UPDATE social_posts SET comment_count = comment_count + 1 WHERE id = :postId` (và `GREATEST(0, comment_count - :delta)` khi xóa/ẩn).
  - Giữ counter cache trên `social_posts` là hợp lý vì thuật toán Feed `RANKED` cần tính điểm trực tiếp trong SQL mà không phải `LEFT JOIN` + `GROUP BY` toàn bộ bảng `social_post_reactions` và `social_comments`.

#### REV-04 (High) – Định nghĩa chính xác `comment_count` và xử lý comment gốc bị xóa/ẩn
- **Căn cứ**: `docs/20` mục 3.5 & `SOCIAL-BR-14`; `docs/21` mục D.2 & D.3.
- **Vấn đề**:
  - `docs/21` chưa nêu rõ `social_posts.comment_count` đếm **chỉ comment gốc (`parent_comment_id IS NULL`)** hay **tổng comment gốc + reply 1 cấp** có `status = 'VISIBLE'`.
  - Khi comment gốc bị xóa bởi tác giả hoặc `HIDDEN` bởi ADMIN trong khi đã có các reply `VISIBLE`: nếu reply vẫn hiện mồ côi hoặc biến mất âm thầm mà `comment_count` chỉ trừ 1 thì số đếm sẽ sai lệch so với danh sách hiển thị.
- **Phương án đề xuất & lý do**:
  - Đề xuất: `comment_count` đếm **toàn bộ bình luận đang hiển thị công khai** (`status = 'VISIBLE'`, gồm cả comment gốc và reply 1 cấp) — khớp với cách người dùng hiểu tổng số bình luận trên bài viết.
  - Khi **xóa mềm hoặc `HIDE` một comment gốc**: ẩn toàn bộ cụm (trả không hiển thị comment gốc lẫn reply của nó trong API công khai, hoặc giữ placeholder *"Bình luận đã bị xóa"*). Nếu chọn **ẩn cả cụm khi comment gốc bị xóa/ẩn**, khi xóa/ẩn comment gốc phải trừ `1 + countVisibleReplies(parentId)` khỏi `comment_count` (và cộng lại tương ứng nếu ADMIN `RESTORE` comment gốc, chỉ khôi phục các reply không bị tác giả tự xóa). Phương án ẩn cả cụm đơn giản, nhất quán với `SOCIAL-BR-14` và không để reply mồ côi.

#### REV-05 (High) – Rủi ro của `social_reports.target_type + target_id` không có FK trực tiếp
- **Căn cứ**: `docs/21` mục D.2 bảng `social_reports` & `social_moderation_logs`; đối chiếu `V7__add_review_management.sql` và [ReviewReportService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/review/service/ReviewReportService.java#L86-L100).
- **Vấn đề**:
  - Mô hình polymorphic (`target_type`, `target_id`) không thể tạo `FOREIGN KEY` tới cả `social_posts` và `social_comments` trong MariaDB. Nếu đối tượng đích bị hard delete hoặc tạo report đồng thời lúc đối tượng bị xóa, `social_reports` có thể trỏ tới ID không tồn tại.
- **Phương án đề xuất & lý do**:
  - Giữ mô hình `(target_type, target_id)` như `V7` (không thêm cột `post_id` / `comment_id` dư thừa), kết hợp **3 lớp bảo vệ**:
    1. **Cấm hard delete** đối với `social_posts` và `social_comments` (chỉ Soft Delete `status = 'DELETED'`, `deleted_at = now`).
    2. Trong `SocialModerationService.createReport(...)`, **lock đối tượng đích `FOR UPDATE`** (`social_posts` hoặc `social_comments` tùy `target_type`) trước khi `saveAndFlush` `social_reports` (đúng pattern `ReviewReportService.lockReviewTarget`). Chỉ cho phép report khi đối tượng còn `PUBLISHED`/`VISIBLE`.
    3. Ràng buộc `UNIQUE (target_type, target_id, reporter_user_id)` chống báo cáo trùng.

#### REV-10 (Medium) – Xung đột giữa Soft Delete bài viết (detach media) và Report đang `PENDING`
- **Căn cứ**: `docs/20` mục 3.8 & mục 7 ("Không để thao tác xóa nội dung làm mất dữ liệu kiểm toán cần thiết"); `docs/21` mục D.3 & F.1.
- **Vấn đề**: Nếu user xóa bài viết ngay sau khi bị report, `MediaLinkService.detachMedia(...)` sẽ đẩy toàn bộ media vào `media_delete_outbox` và xóa file vật lý trên R2, khiến ADMIN không còn xem được bằng chứng media khi xử lý report `PENDING`.
- **Quyết định đã chốt (LOCKED)**:
  - Áp dụng **Soft Delete** (`status = 'DELETED'`, `deleted_at = now`) cho bài viết; không hard delete `social_posts`, `social_comments`, `social_reports` hoặc `social_moderation_logs`.
  - Khi tác giả xóa bài viết (kể cả khi đang có report `PENDING`), vẫn gọi `MediaLinkService.detachMedia(...)` ngay trong cùng transaction để đưa media không còn tham chiếu hợp lệ vào `media_delete_outbox` và dọn trên Cloudflare R2, đồng thời bảo toàn nguyên vẹn `social_reports` (bao gồm report `PENDING`) và `social_moderation_logs` để phục vụ kiểm toán.

#### REV-12 (Low) – Ràng buộc `author_store_id` theo `author_identity_type`
- **Căn cứ**: `docs/21` mục D.2 bảng `social_posts` và `social_comments`.
- **Phương án đề xuất**: Kiểm tra chặt ở tầng Service (và có thể thêm `CHECK` đơn giản tương thích MariaDB 10.4+: `(author_identity_type <> 'STORE' OR author_store_id IS NOT NULL)`) để bảo đảm bài đăng `STORE` luôn gắn với một `store_id` hợp lệ.

---

### 2.2. Nhóm API

#### REV-06 (High) – Quy tắc thay thế `mediaIds` và `productIds` khi `PUT /api/v1/social/posts/{postId}`
- **Căn cứ**: [MediaLinkService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java#L185-L205); `docs/21` mục C.3 & E (#5).
- **Vấn đề**:
  - `MediaLinkService.attachMedia(...)` chỉ chấp nhận `MediaFile` có trạng thái `PENDING_ATTACH` và ném `409 MEDIA_ALREADY_ATTACHED` nếu media đã có `media_links`.
  - Khi user sửa bài viết (`PUT /posts/{postId}`), payload thường gửi danh sách `mediaIds` mong muốn cuối cùng (gồm cả ảnh cũ giữ lại theo thứ tự mới + ảnh mới vừa upload). Nếu service gọi thẳng `attachMedia` cho toàn bộ `mediaIds` sẽ bị lỗi `409`/`400`.
  - Ngoài ra chưa rõ `mediaIds = null` vs `mediaIds = []` có nghĩa là "giữ nguyên" hay "xóa hết".
- **Phương án đề xuất & lý do**:
  - Quy ước rõ ràng theo REST `PUT` (thay thế toàn bộ trạng thái bài viết):
    - `mediaIds` (mảng, mặc định `[]` nếu null): danh sách cuối cùng theo thứ tự `displayOrder = 0..n-1`.
    - Service thực hiện **diff** trong cùng `@Transactional`:
      1. Lock `SocialPost` `FOR UPDATE`.
      2. Lấy `currentLinks` hiện tại.
      3. `toDetach`: các `mediaId` có trong `currentLinks` nhưng không có trong `requestedMediaIds` → gọi `mediaLinkService.detachMedia(...)` **trước** (để giải phóng slot giới hạn).
      4. `toKeep`: các `mediaId` đã gắn vào chính `postId` này → chỉ cập nhật `displayOrder` nếu thay đổi.
      5. `toAttach`: các `mediaId` mới → gọi `mediaLinkService.attachMedia(...)` (kiểm tra ownership, `PENDING_ATTACH`, limit tổng).
    - Tương tự với `productIds`: diff/replace bảng `social_post_products` theo thứ tự mới.
    - Cuối cùng kiểm tra bất biến: sau khi cập nhật, bài viết **phải** còn ít nhất `content` không rỗng hoặc `mediaIds` không rỗng (`400 POST_EMPTY_CONTENT`).

#### REV-11 (Medium) – Thiếu endpoint Public Store Posts, `replyCount` và chống spam `POST /shares`
- **Căn cứ**: `docs/20` mục 2.2, 3.5, 3.7; `docs/21` mục E.
- **Vấn đề**:
  1. `GET /api/v1/social/posts/me` chỉ phục vụ chính tác giả; cần bổ sung query param `?storeId={id}` trên `GET /api/v1/social/feed` (hoặc `GET /api/v1/stores/{storeId}/social-posts`) để khách xem bài đăng của 1 Store.
  2. `GET /api/v1/social/posts/{postId}/comments` cần trả `replyCount` cho từng comment gốc để Frontend biết có nút *"Xem N phản hồi"* mà không phải gọi API thừa.
  3. `POST /api/v1/social/posts/{postId}/shares`: nếu user bấm liên tục hoặc spam request, `share_count` tăng ảo không kiểm soát và kéo điểm `RANKED` Feed lên bất thường.
- **Phương án đề xuất & lý do**:
  - Với `POST /shares`: quy định **1 user chỉ tính tăng `share_count` tối đa 1 lần trên 1 bài viết trong khoảng cooldown (hoặc mỗi user chỉ ghi nhận 1 share hợp lệ / post trong MVP)** nếu dùng `share_count` cho Feed ranking, hoặc giữ `POST /shares` trả về link công khai + idempotent theo chính sách được chốt.

---

### 2.3. Nhóm Media

#### REV-01 (Critical) – Xác minh thời lượng Video ≤ 60 giây ở Backend
- **Căn cứ**: `docs/20` mục 3.2 & 8.2; `docs/21` mục A.4 & J.2; [pom.xml](file:///c:/Projects/SmartShop/backend/pom.xml); [MediaValidationService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaValidationService.java#L21-L49).
- **Vấn đề**:
  - `MediaValidationService` hiện chỉ đọc 64 byte header đầu tiên để nhận diện MP4/WebM và kiểm tra dung lượng `maxVideoBytes = 50 MB`. `pom.xml` không có thư viện đọc metadata video (`jcodec`, `mp4parser`, hay `ffprobe`).
  - Nếu chỉ kiểm tra thời lượng ≤ 60s ở Frontend, người dùng vẫn có thể gọi trực tiếp `POST /api/v1/media/upload?purpose=SOCIAL_POST` bằng curl/Postman với video 5 phút nén dưới 50 MB.
- **Phương án đề xuất & lý do**:
  - Có 2 hướng rõ ràng trình người dùng chốt:
    - **Phương án A (Khuyến nghị cho MVP nếu muốn kiểm soát chặt ở Backend mà không cài `ffprobe`)**: Tận dụng `MultipartFile` lúc upload `SOCIAL_POST` (hoặc khi `VIDEO_SHOPPING` cần) để đọc duration box `mvhd` (MP4) / EBML `Duration` (WebM) bằng bộ parser Java thuần gọn nhẹ, hoặc chấp nhận dùng thêm 1 thư viện Java nhẹ nếu được phê duyệt. Lưu ý: nếu `moov` box nằm ở cuối file MP4 (chưa `faststart`), cần đọc stream qua file tạm (tối đa 50 MB).
    - **Phương án B (Khuyến nghị nếu ưu tiên đơn giản hạ tầng)**: Backend chỉ khóa cứng dung lượng **50 MB** (`MediaUploadProperties`), Frontend kiểm tra UX ≤ 60s trước khi upload (tương đồng với `VIDEO_SHOPPING` hiện tại trong SmartShop).

#### REV-09 (Medium) – Giới hạn số ảnh/video, tổng tệp và Public Bucket trước attach
- **Căn cứ**: [MediaLinkService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java#L447-L497); [MediaService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/media/service/MediaService.java#L128-L143).
- **Vấn đề**:
  - `MediaLinkService.validateEntityMediaLimits(...)` hiện chỉ kiểm tra tổng số tệp (`<= 5`) riêng cho nhánh `entityType == MediaEntityType.MESSAGE`, còn các entity khác chỉ kiểm tra theo từng cặp `(purpose, mediaType)` (`IMAGE <= 5`, `VIDEO <= 1`, tức tổng có thể lên 6).
  - Ngoài ra, `MediaService.uploadMedia` trả `publicUrl` ngay ở trạng thái `PENDING_ATTACH` với key `public/social-post/{uuid}.ext`.
- **Phương án đề xuất & lý do**:
  - Khi bổ sung `MediaEntityType.SOCIAL_POST`, bổ sung kiểm tra tổng tệp tương tự `MESSAGE` (ví dụ tổng `<= 5`, trong đó `IMAGE <= 5`, `VIDEO <= 1` — hoặc cấm vừa kèm video vừa kèm ảnh nếu nghiệp vụ muốn tách rõ).
  - Xử lý lỗi giữa upload → tạo post → attach: `MediaService.uploadMedia` chạy độc lập trước; khi `POST /social/posts` lỗi (do validation hoặc lỗi attach), Frontend giữ nguyên `mediaId` để user sửa và submit lại (hoặc bỏ chọn); nếu user thoát trang, `MediaCleanupJob` tự xóa sau 24h (`pendingAttachTtlHours = 24`).

---

### 2.4. Nhóm Identity & Permission

#### REV-02 (Critical) – Khóa cứng quy tắc xác định danh tính tác giả ở Backend
- **Căn cứ**: `docs/20` mục 2.1, 2.2, 2.3; [StoreRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/store/repository/StoreRepository.java#L15-L21).
- **Vấn đề**: Phải tuyệt đối cấm Frontend gửi `authorUserId` hoặc `authorStoreId`.
- **Phương án đề xuất**:
  - Request DTO chỉ nhận `authorIdentityType` (`USER` | `STORE` | `ADMIN`).
  - Backend map từ `CustomUserDetails`:
    - `USER`: hợp lệ với mọi tài khoản `ACTIVE` (`CUSTOMER`, `SELLER`, `ADMIN`); `authorStoreId = null`.
    - `STORE`: bắt buộc có role `SELLER` + `StoreRepository.findByUserId(userId)` tồn tại và `store.status == ACTIVE && store.deletedAt == null`; Backend tự gán `authorStoreId = store.getId()`.
    - `ADMIN`: bắt buộc có role `ADMIN`; `authorStoreId = null`.

#### REV-07 (High) – Danh tính khi Reaction / Comment & Ranh giới quyền ADMIN
- **Căn cứ**: `docs/20` mục 2.2, 2.3; `docs/21` mục B & J.6.
- **Vấn đề**:
  - `docs/20` mục 2.2 ghi STORE được *"Tương tác và phản hồi bình luận"*, nhưng nếu cho phép 1 tài khoản Seller vừa thả reaction với tư cách `USER` vừa thả reaction với tư cách `STORE` trên cùng 1 bài viết sẽ vi phạm `SOCIAL-BR-07` (*"Một user chỉ có một reaction hiện tại trên một bài viết"*).
  - Cần khẳng định rõ ADMIN không dùng `PUT/DELETE /social/posts/{postId}` của tác giả để sửa/xóa bài viết của USER/STORE; ADMIN chỉ dùng API moderation (`HIDE`/`RESTORE`).
- **Phương án đề xuất & lý do**:
  - **Reaction**: luôn gắn theo `user_id` (`UNIQUE(post_id, user_id)`), không tách danh tính `STORE` cho reaction.
  - **Comment**: cho phép `authorIdentityType = STORE` khi user là chủ Store `ACTIVE` (ít nhất trên bài viết của chính Store hoặc bài viết có gắn sản phẩm của Store, hoặc toàn bộ bài công khai nếu người dùng chọn) — cần người dùng chốt phạm vi.

---

### 2.5. Nhóm Feed Ranking

#### REV-08 (High) – Rà soát công thức `EngagementScore / (AgeHours + 2)^1.5`
- **Căn cứ**: `docs/20` mục 3.3 & 8.1; `docs/21` mục G.1 & G.2.
- **Phân tích chi tiết**:
  1. **Thành phần & trọng số**: `docs/21` đề xuất `EngagementScore = 1 + 1.0*reaction_count + 2.0*comment_count + 1.5*share_count`. Đây là heuristic hợp lý về mặt trực giác (bình luận tốn công sức hơn reaction, share lan tỏa cao hơn reaction), **nhưng chưa có dữ liệu hành vi thực tế của SmartShop nên không được coi là công thức tối ưu cuối cùng**.
  2. **Bài viết mới có bị chìm không?**:
     - Ở `AgeHours = 0`, bài mới không có tương tác có điểm `1 / 2^1.5 ≈ 0.353`.
     - Bài cũ 24h có 50 tương tác (`EngagementScore = 51`) có điểm `51 / 26^1.5 ≈ 0.385` (vẫn cao hơn bài mới 0 tương tác một chút).
     - Bài cũ 7 ngày (`168h`) có 500 tương tác (`501 / 170^1.5 ≈ 0.226`) sẽ tụt xuống dưới bài mới đăng (`0.353`).
     - Như vậy bài mới không bị bài quá cũ đè chết, nhưng trong 24h đầu vẫn xếp sau bài có tương tác tốt trong ngày — đúng mục tiêu `docs/20` mục 3.3.
  3. **Tie-breaker**: `docs/21` chưa ghi tường minh tie-breaker trong SQL. Bắt buộc dùng `ORDER BY score DESC, created_at DESC, id DESC` để thứ tự tất định khi 2 bài bằng điểm.
  4. **Tính ổn định phân trang**: Với `RANKED` (score thay đổi liên tục theo thời gian và tương tác), phân trang offset (`page`, `size`) có thể bị trùng/lệch nhẹ 1-2 item khi user cuộn chậm. Tuy nhiên với MVP không dùng Redis/snapshot session, đây là đánh đổi chấp nhận được; đồng thời Frontend có thể deduplicate theo `post.id` khi nối trang.
  5. **Tab `RANKED` và `LATEST`**: Nên giữ cả hai (`?sort=RANKED` mặc định và `?sort=LATEST`). `LATEST` sử dụng trực tiếp index `(status, created_at, id)` cực nhanh và ổn định tuyệt đối.

---

## 3. RỦI RO KỸ THUẬT CÒN MỞ & CÂU HỎI CẤU HÌNH TRƯỚC KHI CODE

Toàn bộ **11 quyết định nghiệp vụ** trong `docs/20` đã được chốt **LOCKED** (không còn câu hỏi nghiệp vụ về danh tính, thời lượng video, giới hạn media/sản phẩm, nested comment, xóa bình luận/bài viết, share, kiểm duyệt, Feed, hay thông báo).

Tuy nhiên, **không phải mọi rủi ro kỹ thuật đều đã hết** — các điểm sau cần được lưu ý/chốt cấu hình khi bước vào triển khai `SOCIAL-01`..`SOCIAL-05`:

1. **Chống spam `POST /shares` (REV-11 – Quan trọng)**:
   - Theo quyết định LOCKED #7, mỗi lần chia sẻ hợp lệ đều tăng `share_count` (kể cả cùng 1 user). Vì `share_count` nằm trong công thức `RANKED` Feed và repo hiện **chưa có** rate limiter chung, cần chốt có áp dụng rate limit ở Backend (ví dụ giới hạn số request `POST /shares`, `POST /comments`, `POST /posts` theo `userId`/phút) hay giao cho Nginx/API Gateway.
2. **Độ trôi phân trang & trọng số `RANKED` Feed (REV-08)**:
   - Công thức `EngagementScore / (AgeHours + 2)^1.5` chưa có dữ liệu thực nghiệm; trọng số cần đưa ra `application.properties` để tinh chỉnh không cần sửa code. Offset pagination trên danh sách điểm động vẫn có khả năng lệch nhẹ 1-2 item khi cuộn chậm (Frontend cần deduplicate theo `post.id`).
3. **Tính toàn vẹn khi implement (REV-03, REV-05, REV-06, REV-09)**:
   - Phải đảm bảo trong giai đoạn code + test: lock `social_posts FOR UPDATE` khi cập nhật counter; lock target `FOR UPDATE` khi tạo `social_reports`; thuật toán diff `mediaIds` ở `PUT /posts/{id}`; và xử lý toàn bộ cây hậu duệ khi xóa/ẩn comment nhiều cấp tương thích MariaDB 10.4.32.
4. **Public Bucket `PENDING_ATTACH` (REV-09)**:
   - Chấp nhận rủi ro tối thiểu từ `UUID v4` trên R2 `publicBucket` trong 24h trước khi `MediaCleanupJob` dọn (chưa cần bucket trung gian).

---

## 4. TRẠNG THÁI ĐỒNG BỘ VÀO TÀI LIỆU 20 VÀ 21

Tất cả các mục cần cập nhật đã được **đồng bộ hoàn tất** vào:
- [20-Social-Feed-Business-Design.md](file:///c:/Projects/SmartShop/docs/20-Social-Feed-Business-Design.md) (v1.1): Bỏ danh tính `STORE`, giữ `USER` & `ADMIN`, chốt giới hạn 5 media (≤ 5 ảnh, ≤ 1 video, kết hợp), không giới hạn duration video, tối đa 5 sản phẩm/bài, nested comment tree không giới hạn cấp độ, xóa cha ẩn/xóa cả chuỗi hậu duệ, xóa bài xóa media ngay kể cả khi có report `PENDING`, mỗi lần share đều tăng `share_count`, post-moderation, `RANKED` + `LATEST`, hoãn Notification.
- [21-Social-Feed-Technical-Analysis.md](file:///c:/Projects/SmartShop/docs/21-Social-Feed-Technical-Analysis.md) (v1.1): Bỏ `author_identity_type`/`author_store_id`, bổ sung `root_comment_id` + `depth` cho cây bình luận nhiều cấp trên MariaDB 10.4.32 (kèm batch-load chống N+1 và xóa/ẩn hậu duệ nhất quán), thuật toán diff `mediaIds` cho `PUT /posts/{id}`, row lock & atomic counter, tie-breaker `ORDER BY score DESC, created_at DESC, id DESC`, và cập nhật mục J chỉ giữ các vấn đề kỹ thuật còn mở.

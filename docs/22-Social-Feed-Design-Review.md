# SOCIAL-00B – RÀ SOÁT VÀ HOÀN THIỆN THIẾT KẾ KỸ THUẬT SOCIAL FEED

**Phiên bản:** 1.0 – Design Review  
**Ngày lập:** 04/12/2026  
**Tài liệu được rà soát:**
- [20-Social-Feed-Business-Design.md](file:///c:/Projects/SmartShop/docs/20-Social-Feed-Business-Design.md)
- [21-Social-Feed-Technical-Analysis.md](file:///c:/Projects/SmartShop/docs/21-Social-Feed-Technical-Analysis.md)

**Trạng thái:** READ-ONLY REVIEW — chưa chỉnh sửa source code, chưa tạo migration, chưa chốt thay đổi nghiệp vụ.

---

## 1. TỔNG HỢP VẤN ĐỀ PHÁT HIỆN THEO MỨC ĐỘ

| Mã | Mức độ | Nhóm | Tóm tắt vấn đề |
|---|---|---|---|
| **REV-01** | **Critical** | Media | Video duration ≤ 60s mới kiểm tra ở Frontend, chưa có cơ chế xác minh ở Backend (`pom.xml` & `MediaValidationService`) |
| **REV-02** | **Critical** | Identity | Cần khóa cứng quy tắc Backend tự suy ra `authorUserId` / `authorStoreId`, không tin payload từ Frontend |
| **REV-03** | **High** | Database | Counter cache (`reaction_count`, `comment_count`, `share_count`) có nguy cơ lệch dữ liệu khi concurrent write và rollback-only khi bắt `DataIntegrityViolationException` |
| **REV-04** | **High** | Database | Chưa định nghĩa rõ `comment_count` đếm comment gốc, reply hay cả hai; chưa chốt hành vi khi xóa/ẩn comment gốc có reply |
| **REV-05** | **High** | Database | `social_reports.target_type + target_id` không có FK trực tiếp ở tầng DB |
| **REV-06** | **High** | API | `PUT /api/v1/social/posts/{postId}` chưa đặc tả cơ chế diff `mediaIds` (giữ ảnh cũ, đổi `displayOrder`, gỡ ảnh cũ, thêm ảnh `PENDING_ATTACH`) |
| **REV-07** | **High** | Identity | Chưa chốt nhất quán danh tính khi Seller reaction/comment (`USER` vs `STORE`) và ranh giới quyền ADMIN không dùng endpoint author |
| **REV-08** | **High** | Feed Ranking | Thiếu tie-breaker trong `ORDER BY`, chưa làm rõ nhược điểm offset pagination khi điểm ranking biến động và chưa khẳng định tính tối ưu thực nghiệm |
| **REV-09** | **Medium** | Media | `MediaPurpose.SOCIAL_POST` cần enforce cả giới hạn theo từng loại (`IMAGE`/`VIDEO`) và tổng số tệp; `PENDING_ATTACH` trên Public Bucket |
| **REV-10** | **Medium** | Database / Moderation | Xung đột giữa Soft Delete bài viết (detach & xóa media khỏi R2) và điều tra báo cáo vi phạm đang `PENDING` |
| **REV-11** | **Medium** | API | Thiếu endpoint xem bài viết công khai theo Store (`/stores/{storeId}/posts`), chi tiết `replyCount` trong `SocialCommentResponse` và chống spam `POST /shares` |
| **REV-12** | **Low** | Database | Cần bổ sung chuẩn `CHK`/validation cho `author_store_id` khi `author_identity_type = 'STORE'` và giữ cấu hình trọng số Feed linh hoạt |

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
- **Phương án đề xuất & lý do**:
  - Nếu bài viết **không** có report `PENDING`: detach & xóa media qua `MediaLinkService.detachMedia` bình thường để tiết kiệm dung lượng R2.
  - Nếu bài viết **đang có report `PENDING`**: cần chốt với người dùng xem có giữ `snapshot_protected = true` (hoặc tạm hoãn detach media cho tới khi ADMIN xử lý xong report) hay chấp nhận xóa media khi tác giả tự xóa bài.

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

## 3. NỘI DUNG CẦN NGƯỜI DÙNG QUYẾT ĐỊNH TRƯỚC KHI CODE

1. **Xác minh thời lượng video ≤ 60s ở Backend**:
   - Chọn **Phương án A** (viết parser MP4/WebM kiểm tra duration ở Backend, chấp nhận đọc stream/file tạm tối đa 50 MB) hay **Phương án B** (Backend chỉ khóa 50 MB như `VIDEO_SHOPPING`, check 60s ở Frontend)?
2. **Định nghĩa `comment_count` và xử lý comment gốc bị xóa/ẩn**:
   - Xác nhận `comment_count` đếm **tổng comment `VISIBLE` (gồm cả comment gốc + reply 1 cấp)**, và khi comment gốc bị xóa/ẩn thì **ẩn cả cụm reply con** (hay giữ placeholder *"Bình luận đã bị xóa"*)?
3. **Danh tính `STORE` khi bình luận**:
   - Seller được bình luận dưới danh nghĩa `STORE` trên **mọi bài viết công khai**, hay chỉ trên **bài viết của chính Store / bài có gắn sản phẩm của Store**?
4. **Giới hạn media & trộn ảnh/video trên 1 bài viết**:
   - Chốt: tối đa **5 ảnh + 1 video (tổng ≤ 5 tệp)** giống `CHAT_MEDIA`, hay cho phép tối đa **5 ảnh HOẶC 1 video** (không trộn)?
5. **Cleanup media khi tác giả xóa bài đang có Report `PENDING`**:
   - Cho phép detach & xóa media ngay khi tác giả xóa bài, hay **giữ lại media (`snapshot_protected`)** cho tới khi ADMIN xử lý xong report `PENDING`?
6. **Cơ chế `POST /shares`**:
   - Chỉ đếm tối đa **1 lượt share hợp lệ / user / bài viết** (chống spam tăng điểm Feed) hay đếm mọi lần chia sẻ?
7. **Các điểm đã liệt kê ở `docs/21` mục J** (số sản phẩm tối đa = 5; reply = 1 cấp; kiểm duyệt Post-moderation hiển thị ngay; trọng số Feed cấu hình qua `application.properties`; hoãn Notification sang giai đoạn sau).

---

## 4. DANH SÁCH THAY ĐỔI CẦN CẬP NHẬT VÀO TÀI LIỆU 20 VÀ 21

### Cần cập nhật vào `docs/20-Social-Feed-Business-Design.md` (sau khi người dùng chốt mục 3)
1. Mục 3.2: Chốt giới hạn số ảnh, số video, tổng tệp, và chính sách kiểm soát thời lượng video (Backend vs Frontend).
2. Mục 3.5 & 4 (`SOCIAL-BR-14`): Làm rõ quy tắc khi comment gốc bị xóa/ẩn (ẩn cả cụm hay giữ placeholder) và định nghĩa `comment_count`.
3. Mục 2.2: Làm rõ phạm vi danh tính `STORE` khi bình luận/reaction.
4. Mục 3.7: Làm rõ quy tắc đếm lượt share (chống spam/trùng lặp).
5. Mục 8: Chuyển các mục đã được người dùng chốt sang bảng quyết định ở mục 1.3.

### Cần cập nhật vào `docs/21-Social-Feed-Technical-Analysis.md`
1. Mục C.3 & E (`PUT /api/v1/social/posts/{postId}`): Bổ sung đặc tả chi tiết thuật toán **diff `mediaIds`** (`toDetach` → giữ `toKeep` cập nhật `displayOrder` → `toAttach` chỉ cho `PENDING_ATTACH`), tránh lỗi `409 MEDIA_ALREADY_ATTACHED` của `MediaLinkService`.
2. Mục D.2 & D.3:
   - Ghi rõ cơ chế **atomic counter update / row lock `social_posts FOR UPDATE`** cho `reaction_count`, `comment_count`, `share_count` (không nuốt `DataIntegrityViolationException` trong cùng `@Transactional`).
   - Ghi rõ cơ chế **lock đối tượng đích `FOR UPDATE`** trước khi tạo `social_reports` + cấm hard delete `social_posts`/`social_comments`.
   - Làm rõ định nghĩa `comment_count` và xử lý `media_delete_outbox` nếu bài viết có report `PENDING`.
3. Mục E: Bổ sung filter `?storeId=` trên Feed (hoặc `/stores/{storeId}/social-posts`), field `replyCount` trong `SocialCommentResponse`, và ràng buộc chống spam cho `POST /shares`.
4. Mục F.1: Bổ sung ràng buộc tổng số tệp cho `MediaEntityType.SOCIAL_POST` trong `MediaLinkService.validateEntityMediaLimits` và phương án xác minh video duration theo quyết định của người dùng.
5. Mục G.1 & G.2: Bổ sung tie-breaker `ORDER BY score DESC, created_at DESC, id DESC`, đưa trọng số vào `@ConfigurationProperties`, và ghi nhận rõ đánh đổi phân trang offset trên `RANKED` (kèm deduplicate ở Frontend).

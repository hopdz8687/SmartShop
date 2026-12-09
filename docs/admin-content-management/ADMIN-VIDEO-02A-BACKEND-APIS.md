# ADMIN-VIDEO-02A – Backend Read/Write APIs, V25 Migration & Cursor V2

- **Trạng thái:** `DONE` (Đã cập nhật làm rõ mục 5.4 theo review của PO)
- **Branch:** `main`
- **Phạm vi:** Backend only (`V25`, Admin Video Read/Write APIs, `video_moderation_logs`, Public Video Feed Pin/Priority & Cursor V2, Integration Tests). Không sửa Frontend, không commit/push Git.

---

## 1. Mục tiêu và phạm vi thực hiện

Triển khai phân hệ Backend cho Admin Video Management theo thiết kế đã được PO phê duyệt trong [ADMIN-VIDEO-01-AUDIT-DESIGN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-VIDEO-01-AUDIT-DESIGN.md):
- Flyway migration `V25` mở rộng bảng `videos` với các cột Pin/Priority và tạo bảng `video_moderation_logs`.
- Admin Read APIs (`/api/v1/admin/videos/**`): danh sách video (filter, sort, pagination), chi tiết video, cây bình luận, nhật ký kiểm duyệt.
- Admin Write APIs: Hard Delete Video, Hard Delete Comment (cascade replies), cập nhật Pin/Priority, Reset Priority.
- Tích hợp Pin/Priority vào Public Video Feed (`VideoService.getFeed` / `VideoRepository`) cùng Keyset Cursor V2 (`v2|<effectivePinned>|<effectivePriority>|<createdAt>|<id>`) và tương thích ngược Cursor V1.
- Đảm bảo Media Cleanup qua `MediaLinkService.detachAllMediaForCascadeCleanup(...)` + `MediaDeleteOutbox` + Safety Gate (không gọi xóa R2 trực tiếp).

---

## 2. Flyway Migration `V25`

File: [V25__add_video_admin_pin_priority_and_logs.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V25__add_video_admin_pin_priority_and_logs.sql)

### 2.1. Mở rộng bảng `videos`
- `is_pinned TINYINT(1) NOT NULL DEFAULT 0`
- `priority_level INT NOT NULL DEFAULT 0` + `CONSTRAINT chk_videos_priority_level CHECK (priority_level >= 0 AND priority_level <= 1000)`
- `priority_until DATETIME(3) NULL`
- `priority_updated_at DATETIME(3) NULL`
- `priority_updated_by BIGINT NULL` + `CONSTRAINT fk_videos_priority_updated_by FOREIGN KEY (priority_updated_by) REFERENCES users(id)`
- Index: `KEY idx_videos_feed_priority (is_pinned, priority_level, priority_until, created_at, id)`

### 2.2. Tạo bảng `video_moderation_logs`
- Cột: `id`, `target_type`, `target_id`, `target_author_user_id`, `actor_user_id`, `action`, `before_state`, `after_state`, `reason`, `created_at`.
- **Không** tạo FK từ `target_id` tới `videos` hay `video_comments` để log vẫn được bảo toàn sau Hard Delete.
- FK `target_author_user_id` và `actor_user_id` tham chiếu `users(id)`.
- Index: `idx_video_mod_logs_target (target_type, target_id, created_at)`, `idx_video_mod_logs_actor (actor_user_id, created_at)`.

---

## 3. Entities, Repositories & DTOs

### 3.1. Entities & Enums
- [Video.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/entity/Video.java): bổ sung `pinned`, `priorityLevel`, `priorityUntil`, `priorityUpdatedAt`, `priorityUpdatedBy`.
- [VideoModerationTargetType.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/entity/VideoModerationTargetType.java): `VIDEO`, `VIDEO_COMMENT`.
- [VideoModerationAction.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/entity/VideoModerationAction.java): `ADMIN_DELETE_VIDEO`, `ADMIN_DELETE_COMMENT`, `PIN_VIDEO`, `UNPIN_VIDEO`, `UPDATE_PRIORITY`, `RESET_PRIORITY`.
- [VideoModerationLog.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/entity/VideoModerationLog.java): JPA entity ánh xạ bảng `video_moderation_logs`.

### 3.2. Repositories
- [VideoRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/repository/VideoRepository.java):
  - `findFeedFirstPage(LocalDateTime now, Pageable pageable)` và `findFeedAfterCursorV2(...)` với biểu thức `effectivePinned` và `effectivePriority` đánh giá tại thời điểm truy vấn (`priorityUntil IS NULL OR priorityUntil > :now`).
  - Giữ các `default` overload `findFeedFirstPage(Pageable)` và `findFeedAfterCursor(...)` tương thích ngược.
  - `findAllForAdmin(...)` và `findAllForAdminOrderByPriority(...)` phục vụ Admin list với bộ lọc `keyword`, `userId`, `productId`, `pinnedOnly`.
- [VideoCommentRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/repository/VideoCommentRepository.java): bổ sung `lockIdsByVideoIdOrderByIdAsc(Long videoId)` để khóa comment theo thứ tự ID tăng dần trước khi xóa.
- [VideoModerationLogRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/repository/VideoModerationLogRepository.java): truy vấn lọc theo `targetType`, `targetId`, `actorUserId`, `action`.

### 3.3. DTOs
- Request: `AdminVideoActionRequest` (`reason`, tối đa 1000 ký tự), `UpdateVideoPriorityRequest` (`pinned`, `priorityLevel` 0..1000, `priorityUntil`, `clearPriorityUntil`, `reason`).
- Response: `AdminVideoSummaryResponse`, `AdminVideoDetailResponse`, `AdminVideoPriorityResponse`, `VideoModerationLogResponse`.

---

## 4. API đã triển khai

Controller: [AdminVideoController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/controller/AdminVideoController.java) (`/api/v1/admin/videos`, `@PreAuthorize("hasRole('ADMIN')")`)

| Method | Endpoint | Chức năng |
|---|---|---|
| `GET` | `/api/v1/admin/videos` | Danh sách video toàn hệ thống (`keyword`, `userId`, `productId`, `pinnedOnly`, `page`, `size` max 50, `sort`: `newest` / `oldest` / `priority`) |
| `GET` | `/api/v1/admin/videos/{videoId}` | Chi tiết video (publisher, product, media an toàn, likeCount, commentCount, thông tin Pin/Priority) |
| `GET` | `/api/v1/admin/videos/{videoId}/comments` | Danh sách comment phân trang theo root comment kèm replies |
| `GET` | `/api/v1/admin/videos/moderation-logs` | Nhật ký kiểm duyệt (`targetType`, `targetId`, `actorUserId`, `action`, `page`, `size`) |
| `DELETE` | `/api/v1/admin/videos/{videoId}` | Hard Delete Video + phụ thuộc + detach Media qua Outbox + ghi log `ADMIN_DELETE_VIDEO` |
| `DELETE` | `/api/v1/admin/videos/{videoId}/comments/{commentId}` | Hard Delete Comment (cascade replies nếu là root) + detach Media + ghi log `ADMIN_DELETE_COMMENT` |
| `PUT` | `/api/v1/admin/videos/{videoId}/priority` | Cập nhật Pin/Priority (`pinned`, `priorityLevel`, `priorityUntil`, `clearPriorityUntil`, `reason`) |
| `POST` | `/api/v1/admin/videos/{videoId}/priority/reset` | Reset `pinned=false`, `priorityLevel=0`, `priorityUntil=null` + ghi log `RESET_PRIORITY` |

---

## 5. Xử lý nghiệp vụ, Concurrency, Media Cleanup & Cursor V2

### 5.1. Hard Delete & Lock Ordering
- **Delete Video** (`AdminVideoService.deleteVideo`):
  1. Xác thực Admin hiện tại (`AuthenticationPrincipal`), lock `Video` bằng `PESSIMISTIC_WRITE`.
  2. Snapshot metadata (caption, author, productId, counts) trước khi xóa.
  3. Lock toàn bộ Comment IDs theo thứ tự `id ASC`.
  4. Gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO, List.of(videoId))` và `detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIds)`.
  5. Xóa `video_likes`, `video_comment_likes`, replies, root comments, sau đó `videoRepository.deleteById(videoId)` và `flush()`.
  6. Ghi `VideoModerationLog` dùng `userRepository.getReferenceById(...)` (tránh entity detached sau `@Modifying(clearAutomatically = true)`).
- **Delete Comment** (`AdminVideoService.deleteComment`):
  - Giữ đúng thứ tự khóa giống `VideoInteractionService.createComment`: **lock Video trước, lock Comment sau** (và lock replies theo `id ASC` nếu là root comment) để tránh deadlock.
  - Detach Media (`VIDEO_COMMENT`), xóa `video_comment_likes`, xóa replies, xóa comment, ghi `VideoModerationLog`.

### 5.2. Media Cleanup & Bảo mật dữ liệu
- Không gọi trực tiếp Cloudflare R2 từ Controller hay Service Video; toàn bộ đi qua `MediaLinkService.detachAllMediaForCascadeCleanup(...)` -> `MediaDeleteOutbox` -> `MediaReferenceSafetyService` (Pre-Delete Verification Gate & Snapshot Protection).
- Response DTO chỉ trả metadata Media an toàn (`mediaFileId`, `mediaUrl`, `mimeType`, `width`, `height`, `durationMs`, `sortOrder`), không trả `storageKey`, `uploadToken`, `claimToken`, hoặc signed URL nội bộ.

### 5.3. Public Video Feed & Keyset Cursor V2
- [VideoService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/video/service/VideoService.java):
  - Áp dụng Pin/Priority **chỉ cho Public Video Feed** (`getFeed`), không áp dụng cho `getMyVideos` hay `getPublicUserVideos`.
  - Thứ tự: `effectivePinned DESC`, `effectivePriority DESC`, `createdAt DESC`, `id DESC` (đánh giá `priorityUntil` theo thời gian thực `APP_ZONE = Asia/Ho_Chi_Minh`).
  - Cursor V2 format (Base64URL): `v2|<effectivePinned>|<effectivePriority>|<createdAt>|<id>`.
  - Tương thích ngược Cursor V1 (`<createdAt>|<id>`):
    - `decodeCursor(cursor, now)` dùng `id` từ Cursor V1 để truy xuất `Video` hiện tại qua `videoRepository.findById(id)` và tính `effectivePinned`, `effectivePriority` theo **cùng quy tắc và cùng `now`** (`Asia/Ho_Chi_Minh`) với Public Feed trước khi truyền vào `findFeedAfterCursorV2(...)`.
    - Nếu video trong Cursor V1 không còn tồn tại (đã bị xóa), fallback an toàn về `(0, 0, createdAt, id)` để tránh lỗi và tiếp tục phân trang nhóm mặc định từ mốc `(createdAt, id)`. (Lưu ý: nếu video bị xóa từng được ghim/ưu tiên, V1 cursor không mang sẵn tuple `(pinned, priority)` nên fallback sẽ tiếp tục từ vị trí `(0, 0, createdAt, id)`).

### 5.4. Hành vi & giới hạn khi thứ tự Public Feed thay đổi giữa các trang (Mutable Ordering)
- **Đảm bảo đạt được với Keyset Cursor V2:**
  - **Thêm video mới** (mặc định `pinned=false, priority=0`) giữa trang 1 và trang 2:
    - Nếu cursor đang ở nhóm Pin/Priority (`(1, P)` hoặc `(0, P)` với `P > 0`), video mới mặc định `(0, 0)` nằm phía sau cursor nên có thể xuất hiện ở các trang tiếp theo.
    - Nếu cursor đã ở nhóm `(0, 0)`, video mới có `createdAt` mới hơn cursor nằm phía trước vị trí cursor nên **không xuất hiện trong phiên cuộn hiện tại** (missing items trong phiên cuộn, chỉ thấy khi refresh trang 1). Do đó không thể khẳng định tuyệt đối rằng thêm video mới luôn không gây missing items.
    - Các video cũ hơn đứng sau cursor không bị dịch chuyển offset như `OFFSET/LIMIT` và không bị trùng lặp.
  - **Xóa video** (kể cả xóa video ở biên trang 1 hoặc ở trang 2) giữa hai lần tải: Cursor V2 mang sẵn `(effectivePinned, effectivePriority, createdAt, id)` nên không phụ thuộc row tại cursor còn tồn tại, trả HTTP 200 và không làm sót các video còn lại.
  - Thứ tự mỗi trang luôn phản ánh trạng thái Pin/Priority/Expiry mới nhất tại thời điểm truy vấn.
- **Giới hạn cố hữu của live keyset pagination (chưa có snapshot isolation):**
  - **Pin hoặc tăng `priorityLevel`** cho một video đang ở trang 2+ sau khi trang 1 đã tải (và cursor đã ở nhóm thấp hơn): video đó nhảy lên trước vị trí cursor hiện tại nên **không xuất hiện ở trang 2** (bị bỏ sót trong phiên cuộn hiện tại; thấy lại khi refresh trang 1).
  - **Unpin, giảm `priorityLevel`, hoặc `priorityUntil` hết hạn** đối với video đã hiển thị ở trang 1: video rơi xuống nhóm `(0, 0)` phía sau cursor hiện tại nên **có thể xuất hiện lại ở trang sau** (duplicate trong phiên cuộn).
  - Deduplicate ở Frontend chỉ ẩn được phần tử trùng, không giải quyết được phần tử bị nhảy lên trước cursor (missing items).
- **Đánh đổi kiến trúc:** Giữ stateless Keyset Cursor V2 thay vì xây dựng Redis feed snapshot (`snapshotToken` + TTL) để tránh tăng độ phức tạp hạ tầng ngoài phạm vi MVP; nếu sau này cần strict snapshot consistency giữa các trang, có thể bổ sung snapshot cache theo session/feed-version.

---

## 6. Kiểm thử và Build thực tế

### 6.1. Integration Tests (`AdminVideoIntegrationTest`)
File: [AdminVideoIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/video/AdminVideoIntegrationTest.java)
7 test cases đã triển khai và pass:
1. `customerAndSellerCannotAccessAdminVideoEndpoints` – xác nhận `CUSTOMER` và `SELLER` bị chặn (`403`) trên các endpoint `/api/v1/admin/videos/**`.
2. `adminReadApisFilterSortDetailCommentsAndHideSensitiveMediaFields` – xác nhận list/filter/sort/detail/comments và không lộ trường nhạy cảm.
3. `adminHardDeleteVideoCleansDependenciesMediaViaOutboxAndPreservesAuditLog` – xác nhận Hard Delete Video xóa sạch likes/comments, đưa Media vào `MediaDeleteOutbox`, và giữ nguyên bản ghi `video_moderation_logs`.
4. `adminHardDeleteCommentCascadesRepliesHandlesConcurrencyAndPreservesLog` – xác nhận xóa root comment cascade toàn bộ replies, xóa lại trả `404`, giữ log.
5. `pinPriorityValidationResetAndCursorV2WithV1CompatibilityWorkAcrossAllPages` – xác nhận validation (`0..1000`, `priorityUntil` quá khứ), reset, thứ tự Public Feed qua tất cả các trang (không trùng/không sót), giữ nguyên User Profile Videos, và tương thích ngược Cursor V1.
6. `v1CursorCompatibilityResolvesActualVideoPriorityExpiryAndDeletedFallback` – kiểm tra Cursor V1 trỏ đến video đang `pinned`, video `priorityLevel > 0`, video thường `(0,0)`, video đã hết hạn `priorityUntil`, và video đã bị xóa.
7. `mutableOrderingBetweenPagesShowsLiveKeysetBehaviorAndLimitations` – mô phỏng tạo video mới, xóa video biên/trang 2, Pin/Unpin, đổi `priorityLevel`, và hết hạn `priorityUntil` giữa trang 1 và trang 2.

### 6.2. Kết quả lệnh đã chạy
- `.\mvnw.cmd test -o "-Daether.syncContext.named.factory=noop" "-Dtest=*Video*IntegrationTest"` (chạy tại `c:\Projects\SmartShop\backend`):
  - **Tests run: 21, Failures: 0, Errors: 0, Skipped: 0** (`BUILD SUCCESS`).
  - Bao gồm: `PublicUserVideosIntegrationTest`, `VideoCommentLikeIntegrationTest`, `VideoCommentUpgradeIntegrationTest`, `VideoPersistenceIntegrationTest`, `VideoShoppingIntegrationTest`, `AdminVideoIntegrationTest`.
- `.\mvnw.cmd package -DskipTests -o "-Daether.syncContext.named.factory=noop"`:
  - **`BUILD SUCCESS`**.

---

## 7. Giới hạn còn lại

- Chưa triển khai giao diện Frontend `/admin/videos` (thuộc task `ADMIN-VIDEO-02B`).
- Chưa chạy kiểm thử toàn bộ suite ngoài `*Video*IntegrationTest` hay E2E browser (thuộc `ADMIN-VIDEO-03` / `ADMIN-CONTENT-FINAL`).

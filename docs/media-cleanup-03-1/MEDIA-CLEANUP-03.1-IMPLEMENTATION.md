# MEDIA-CLEANUP-03.1 – ADMIN MEDIA REPOSITORIES & DTOs

> **Task:** `MEDIA-CLEANUP-03.1`
> **Trạng thái:** `AWAITING PO REVIEW`
> **Phạm vi:** Bổ sung các truy vấn repository (aggregate, filter, detail, lock, conditional requeue) và 5 nhóm DTO cho Admin Media Storage API theo thiết kế `MEDIA-CLEANUP-03A`; chưa tạo `AdminMediaService` hay `AdminMediaController`.

---

## 1. Các repository đã thay đổi

1. **`MediaFileRepository.java`:**
   - Projections: `StatusStatsProjection`, `MediaTypeStatsProjection`, `PurposeStatsProjection`.
   - Aggregate: `countBySnapshotProtectedTrue()`, `aggregateStatsByStatus()`, `aggregateStatsByMediaType()`, `aggregateStatsByPurpose()`.
   - Danh sách & chi tiết: `findForAdmin(...)` (`@EntityGraph(attributePaths = {"owner"})` + `countQuery` riêng, hỗ trợ lọc `status`, `purpose`, `mediaType`, `visibility`, `snapshotProtected`, `ownerUserId`, `keyword` theo ID hoặc `originalFilename`, và `Pageable`), `findWithOwnerById(Long id)` (`JOIN FETCH m.owner`).
2. **`MediaDeleteOutboxRepository.java`:**
   - Projection: `OutboxStatusCountProjection`.
   - Aggregate & danh sách: `aggregateCountsByStatus()`, `findForAdmin(...)` (`@EntityGraph(attributePaths = {"media"})` + `countQuery` riêng, lọc `status`, `mediaId`, `outboxId`), `findWithMediaById(Long id)` (`JOIN FETCH o.media`).
   - Lock & Conditional Update: `lockByIdForUpdate(Long id)` (`SELECT * FROM media_delete_outbox WHERE id = :id FOR UPDATE`) và `requeueFailedIfFailed(Long id, LocalDateTime now)` (`UPDATE ... WHERE id = :id AND status = 'FAILED'`).
3. **`MediaLinkRepository.java`:**
   - `findByMediaIdOrderByIdAsc(Long mediaId)` cho phần detail của Media.

---

## 2. Các DTO đã tạo (`com.smartshop.modules.media.dto`)

1. `AdminMediaStatsResponse`: `totalFiles`, `totalTrackedBytes`, `activeTrackedBytes`, `snapshotProtectedCount`, `countsByStatus`, `bytesByStatus`, `countsByMediaType`, `bytesByMediaType`, `countsByPurpose`, `outboxCountsByStatus` (ghi chú rõ `totalTrackedBytes` / `activeTrackedBytes` là dung lượng metadata ghi nhận trong DB, không phải dung lượng thực tế của bucket R2).
2. `AdminMediaItemResponse`: metadata file + `ownerUserId`, `ownerEmail`.
3. `AdminMediaDetailResponse`: metadata file + `AdminMediaOwnerSummary`, `List<AdminMediaLinkSummary>`, `AdminMediaOutboxSummary`.
4. `AdminMediaOutboxItemResponse`: thông tin outbox + `mediaId`, `originalFilename`, `purpose`, `visibility`, `storageKey`.
5. `AdminMediaOutboxRetryResponse`: `outboxId`, `mediaId`, `previousStatus`, `newStatus`, `retryCount`, `resolutionNote`.

---

## 3. Query, Projection Design và Tránh N+1

- Thống kê dùng `GROUP BY` aggregate JPQL và interface projection thay vì tải toàn bộ entity vào bộ nhớ.
- `MediaFileRepository.findForAdmin` và `MediaDeleteOutboxRepository.findForAdmin` sử dụng `@EntityGraph` kèm `countQuery` tách biệt để lấy `owner` và `media` trong cùng truy vấn trang, tránh lỗi N+1 khi map sang DTO.
- `findWithOwnerById` và `findWithMediaById` dùng `JOIN FETCH`.
- `findByMediaIdOrderByIdAsc` chỉ lấy các cột của `media_links` cho một `mediaId` cụ thể trong 1 truy vấn.
- Tận dụng các index sẵn có từ `V6__add_media_management.sql`; chưa cần tạo migration mới.

---

## 4. Bảo mật DTO

- Không expose `uploadToken`, `claimToken`, hay bất kỳ credentials R2 nào trong toàn bộ 5 nhóm DTO.
- Không trả signed URL cho `PRIVATE` (`CHAT_MEDIA`, `RETURN_EVIDENCE`).
- Không trả JPA entity trực tiếp.

---

## 5. Kết quả kiểm thử

Lệnh đã chạy trên MariaDB test DB (`smartshop_test`):
`.\mvnw.cmd test "-Dtest=AdminMediaRepositoryIntegrationTest,MediaPersistenceIntegrationTest,MediaCleanupAndOutboxIntegrationTest"`

- Kết quả: **10 tests run, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESS`)** (`AdminMediaRepositoryIntegrationTest`: 3/3, `MediaCleanupAndOutboxIntegrationTest`: 5/5, `MediaPersistenceIntegrationTest`: 2/2).
- Chưa chạy toàn bộ `./mvnw.cmd test` của toàn bộ repository trong task này; `git diff --check` xác nhận sau khi hoàn tất tài liệu.

---

## 6. Vấn đề còn tồn tại

- `AdminMediaService` (`MEDIA-CLEANUP-03.2`), `AdminMediaController` (`MEDIA-CLEANUP-03.3`), và controller/concurrency tests (`MEDIA-CLEANUP-03.4`) sẽ được triển khai ở các task tiếp theo.

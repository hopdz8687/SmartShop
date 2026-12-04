# SmartShop – Progress Log (Part 2)

> Append-only continuation of `docs/10-Progress-Log.md` (which is preserved unchanged as historical record).

---

### TASK: SOCIAL-FE-05.1 – Audit Comment API & Frontend Architecture

- **Ngày thực hiện:** 2026-12-05
- **Tóm tắt khảo sát:**
  - Đã kiểm tra trực tiếp mã nguồn Backend (`SocialInteractionController.java`, `SocialCommentService.java`, `SocialCommentRepository.java`, `SocialCommentNodeResponse.java`, `CreateSocialCommentRequest.java`, `UpdateSocialCommentRequest.java`, `SocialAuthorSummary.java`, `SecurityConfig.java`) cho 5 endpoint comment/reply (`GET /posts/{postId}/comments`, `GET /comments/{commentId}/replies`, `POST /posts/{postId}/comments`, `PUT /comments/{commentId}`, `DELETE /comments/{commentId}`).
  - Đã kiểm tra mã nguồn Frontend (`socialApi.js`, `SocialPostDetailPage.jsx`, `socialFormatters.js`, `useAuth.js`, `docs/24-Social-Feed-Frontend-Analysis.md`) và xác nhận cả 5 hàm API comment đều đã tồn tại và khớp contract Backend.
  - Ghi nhận các điểm tích hợp quan trọng: trùng lặp tiềm ẩn giữa preview replies (`replyLimit=2`) và `page=0` của `/replies` cần deduplicate theo `id`; `updateComment` trả `replies: []` nên không được ghi đè mảng `replies` đang mở; `deleteComment` xóa toàn bộ subtree `VISIBLE` và trừ `commentCount` ở Backend nên cần invalidate `detail`/`feed`/`my-posts` thay vì tự tính client-side.
- **Tài liệu đã tạo:**
  - `docs/25-Social-Comments-Frontend-Implementation-Plan.md`
- **Kiểm tra đã thực hiện:**
  - Đọc và đối chiếu trực tiếp mã nguồn Backend & Frontend; xác nhận không có thay đổi code triển khai, không sửa `docs/10-Progress-Log.md`, không commit/push.
- **Vấn đề còn mở:**
  - Chờ chủ dự án duyệt phương án và xác nhận hành vi điều hướng/cuộn khi bấm nút Bình luận từ `/feed` sang `/feed/posts/:postId` trước khi triển khai `SOCIAL-FE-05.2`.
- **Trạng thái:** Analysis completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-05.2 – Implement Comment Hooks & Data Management

- **Ngày thực hiện:** 2026-12-05
- **Hooks & helpers đã triển khai (`frontend/src/features/social/hooks/useSocialComments.js`):**
  - Query keys & helpers: `socialCommentKeys` (phân biệt `rootsGroup`, `rootsList`, `roots(postId, { size, replyLimit })`, `repliesGroup`, `repliesList`, `replies(commentId, { size })`), `flattenCommentPages(data)` deduplicate theo `String(id)` giữ nguyên thứ tự và không mutate dữ liệu gốc.
  - Queries:
    - `useRootCommentsInfiniteQuery(postId, { size = 10, replyLimit = 2, enabled = true })` dùng `socialApi.getRootComments`, `initialPageParam: 0`, `getNextPageParam` theo `last`/`number`, không retry lỗi 4xx.
    - `useCommentRepliesInfiniteQuery(commentId, { size = 10, enabled = false })` dùng `socialApi.getCommentReplies`, phân trang độc lập theo `commentId`, lazy-load theo `enabled`.
  - Mutations & chiến lược cache:
    - `useCreateSocialCommentMutation`: gọi `socialApi.createComment`; sau thành công invalidate `rootsList(postId)`, `repliesList(parentCommentId)` (nếu có), `socialKeys.detail(postId)`, `socialKeys.feeds()`, `socialKeys.myPostsList()` mà không tự đoán `commentCount`/`directReplyCount`.
    - `useUpdateSocialCommentMutation`: gọi `socialApi.updateComment`; patch `content`, `editedAt`, `directReplyCount`, `hasMoreReplies` vào cache trong khi **giữ nguyên mảng `replies` hiện có** (tránh bị ghi đè bởi `replies: []` từ Backend), sau đó invalidate `rootsList(postId)` và `repliesList(parentCommentId)` nếu có.
    - `useDeleteSocialCommentMutation`: gọi `socialApi.deleteComment`; không tự tính subtree count phía client; invalidate `rootsList(postId)` (hoặc `rootsGroup()`), `repliesList(parentCommentId)` + `repliesGroup()`, `socialKeys.detail(postId)`, `socialKeys.feeds()`, `socialKeys.myPostsList()`.
- **File đã thay đổi / tạo mới:**
  - Tạo mới: `frontend/src/features/social/hooks/useSocialComments.js`
  - Cập nhật: `docs/25-Social-Comments-Frontend-Implementation-Plan.md` (chốt quyết định UX cuộn/focus khi bấm Bình luận từ `/feed`)
  - Cập nhật: `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code 0, 0 errors, 4 warnings có sẵn ở file khác.
  - `npm.cmd --prefix frontend run build`: exit code 0, build thành công.
  - `git diff --check -- frontend docs/25-Social-Comments-Frontend-Implementation-Plan.md docs/10-Progress-Log2.md`: exit code 0.
  - Chưa chạy unit test tự động (frontend chưa có test runner riêng) và chưa kiểm thử runtime trên trình duyệt (UI chưa tích hợp ở task này).
- **Vấn đề còn tồn tại:**
  - Chưa tích hợp UI bình luận (thuộc phạm vi `SOCIAL-FE-05.3` và `SOCIAL-FE-05.4`).
- **Trạng thái:** Implementation completed – awaiting project owner review.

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

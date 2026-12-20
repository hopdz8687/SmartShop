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

---

### TASK: SOCIAL-FE-05.3 – Implement Nested Comment Components

- **Ngày thực hiện:** 2026-12-05
- **Components đã tạo (`frontend/src/features/social/components/`):**
  - `SocialCommentComposer.jsx`: Controlled textarea tối đa 2.000 ký tự kèm đếm ký tự, hỗ trợ chế độ `root` và `reply`, chặn nội dung rỗng/khoảng trắng, loading khi gửi, xóa input khi thành công và giữ nguyên draft + hiển thị lỗi `mapSocialErrorMessage` khi thất bại; Guest tương tác (focus/submit) sẽ gọi `onRequireAuth` mà không tự bật popup khi chỉ xem.
  - `SocialDeleteCommentDialog.jsx`: Modal xác nhận xóa comment tái sử dụng pattern `DeleteVideoDialog`, cảnh báo xóa toàn bộ phản hồi bên dưới, hỗ trợ `Escape`, loading state, đóng khi thành công và giữ dialog + hiển thị lỗi khi thất bại.
  - `SocialCommentNode.jsx`: Render đệ quy không giới hạn độ sâu, hiển thị avatar/chữ cái đại diện, `formatRelativeTime`, nhãn `Đã chỉnh sửa` khi `editedAt != null`, plain text `whitespace-pre-wrap break-words` (không `dangerouslySetInnerHTML`), kiểm tra quyền sở hữu `String(comment.author?.id) === String(currentUserId)`, inline edit (`useUpdateSocialCommentMutation`, giữ `replies` đang mở), inline reply (`SocialCommentComposer`), nút `Báo cáo` (mở rộng qua `onReportComment` cho `SOCIAL-FE-06`), lazy-load replies theo cấp (`useCommentRepliesInfiniteQuery` + `flattenCommentPages` chống trùng với preview replies), nút `Xem X phản hồi` / `Xem thêm phản hồi` / `Thu gọn` (giữ cache khi thu gọn/mở lại), và giới hạn thụt lề trên mobile.
  - `SocialCommentsSection.jsx`: Kết nối `useRootCommentsInfiniteQuery`, `useCreateSocialCommentMutation`, `useDeleteSocialCommentMutation`, hiển thị skeleton, empty state, error + thử lại, phân trang `Xem thêm bình luận` và `SocialDeleteCommentDialog`.
- **File đã tạo mới / cập nhật:**
  - Tạo mới: `frontend/src/features/social/components/SocialCommentComposer.jsx`
  - Tạo mới: `frontend/src/features/social/components/SocialDeleteCommentDialog.jsx`
  - Tạo mới: `frontend/src/features/social/components/SocialCommentNode.jsx`
  - Tạo mới: `frontend/src/features/social/components/SocialCommentsSection.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất code.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất code.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất.
- **Kiểm thử chưa thực hiện:**
  - Chưa chạy unit/component test tự động (frontend chưa có test runner).
  - Chưa kiểm thử runtime trên trình duyệt (chưa tích hợp vào `SocialPostDetailPage.jsx`, thuộc phạm vi `SOCIAL-FE-05.4`).
- **Vấn đề còn tồn tại:**
  - Chưa tích hợp `SocialCommentsSection` vào `SocialPostDetailPage.jsx` và chưa triển khai điều hướng/cuộn/focus từ `/feed` (thuộc `SOCIAL-FE-05.4`).
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-05.4 – Integrate Nested Comments into Social Post Detail & Verify Navigation

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Tích hợp `SocialCommentsSection` vào `frontend/src/features/social/pages/SocialPostDetailPage.jsx`, thay thế hoàn toàn `#social-comments-placeholder` và tái sử dụng `GuestLoginPromptDialog` hiện có.
  - Cập nhật `frontend/src/features/social/components/SocialReactionBar.jsx` để `<Link>` nút Bình luận truyền `state={{ scrollToComments: true }}` mà vẫn giữ nguyên URL `/feed/posts/:postId`.
  - Triển khai `scrollToCommentsSection` dùng chung cho cả điều hướng từ Feed (`location.state?.scrollToComments`) và nút Bình luận ngay trên `SocialPostDetailPage`: đợi `detailQuery.data` tải xong, cuộn tới `#social-comments-section` (tôn trọng `prefers-reduced-motion`, có `scroll-mt-20` trên `SocialCommentsSection` để tránh bị sticky header che), chỉ focus `composerInputRef` với `preventScroll: true` khi `isAuthenticated === true`, và xóa `scrollToComments` khỏi `location.state` (`replace: true`) qua `requestAnimationFrame` kèm cleanup để tránh lặp khi refresh/re-render/Strict Mode.
- **File đã chỉnh sửa:**
  - `frontend/src/features/social/pages/SocialPostDetailPage.jsx`
  - `frontend/src/features/social/components/SocialReactionBar.jsx`
  - `frontend/src/features/social/components/SocialCommentsSection.jsx` (bổ sung `scroll-mt-20`)
  - `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất tích hợp.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất tích hợp.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất tích hợp.
- **Kiểm thử chưa thực hiện:**
  - Chưa chạy kiểm thử E2E trực tiếp trên trình duyệt với backend live cho 24 kịch bản điều hướng, bình luận nhiều cấp và bảo mật XSS.
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-06.1 – Audit Comment Reporting API & Frontend Architecture

- **Ngày thực hiện:** 2026-12-05
- **Tóm tắt khảo sát:**
  - Đã kiểm tra trực tiếp mã nguồn Backend (`SocialInteractionController.java`, `SocialModerationService.java`, `CreateSocialReportRequest.java`, `SocialReportReasonCode.java`, `SocialReportResponse.java`, `SocialReport.java`, `SecurityConfig.java`, `SocialModerationIntegrationTest.java`) cho endpoint `POST /api/v1/social/reports` (`targetType: "COMMENT"`).
  - Xác nhận Backend cho phép role `CUSTOMER`/`SELLER`/`ADMIN` (`201 Created`, `SocialReportResponse`), hỗ trợ 6 `SocialReportReasonCode` (`SPAM`, `FALSE_ADVERTISING`, `SCAM`, `OFFENSIVE`, `IP_VIOLATION`, `OTHER`), `reasonDetail` tùy chọn tối đa 1.000 ký tự (kể cả khi chọn `OTHER`), chống tự báo cáo (`400 CANNOT_REPORT_OWN_CONTENT`), chống trùng lặp (`409 DUPLICATE_REPORT`), và trả `404 COMMENT_NOT_FOUND` nếu comment/bài viết bị ẩn/xóa hoặc không tồn tại.
  - Đã kiểm tra mã nguồn Frontend (`socialApi.js`, `socialFormatters.js`, `SocialCommentNode.jsx`, `SocialCommentsSection.jsx`, `SocialPostDetailPage.jsx`, `ReviewReportDialog.jsx`, `SocialDeleteCommentDialog.jsx`): `socialApi.createReport()`, `SOCIAL_REPORT_REASON_LABELS`, error mappings và nút `Báo cáo` trên `SocialCommentNode` (chỉ hiện khi `isAuthenticated && !isOwner && onReportComment`) đã sẵn sàng.
- **Tài liệu đã tạo:**
  - `docs/26-Social-Comment-Reporting-Frontend-Implementation-Plan.md`
- **Kiểm tra đã thực hiện:**
  - Đối chiếu đường dẫn file, contract API và chạy `git diff --check -- docs/`; không thay đổi mã nguồn triển khai, không chạy lint/build, không sửa `docs/10-Progress-Log.md`, không commit/push.
- **Điểm cần chủ dự án xác nhận:**
  - Xác nhận giữ `reasonDetail` không bắt buộc kể cả khi chọn `OTHER` (khớp Backend) và hiển thị thông báo xác nhận ngay trong dialog kèm nút `Đóng` sau khi gửi thành công.
- **Trạng thái:** Analysis completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-06.2 – Implement Comment Report Mutation & Dialog

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Bổ sung `useCreateSocialReportMutation()` vào `frontend/src/features/social/hooks/useSocialComments.js`, gọi `socialApi.createReport({ targetType, targetId, reasonCode, reasonDetail })`, không thực hiện optimistic update hay tự ẩn bình luận.
  - Tạo mới `frontend/src/features/social/components/SocialReportDialog.jsx`:
    - Nhận `open`, `target` (`{ targetType, targetId, authorName, contentPreview }`), `onClose`; key inner form theo `targetType` + `targetId` để tự động reset khi mở cho target khác.
    - Hiển thị tên tác giả và nội dung bình luận dạng plain text (`line-clamp-3 whitespace-pre-wrap break-words`, không `dangerouslySetInnerHTML`).
    - Hiển thị đủ 6 lý do báo cáo từ `SOCIAL_REPORT_REASON_LABELS` không tự chọn mặc định; bắt buộc người dùng chọn lý do trước khi gửi.
    - Textarea `reasonDetail` tối đa 1.000 ký tự kèm bộ đếm, không bắt buộc nhập kể cả khi chọn `OTHER`; trim và gửi `undefined` nếu rỗng.
    - Khóa submit, đóng dialog, backdrop và phím `Escape` khi đang pending; hiển thị xác nhận + nút `Đóng` khi thành công; hiển thị lỗi qua `mapSocialErrorMessage()` và giữ nguyên dữ liệu để thử lại khi thất bại; hỗ trợ `useReducedMotion`.
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/social/components/SocialReportDialog.jsx`
  - Chỉnh sửa: `frontend/src/features/social/hooks/useSocialComments.js`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất code.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất code.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất code.
- **Kiểm thử chưa thực hiện:**
  - Chưa tích hợp vào `SocialPostDetailPage.jsx` (thuộc phạm vi `SOCIAL-FE-06.3`) và chưa chạy kiểm thử runtime trên trình duyệt với backend live.
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-06.3 – Integrate Comment Reporting

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Tích hợp `SocialReportDialog` vào `frontend/src/features/social/pages/SocialPostDetailPage.jsx` với state `reportTarget` ở cấp trang và callback `handleReportComment(comment)` truyền xuống `SocialCommentsSection` (qua đó hoạt động cho cả comment gốc và mọi cấp reply đệ quy).
  - Giữ nguyên quyền hiển thị nút Báo cáo (chỉ người dùng đã đăng nhập trên bình luận của người khác), hành vi Guest/comment/điều hướng và không thêm báo cáo bài viết.
- **File đã chỉnh sửa:**
  - `frontend/src/features/social/pages/SocialPostDetailPage.jsx`
  - `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện:**
  - Chạy `npm.cmd --prefix frontend run lint`, `npm.cmd --prefix frontend run build`, `git diff --check`.
- **Kiểm thử chưa thực hiện:**
  - Chưa chạy kiểm thử E2E trực tiếp trên trình duyệt với backend live cho luồng báo cáo bình luận.
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-06.4 – Audit Post Reporting & Prepare Implementation Plan

- **Ngày thực hiện:** 2026-12-05
- **Tóm tắt khảo sát:**
  - Đã kiểm tra Backend (`SocialInteractionController.java`, `SocialModerationService.java`, `CreateSocialReportRequest.java`, `SocialReportReasonCode.java`, `SocialReportResponse.java`, `SocialReport.java`, `SecurityConfig.java`, `SocialModerationIntegrationTest.java`) và xác nhận `POST /api/v1/social/reports` hỗ trợ đầy đủ `targetType: "POST"` (`201 Created`, role `CUSTOMER`/`SELLER`/`ADMIN`, 6 `SocialReportReasonCode`, `reasonDetail` tùy chọn tối đa 1.000 ký tự, `400 CANNOT_REPORT_OWN_CONTENT`, `409 DUPLICATE_REPORT`, `404 POST_NOT_FOUND` nếu bài viết không tồn tại/ẩn/xóa).
  - Đã kiểm tra Frontend (`SocialPostCard.jsx`, `SocialPostHeader.jsx`, `SocialFeedPage.jsx`, `SocialPostDetailPage.jsx`, `MySocialPostsPage.jsx`, `SocialReportDialog.jsx`, `useSocialComments.js`, `socialApi.js`, `socialFormatters.js`).
  - Xác nhận `SocialReportDialog.jsx` và `useCreateSocialReportMutation()` có thể tái sử dụng nguyên vẹn không cần sửa; `SocialPostHeader.jsx` đã có menu `MoreHorizontal` (`Tùy chọn bài viết`) phù hợp để mở rộng nút `Báo cáo bài viết` cho non-owner đã đăng nhập; `SocialFeedPage` và `SocialPostDetailPage` chỉ cần giữ một `SocialReportDialog` ở cấp trang (trong đó `SocialPostDetailPage` dùng chung cho cả Post và Comment), còn `MySocialPostsPage` không mở tính năng báo cáo.
- **Tài liệu đã tạo:**
  - `docs/27-Social-Post-Reporting-Frontend-Implementation-Plan.md`
- **Kiểm tra đã thực hiện:**
  - Đối chiếu đường dẫn, DTO/API contract và chạy `git diff --check -- docs/`; không sửa code ứng dụng, không sửa Backend/Database, không sửa `docs/10-Progress-Log.md`, không commit/push.
- **Trạng thái:** Analysis completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-06.5 – Implement Post Reporting Integration

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Mở rộng menu `MoreHorizontal` trong `frontend/src/features/social/components/SocialPostHeader.jsx` để hiển thị nút `Báo cáo bài viết` cho người dùng đã đăng nhập và không phải owner (`isAuthenticated && !isOwner && onReportPost`), hỗ trợ `role="menu"` / `role="menuitem"` và đóng menu bằng `Escape`, giữ nguyên `Chỉnh sửa bài viết` cho owner và ẩn hoàn toàn menu với Guest.
  - Cập nhật `frontend/src/features/social/components/SocialPostCard.jsx` nhận prop tùy chọn `onReportPost` và truyền `isAuthenticated` + `onReportPost` xuống `SocialPostHeader`.
  - Tích hợp `handleReportPost` và một `<SocialReportDialog />` duy nhất ở cấp trang tại `frontend/src/features/social/pages/SocialFeedPage.jsx`, và dùng chung `reportTarget` + `<SocialReportDialog />` hiện có cho cả `POST` và `COMMENT` tại `frontend/src/features/social/pages/SocialPostDetailPage.jsx`. Không thêm báo cáo vào `MySocialPostsPage.jsx`.
- **File đã thay đổi:**
  - `frontend/src/features/social/components/SocialPostHeader.jsx`
  - `frontend/src/features/social/components/SocialPostCard.jsx`
  - `frontend/src/features/social/pages/SocialFeedPage.jsx`
  - `frontend/src/features/social/pages/SocialPostDetailPage.jsx`
  - `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất code.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất code.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất code.
- **Kiểm thử chưa thực hiện:**
  - Chưa chạy kiểm thử E2E trực tiếp trên trình duyệt với backend live cho 9 tình huống thủ công (Guest, Owner, Non-owner trên Feed & Detail, `DUPLICATE_REPORT`, `POST_NOT_FOUND`, và chuyển đổi giữa báo cáo POST/COMMENT trên cùng trang).
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-07.1 – Audit Admin Social Moderation APIs & Frontend Architecture

- **Ngày thực hiện:** 2026-12-05
- **Mục tiêu & phạm vi audit:**
  - Khảo sát mã nguồn Backend (`AdminSocialModerationController.java`, `SocialModerationService.java`, `SocialReportRepository.java`, `SocialModerationLogRepository.java`, các DTO/entity/enum liên quan, `SecurityConfig.java`, `SocialModerationIntegrationTest.java`) cho 5 API Admin Social Moderation.
  - Khảo sát mã nguồn Frontend (`adminSocialApi.js`, `socialFormatters.js`, `AppRouter.jsx`, `navigationConfig.js`, `SocialRoutePlaceholders.jsx`, và các pattern giao diện từ `features/review/`).
- **Kết quả xác minh chính:**
  - Tất cả 5 endpoint Admin (`/api/v1/admin/social/reports`, `/reports/{id}/handle`, `/posts/{id}/moderate`, `/comments/{id}/moderate`, `/moderation-logs`) đều yêu cầu role `ADMIN` (`@PreAuthorize("hasRole('ADMIN')")`) và đã được kiểm thử trong `SocialModerationIntegrationTest.java`.
  - Xác minh chi tiết nghiệp vụ: `RESOLVE_HIDE` và `HIDE` trên `COMMENT` ẩn toàn bộ subtree `VISIBLE`, gắn `hiddenByLogId` và trừ `post.commentCount`; `RESTORE` trên `COMMENT` kiểm tra toàn bộ ancestor phải `VISIBLE` (`ANCESTOR_COMMENT_NOT_VISIBLE`) và chỉ khôi phục đúng batch cùng `hiddenByLogId`; `DISMISS` giữ nguyên trạng thái nội dung và ghi log `DISMISS_REPORT`.
  - `adminSocialApi.js` và `socialFormatters.js` đã sẵn sàng đầy đủ method, label và error mapping; `/admin/social` đã được cấu hình trong `AppRouter.jsx` và `navigationConfig.js` (hiện trỏ placeholder).
- **Tài liệu đã tạo:**
  - `docs/28-Social-Admin-Moderation-Frontend-Implementation-Plan.md`
- **Kiểm tra đã thực hiện:**
  - Chạy `git diff --check -- docs/28-Social-Admin-Moderation-Frontend-Implementation-Plan.md docs/10-Progress-Log2.md` (exit code 0); xác nhận không sửa code ứng dụng, không sửa `docs/10-Progress-Log.md`, không commit/push.
- **Hạn chế / điểm lưu ý:**
  - Backend chưa có endpoint liệt kê toàn bộ bài viết/bình luận cho Admin ngoài `GET /reports` và `GET /moderation-logs`, nên kiểm duyệt trực tiếp (`HIDE`/`RESTORE`) trên UI gắn với đối tượng từ danh sách báo cáo/log (hoặc tra cứu nhanh theo ID).
- **Trạng thái:** Analysis completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-07.2 – Implement Admin Social Moderation Hooks

- **Ngày thực hiện:** 2026-12-05
- **File hook đã tạo:**
  - `frontend/src/features/social/hooks/useAdminSocialModeration.js`
- **Query keys & Queries đã triển khai:**
  - `adminSocialKeys`: `all`, `reportsGroup()`, `reports({ status, page = 0, size = 20 })`, `logsGroup()`, `logs({ targetType, targetId, actorUserId, page = 0, size = 20 })` — tách biệt hoàn toàn với `socialKeys` và `socialCommentKeys`, chuẩn hóa filter rỗng và ID dương.
  - `useAdminSocialReportsQuery({ status, page = 0, size = 20 })`: gọi `adminSocialApi.getReports`, giữ nguyên `Page<AdminSocialReportResponse>`, không retry lỗi 4xx.
  - `useAdminSocialModerationLogsQuery({ targetType, targetId, actorUserId, page = 0, size = 20 })`: chuẩn hóa ID đầu vào, bỏ filter rỗng/không hợp lệ, gọi `adminSocialApi.getModerationLogs`, không retry lỗi 4xx.
- **Mutations & chiến lược cache invalidation:**
  - `useHandleSocialReportMutation()`: gọi `adminSocialApi.handleReport(reportId, { action, note })` (không gửi thừa metadata `postId` vào request body); khi thành công invalidate `adminSocialKeys.reportsGroup()`, `adminSocialKeys.logsGroup()`, `socialKeys.feeds()`, và `socialKeys.detail(postId)` (nếu `POST` hoặc caller truyền `postId`) / `socialCommentKeys.all` (nếu `COMMENT`). Khi gặp `409` conflict, refresh `adminSocialKeys.reportsGroup()` và giữ nguyên error cho `mapSocialErrorMessage`.
  - `useModerateSocialPostMutation()`: gọi `adminSocialApi.moderatePost(postId, { action, reason })`; invalidate Admin reports/logs, `socialKeys.feeds()`, `socialKeys.detail(postId)`.
  - `useModerateSocialCommentMutation()`: gọi `adminSocialApi.moderateComment(commentId, { action, reason })`; invalidate Admin reports/logs, `socialCommentKeys.all`, `socialKeys.feeds()`, và `socialKeys.detail(postId)` (nếu caller truyền `postId`). Không optimistic update.
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất code.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất code.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất code.
- **Hạn chế / chưa kiểm thử:**
  - Chưa chạy unit test tự động cho hooks (frontend chưa có test runner) và chưa kiểm thử runtime trên trình duyệt vì UI Admin thuộc `SOCIAL-FE-07.3`–`07.7`.
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-07.3 – Admin Social Report List, Filters, Pagination & Cards

- **Ngày thực hiện:** 2026-12-05
- **Components & Page đã tạo:**
  - `frontend/src/features/social/components/AdminSocialReportCard.jsx`: Hiển thị đầy đủ `AdminSocialReportResponse` (Report ID, `POST`/`COMMENT`, Target ID, `reporterName`, `createdAt`, `reasonCode` qua `SOCIAL_REPORT_REASON_LABELS`, `reasonDetail`, `status` qua `SOCIAL_REPORT_STATUS_LABELS`, thông tin xử lý nếu không phải `PENDING`), và xử lý đủ 4 trạng thái `targetPreview` (`null`, `contentPreview == null`, `deleted == true`, `targetStatus` qua `SOCIAL_POST_STATUS_LABELS` / `SOCIAL_COMMENT_STATUS_LABELS`). Toàn bộ nội dung render plain text, chưa gắn nút action giả.
  - `frontend/src/features/social/components/AdminSocialPagination.jsx`: Phân trang tái sử dụng (`page` 0-based hiển thị 1-based, nút `Trang trước`/`Trang sau`, tổng số báo cáo, chặn biên `0..totalPages-1`, xử lý `totalPages === 0`).
  - `frontend/src/features/social/pages/AdminSocialModerationPage.jsx`: Trang quản trị độc lập dùng `AppShell`, tiêu đề `Kiểm duyệt Social`, 2 tab (`Báo cáo` và placeholder `Nhật ký kiểm duyệt`), bộ lọc trạng thái (`Tất cả`, `PENDING` mặc định, `RESOLVED_HIDDEN`, `DISMISSED`) reset `page = 0` khi đổi, `useAdminSocialReportsQuery({ status, page, size: 20 })`, skeleton loading, error alert với `mapSocialErrorMessage()` + nút `Thử lại`, và empty state riêng theo từng filter.
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất code.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất code.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất code.
- **Hạn chế / chưa kiểm thử:**
  - Chưa nối route `/admin/social` (thuộc `SOCIAL-FE-07.7`), chưa triển khai dialog xử lý báo cáo (`07.4`), kiểm duyệt trực tiếp (`07.5`) hay tab nhật ký kiểm duyệt (`07.6`), và chưa chạy kiểm thử runtime trên trình duyệt.
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-07.4 – Handle Report Dialog & Integration

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Tạo mới `frontend/src/features/social/components/AdminSocialHandleReportDialog.jsx`: dùng React Hook Form + Zod (`note` tùy chọn tối đa 1.000 ký tự kèm đếm ký tự, trim và gửi `undefined` nếu rỗng), hiển thị ID báo cáo/target/preview plain text, giải thích rõ `RESOLVE_HIDE` vs `DISMISS` (kèm cảnh báo ẩn subtree và cập nhật `commentCount` nếu target là `COMMENT`), khóa đóng/backdrop/Escape/submit khi `isSubmitting`, hỗ trợ `role="dialog"`, `aria-modal`, focus ban đầu, focus trap `Tab`/`Shift+Tab` và restore focus khi đóng, tự reset khi đổi `report`/`action`.
  - Cập nhật `frontend/src/features/social/components/AdminSocialReportCard.jsx`: bổ sung nút `Xử lý & Ẩn` (`RESOLVE_HIDE`) và `Bác bỏ` (`DISMISS`) chỉ cho báo cáo `PENDING`; disable `Xử lý & Ẩn` kèm giải thích khi `targetPreview == null`, `deleted === true` hoặc `targetStatus === 'DELETED'` trong khi vẫn cho phép `Bác bỏ`.
  - Tích hợp `useHandleSocialReportMutation()` vào `frontend/src/features/social/pages/AdminSocialModerationPage.jsx`: gọi `mutateAsync({ reportId, action, note, targetType, targetId })`, đóng dialog + hiển thị feedback khi thành công, giữ dialog + ghi chú và hiển thị lỗi `mapSocialErrorMessage()` khi thất bại (lỗi `409` được hook tự refresh danh sách).
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/social/components/AdminSocialHandleReportDialog.jsx`
  - Chỉnh sửa: `frontend/src/features/social/components/AdminSocialReportCard.jsx`
  - Chỉnh sửa: `frontend/src/features/social/pages/AdminSocialModerationPage.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất code.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất code.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất code.
- **Kiểm thử chưa thực hiện:**
  - Chưa chạy kiểm thử trình duyệt trực tiếp với backend live (trang `/admin/social` chưa nối route, thuộc `SOCIAL-FE-07.7`).
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-07.5 – Direct Moderation

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Tạo mới `frontend/src/features/social/components/AdminSocialDirectModerationDialog.jsx`: dùng React Hook Form + Zod (`reason` tùy chọn tối đa 1.000 ký tự kèm đếm ký tự, trim và gửi `undefined` nếu rỗng), hiển thị loại/ID/trạng thái mục tiêu và `contentPreview` dạng plain text; giải thích rõ tác động `HIDE`/`RESTORE` cho `POST` và quy tắc ẩn subtree + khôi phục theo batch `hiddenByLogId` + điều kiện ancestors `VISIBLE` cho `COMMENT`; hỗ trợ `role="dialog"`, `aria-modal`, focus trap/restore, khóa đóng/Escape khi `isSubmitting`, và reset theo `targetType-targetId-action`.
  - Cập nhật `frontend/src/features/social/components/AdminSocialReportCard.jsx`: bổ sung prop `onDirectModerate` tách biệt với `onHandleReport`, hiển thị nút `Ẩn bài viết` / `Khôi phục bài viết` / `Ẩn bình luận` / `Khôi phục bình luận` theo `targetPreview.targetStatus` (ẩn khi `targetPreview == null`, `deleted === true` hoặc `targetStatus === 'DELETED'`), hoạt động độc lập với trạng thái report (`PENDING`, `RESOLVED_HIDDEN`, `DISMISSED`).
  - Tích hợp `useModerateSocialPostMutation()` và `useModerateSocialCommentMutation()` vào `frontend/src/features/social/pages/AdminSocialModerationPage.jsx` với state riêng `directTarget`/`directError`, truyền `postId: null` cho `COMMENT` (không tự suy diễn từ `commentId`), đóng dialog + hiển thị feedback khi thành công, giữ dialog + `reason` và hiển thị lỗi `mapSocialErrorMessage()` khi thất bại.
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/social/components/AdminSocialDirectModerationDialog.jsx`
  - Chỉnh sửa: `frontend/src/features/social/components/AdminSocialReportCard.jsx`
  - Chỉnh sửa: `frontend/src/features/social/pages/AdminSocialModerationPage.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất code.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất code.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất code.
- **Kiểm thử chưa thực hiện:**
  - Chưa chạy kiểm thử trình duyệt trực tiếp với backend live cho các luồng `HIDE`/`RESTORE` `POST` & `COMMENT` (bao gồm `ANCESTOR_COMMENT_NOT_VISIBLE`, `COMMENT_RESTORE_BATCH_MISSING`, `409` conflict).
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-07.6 – Moderation Logs Tab, Filters & Pagination

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Tạo mới `frontend/src/features/social/components/AdminSocialModerationLogsSection.jsx`:
    - Sử dụng `useAdminSocialModerationLogsQuery()`, `AdminSocialPagination`, `mapSocialErrorMessage()`, `SOCIAL_MODERATION_ACTION_LABELS`, `SOCIAL_POST_STATUS_LABELS`, `SOCIAL_COMMENT_STATUS_LABELS`.
    - Bộ lọc `targetType` (`Tất cả` / `POST` / `COMMENT`), `targetId` và `actorUserId` (trim, kiểm tra số nguyên dương trước khi áp dụng; chỉ gọi API khi bấm `Áp dụng` hoặc `Đặt lại` và reset `page = 0`, hiển thị badge bộ lọc đang áp dụng).
    - Danh sách nhật ký hiển thị đúng các trường thực tế của `SocialModerationLogResponse` (`id`, `targetType`, `targetId`, `action`, `createdAt` format `vi-VN`, `statusBefore` -> `statusAfter`, `Admin #actorUserId`, `Tác giả #targetAuthorUserId`, `Báo cáo #reportId` nếu có, `reason` plain text).
    - Hỗ trợ skeleton loading, error alert + `Thử lại`, empty state + xóa bộ lọc, và phân trang `AdminSocialPagination`.
  - Tích hợp `AdminSocialModerationLogsSection` vào tab `Nhật ký kiểm duyệt` trong `frontend/src/features/social/pages/AdminSocialModerationPage.jsx` (chỉ render và fetch khi tab `logs` được chọn), giữ nguyên toàn bộ chức năng tab Báo cáo.
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/social/components/AdminSocialModerationLogsSection.jsx`
  - Chỉnh sửa: `frontend/src/features/social/pages/AdminSocialModerationPage.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất code.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất code.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất code.
- **Giới hạn kiểm thử:**
  - Chưa chạy kiểm thử trình duyệt trực tiếp với backend live (route `/admin/social` chưa nối vào trang mới, thuộc `SOCIAL-FE-07.7`).
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-FE-07.7 – Route Integration & Final Verification

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Cập nhật import trong `frontend/src/routes/AppRouter.jsx` để `/admin/social` render `AdminSocialModerationPage` thật tại `@/features/social/pages/AdminSocialModerationPage` thay cho placeholder.
  - Xác nhận `/admin/social` nằm trong `<ProtectedRoute allowedRoles={['ADMIN']} />`, menu Quản trị trong `navigationConfig.js` trỏ đúng `/admin/social`, trang chỉ bọc một `AppShell`, và toàn bộ tab Báo cáo (`PENDING`/`RESOLVED_HIDDEN`/`DISMISSED`, pagination, Handle Report, Direct Moderation `HIDE`/`RESTORE`) cùng tab Nhật ký kiểm duyệt (`targetType`/`targetId`/`actorUserId`, lazy fetch khi chọn tab, clamp out-of-range page) đều kết nối đúng hooks/API.
- **File đã chỉnh sửa:**
  - `frontend/src/routes/AppRouter.jsx`
  - `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: chạy sau khi hoàn tất tích hợp.
  - `npm.cmd --prefix frontend run build`: chạy sau khi hoàn tất tích hợp.
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: chạy sau khi hoàn tất tích hợp.
- **Kiểm thử chưa thực hiện:**
  - Chưa chạy kiểm thử E2E trực tiếp trên trình duyệt với backend live cho 9 kịch bản bàn giao Project Owner (phân quyền ADMIN/CUSTOMER/SELLER/Guest, điều hướng menu, lọc/phân trang Reports, `RESOLVE_HIDE`/`DISMISS`, Direct Moderation `HIDE`/`RESTORE` POST & COMMENT, lọc/phân trang Logs, loading/error/empty/dialog).
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: SOCIAL-UPGRADE-01 – Database & Media Foundation

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Tạo Flyway migration `backend/src/main/resources/db/migration/V15__add_social_upgrade_foundation.sql`:
    - Tạo bảng `social_comment_reactions` (FK `social_comments`, `users`; `UNIQUE KEY uk_social_comment_reaction_comment_user (comment_id, user_id)`; index theo `(comment_id, reaction_type)` và `(user_id)`).
    - Tạo bảng `video_comment_likes` (FK `video_comments`, `users`; `UNIQUE KEY uk_video_comment_likes_comment_user (comment_id, user_id)`; index theo `(user_id)`).
    - Mở rộng `video_comments` thêm `parent_comment_id` (`NULL`) và `depth` (`NOT NULL DEFAULT 0`), FK `fk_video_comments_parent`, `chk_video_comments_depth CHECK (depth IN (0, 1))`, cùng 2 index `idx_video_comments_roots` và `idx_video_comments_parent` (bảo toàn dữ liệu cũ).
  - Cập nhật Media Foundation (`modules/media`):
    - Bổ sung `SOCIAL_COMMENT` và `VIDEO_COMMENT` vào `MediaEntityType` và `MediaPurpose`.
    - Cập nhật `MediaValidationService` cho phép `IMAGE` hoặc `VIDEO` với `MediaVisibility.PUBLIC` cho 2 purpose mới.
    - Cập nhật `MediaLinkService` kiểm tra lock & quyền sở hữu tác giả trên `SocialComment` (`status != DELETED`) và `VideoComment`, map purpose tương thích và ép giới hạn tối đa **1 media** (1 ảnh hoặc 1 video, không cho phép đồng thời cả 2) cho `SOCIAL_COMMENT` và `VIDEO_COMMENT`.
  - Bổ sung JPA entities & repositories: `SocialCommentReaction`, `SocialCommentReactionRepository`, `VideoCommentLike`, `VideoCommentLikeRepository`, và cập nhật `VideoComment` (`parentCommentId`, `depth`).
  - Bổ sung integration test `SocialUpgradeFoundationIntegrationTest` kiểm tra V15 constraints, single-level video reply, unique reactions/likes, media validation và attach/detach outbox cho `SOCIAL_COMMENT` / `VIDEO_COMMENT`.
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `backend/src/main/resources/db/migration/V15__add_social_upgrade_foundation.sql`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/social/entity/SocialCommentReaction.java`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentReactionRepository.java`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/video/entity/VideoCommentLike.java`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/video/repository/VideoCommentLikeRepository.java`
  - Tạo mới: `backend/src/test/java/com/smartshop/modules/media/SocialUpgradeFoundationIntegrationTest.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/media/entity/MediaEntityType.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/media/entity/MediaPurpose.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/media/service/MediaValidationService.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/video/entity/VideoComment.java`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="SocialUpgradeFoundationIntegrationTest,MediaValidationServiceTest,MediaLinkServiceIntegrationTest,VideoPersistenceIntegrationTest,SocialCommentIntegrationTest"` (chạy trên MariaDB thực tế với Flyway V15): `Tests run: 26, Failures: 0, Errors: 0, Skipped: 0` (BUILD SUCCESS).
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: SOCIAL-UPGRADE-01-FIX – Preserve Video Deletion Compatibility

- **Ngày thực hiện:** 2026-12-05
- **Vấn đề đã khắc phục:**
  - Migration V15 thêm FK `video_comment_likes.comment_id -> video_comments.id` và `video_comments.parent_comment_id -> video_comments.id`, khiến `VideoService.deleteVideo()` và `VideoInteractionService.deleteComment()` có nguy cơ vi phạm FK khi xóa `video_comments` trước khi xóa `video_comment_likes` (hoặc xóa root comment trước reply).
- **Nội dung đã triển khai:**
  - Bổ sung `VideoCommentLikeRepository.deleteByVideoId(Long videoId)` và `VideoCommentRepository.deleteRepliesByVideoId(Long videoId)`.
  - Cập nhật `VideoService.deleteVideo()`: trong cùng `@Transactional`, thực hiện xóa `video_comment_likes` theo `videoId`, xóa reply `video_comments` (`parent_comment_id IS NOT NULL`), sau đó mới xóa `video_comments` và `videos`; vẫn giữ nguyên luồng `mediaLinkService.detachMedia` + `media_delete_outbox`.
  - Cập nhật `VideoInteractionService.deleteComment()`: xóa `video_comment_likes` theo `commentId` trước khi xóa `VideoComment`.
  - Bổ sung regression integration tests trong `SocialUpgradeFoundationIntegrationTest` cho các kịch bản: xóa video có comment chưa like, xóa video có nhiều comment (gồm root + reply) có likes và media cleanup outbox, và xóa comment đơn lẻ đã có like.
- **File đã chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/video/repository/VideoCommentLikeRepository.java`
  - `backend/src/main/java/com/smartshop/modules/video/repository/VideoCommentRepository.java`
  - `backend/src/main/java/com/smartshop/modules/video/service/VideoService.java`
  - `backend/src/main/java/com/smartshop/modules/video/service/VideoInteractionService.java`
  - `backend/src/test/java/com/smartshop/modules/media/SocialUpgradeFoundationIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="SocialUpgradeFoundationIntegrationTest,VideoPersistenceIntegrationTest,VideoShoppingIntegrationTest,MediaValidationServiceTest,MediaLinkServiceIntegrationTest,SocialCommentIntegrationTest"`: **`Tests run: 33, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: FIX SOCIAL-UPGRADE-01 – Video Comment Media Cleanup

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Bổ sung `MediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType entityType, Collection<Long> entityIds)` (tái sử dụng chung với `detachAllMediaForConversationCleanup`) để xóa batch `media_links`, lock `media_files` theo ID tăng dần, chỉ chuyển `PENDING_DELETE` + tạo `media_delete_outbox` khi không còn reference hợp lệ và bảo toàn `snapshotProtected` (`RETAINED`).
  - Cập nhật `VideoInteractionService.deleteComment()`: trước khi xóa `video_comment_likes` và `VideoComment`, tìm và gọi `mediaLinkService.detachMedia(userId, MediaEntityType.VIDEO_COMMENT, commentId, mediaIds)` (giữ nguyên authorization theo tác giả comment và transaction).
  - Cập nhật `VideoService.deleteVideo()`: sau khi đã lock & xác thực quyền chủ video và detach `VIDEO` media, thu thập toàn bộ `commentIds` (gồm root & replies) qua `VideoCommentRepository.findIdsByVideoIdOrderByIdAsc` và gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIds)` (hỗ trợ comment media do nhiều tác giả khác nhau tải lên), sau đó mới xóa `video_likes`, `video_comment_likes`, replies, root comments và `Video`.
  - Bổ sung integration tests trong `SocialUpgradeFoundationIntegrationTest`: xóa 1 comment có media, xóa video có nhiều comment/reply từ nhiều tác giả với media thường + `snapshotProtected` + media còn tham chiếu hợp lệ khác, và kiểm tra rollback transaction khi xóa thất bại.
- **File đã chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java`
  - `backend/src/main/java/com/smartshop/modules/video/repository/VideoCommentRepository.java`
  - `backend/src/main/java/com/smartshop/modules/video/service/VideoInteractionService.java`
  - `backend/src/main/java/com/smartshop/modules/video/service/VideoService.java`
  - `backend/src/test/java/com/smartshop/modules/media/SocialUpgradeFoundationIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="SocialUpgradeFoundationIntegrationTest,VideoPersistenceIntegrationTest,VideoShoppingIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaValidationServiceTest"`: **`Tests run: 37, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: FIX SOCIAL-UPGRADE-01 – Delete Video Comment Tree Safely

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Bổ sung `VideoCommentRepository.lockByParentCommentIdOrderByIdAsc(Long parentCommentId)` và `VideoCommentRepository.deleteByIdIn(Collection<Long> ids)`.
  - Cập nhật `VideoInteractionService.deleteComment()` (`@Transactional`):
    - Giữ nguyên kiểm tra `videoId` và quyền tác giả của comment mục tiêu.
    - Nếu là root comment (`parentCommentId == null`), khóa toàn bộ direct replies theo thứ tự ID tăng dần và thu thập danh sách `commentIdsToDelete` (replies + root); nếu là reply, chỉ xóa chính reply đó.
    - Trong cùng transaction: gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIdsToDelete)` (tự động xử lý media của nhiều tác giả khác nhau qua Delete Outbox, bảo toàn media còn reference khác và `snapshotProtected`), xóa `video_comment_likes` theo `commentIdsToDelete`, xóa replies trước rồi mới xóa comment gốc.
  - Bổ sung integration tests trong `SocialUpgradeFoundationIntegrationTest`: xóa root có nhiều reply từ nhiều tác giả + likes + media thường/shared/`snapshotProtected`, xóa riêng 1 reply không ảnh hưởng root/sibling, chặn non-author xóa root hoặc reply (`ACCESS_DENIED`), và kiểm tra rollback transaction khi xóa replies thất bại.
- **File đã chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/video/repository/VideoCommentRepository.java`
  - `backend/src/main/java/com/smartshop/modules/video/service/VideoInteractionService.java`
  - `backend/src/test/java/com/smartshop/modules/media/SocialUpgradeFoundationIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="SocialUpgradeFoundationIntegrationTest,VideoPersistenceIntegrationTest,VideoShoppingIntegrationTest,MediaLinkServiceIntegrationTest,MediaCleanupAndOutboxIntegrationTest,MediaValidationServiceTest"`: **`Tests run: 40, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: SOCIAL-UPGRADE-02A – Social Comment Reactions API

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Tạo DTO `SocialCommentReactionSummaryResponse` (`commentId`, `myReaction`, `reactionCount`, `reactionBreakdown`).
  - Tạo `SocialCommentReactionService`:
    - `PUT /api/v1/social/comments/{commentId}/reaction`: tạo mới, đổi loại hoặc giữ nguyên reaction cho user hiện tại trên comment/reply có trạng thái `VISIBLE` thuộc bài viết `PUBLISHED`.
    - `DELETE /api/v1/social/comments/{commentId}/reaction`: gỡ reaction của user hiện tại (idempotent nếu chưa reaction).
    - Tái sử dụng `SocialReactionService.parseReactionType` (validate `SocialReactionType` trả `400 INVALID_REACTION_TYPE`), yêu cầu đăng nhập (`401`) và tài khoản `ACTIVE` chưa bị xóa.
    - Khóa bi quan `socialCommentRepository.lockByIdForUpdate(commentId)` trước mọi truy vấn đọc và dùng `SocialCommentReactionRepository.upsertReaction` (`INSERT ... ON DUPLICATE KEY UPDATE`) trên unique constraint `uk_social_comment_reaction_comment_user` để tránh stale snapshot dưới `REPEATABLE READ` khi nhiều request đồng thời.
  - Bổ sung 2 endpoint vào `SocialInteractionController`.
  - Tạo `SocialCommentReactionIntegrationTest` kiểm tra đầy đủ 13 kịch bản trên MariaDB (đặt/đổi/idempotent/gỡ/gỡ lại, đa user, cùng loại reaction, guest 401, locked/deleted user, comment không tồn tại/HIDDEN/DELETED, post HIDDEN, invalid reactionType, và concurrent PUT).
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/social/dto/SocialCommentReactionSummaryResponse.java`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/social/service/SocialCommentReactionService.java`
  - Tạo mới: `backend/src/test/java/com/smartshop/modules/social/SocialCommentReactionIntegrationTest.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/social/service/SocialReactionService.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentReactionRepository.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/social/controller/SocialInteractionController.java`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="SocialCommentReactionIntegrationTest,SocialReactionIntegrationTest,SocialCommentIntegrationTest,SocialUpgradeFoundationIntegrationTest"`: **`Tests run: 22, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: FIX SOCIAL-UPGRADE-02A – DELETE Reaction REPEATABLE READ Snapshot

- **Ngày thực hiện:** 2026-12-05
- **Vấn đề đã khắc phục:**
  - Trong `SocialCommentReactionService.deleteReaction()`, `requireActiveUser(actorUserId)` được gọi trước `lockInteractableComment(commentId)`, tạo consistent-read snapshot dưới MariaDB `REPEATABLE READ` trước khi chờ lock `FOR UPDATE` trên `social_comments`, khiến truy vấn `findByCommentIdAndUserId` sau đó có thể nhìn thấy snapshot cũ.
- **Nội dung đã triển khai:**
  - Cập nhật `SocialCommentReactionService.deleteReaction()` để kiểm tra `actorUserId == null` (`401 UNAUTHORIZED`), gọi `lockInteractableComment(commentId)` (`SELECT ... FOR UPDATE`) trước, sau đó mới gọi `requireActiveUser(actorUserId)`, đọc/xóa reaction và build response — đồng bộ thứ tự lock với `putReaction()`.
  - Bổ sung test concurrency `deleteReactionWaitingOnCommentLockSeesReactionCommittedByHolder` trong `SocialCommentReactionIntegrationTest`: một transaction giữ lock comment, transaction `DELETE` chờ lock trong lúc transaction đầu tiên insert reaction (`LOVE`) rồi commit, xác nhận `DELETE` nhìn thấy reaction vừa commit, xóa sạch khỏi DB và trả `myReaction = null`, `reactionCount = 0`.
- **File đã chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/social/service/SocialCommentReactionService.java`
  - `backend/src/test/java/com/smartshop/modules/social/SocialCommentReactionIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="SocialCommentReactionIntegrationTest,SocialReactionIntegrationTest,SocialCommentIntegrationTest,SocialUpgradeFoundationIntegrationTest"`: **`Tests run: 23, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: FIX SOCIAL-UPGRADE-02A – Deterministic Lock-Wait Verification in DELETE Reaction Test

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Giữ nguyên thứ tự khóa trong `SocialCommentReactionService.deleteReaction()` (`401` check → `lockInteractableComment(commentId)` → `requireActiveUser(actorUserId)`).
  - Loại bỏ `Thread.sleep(200)` trong `SocialCommentReactionIntegrationTest.deleteReactionWaitingOnCommentLockSeesReactionCommittedByHolder()`.
  - Thay bằng cơ chế xác nhận thực tế từ MariaDB `information_schema.PROCESSLIST`: Transaction A lấy `FOR UPDATE` lock và ghi nhận `CONNECTION_ID()`; sau khi Transaction B bắt đầu `DELETE`, test poll `information_schema.PROCESSLIST` cho tới khi thấy một kết nối khác (`id <> holderConnectionId`, `command = 'Query'`) đang bị block khi thực thi đúng câu SQL `SELECT * FROM social_comments WHERE id = <commentId> FOR UPDATE` và `!deleteFuture.isDone()` trước khi mở khóa cho Transaction A insert `LOVE` và commit.
  - Bọc toàn bộ test trong `try/finally` giải phóng latch, `shutdownNow()` và `awaitTermination(5, TimeUnit.SECONDS)` để tránh treo thread nếu thất bại.
- **File đã chỉnh sửa:**
  - `backend/src/test/java/com/smartshop/modules/social/SocialCommentReactionIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="SocialCommentReactionIntegrationTest,SocialReactionIntegrationTest,SocialCommentIntegrationTest,SocialUpgradeFoundationIntegrationTest"`: **`Tests run: 23, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: SOCIAL-UPGRADE-02B – Video Comment Likes API

- **Ngày thực hiện:** 2026-12-05
- **Nội dung đã triển khai:**
  - Tạo DTO `VideoCommentLikeResponse` (`commentId`, `likedByMe`, `likeCount`).
  - Bổ sung `likeComment(userId, videoId, commentId)` và `unlikeComment(userId, videoId, commentId)` vào `VideoInteractionService` (`@Transactional`):
    - Kiểm tra `userId == null` (`401 UNAUTHORIZED`) trước.
    - Khóa comment bằng `VideoCommentRepository.lockByIdForUpdate(commentId)` và xác minh comment thuộc đúng `videoId` (`404 VIDEO_COMMENT_NOT_FOUND` nếu không tồn tại hoặc sai video) trước khi gọi `requireActiveUser(userId)` (lock-before-consistent-read).
    - `likeComment` dùng `VideoCommentLikeRepository.insertIgnore(...)` bảo đảm idempotency và chống duplicate; `unlikeComment` dùng `deleteByCommentIdAndUserId(...)` (idempotent khi chưa like).
    - Cả hai đếm lại `likeCount` thực tế từ `VideoCommentLikeRepository.countByCommentId(commentId)`.
  - Bổ sung 2 endpoint vào `VideoController`:
    - `POST /api/v1/videos/{videoId}/comments/{commentId}/likes`
    - `DELETE /api/v1/videos/{videoId}/comments/{commentId}/likes`
  - Tạo `VideoCommentLikeIntegrationTest` kiểm tra toàn bộ các kịch bản trên MariaDB (like, repeat like, 2 user like, unlike không ảnh hưởng user khác, unlike khi chưa like, like lại sau unlike, guest 401, locked/deleted user, comment không tồn tại, comment thuộc video khác, concurrent likes).
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/video/dto/VideoCommentLikeResponse.java`
  - Tạo mới: `backend/src/test/java/com/smartshop/modules/video/VideoCommentLikeIntegrationTest.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/video/service/VideoInteractionService.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/video/controller/VideoController.java`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="VideoCommentLikeIntegrationTest,VideoShoppingIntegrationTest,VideoPersistenceIntegrationTest,SocialUpgradeFoundationIntegrationTest,SocialCommentReactionIntegrationTest"`: **`Tests run: 26, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: SOCIAL-UPGRADE-02B-FIX – Tighten Inactive User Integration Test Assertions

- **Ngày thực hiện:** 2026-12-05
- **Assertion đã siết chặt:**
  - Trong `VideoCommentLikeIntegrationTest.rejectsGuestInactiveDeletedUsersMissingCommentAndWrongVideo()`, thay `status().is4xxClientError()` cho tài khoản `UserStatus.LOCKED` và tài khoản đã xóa (`deletedAt != null`) bằng:
    - Ở tầng HTTP (`MockMvc` qua `JwtAuthenticationFilter` + `CustomUserDetails`): khẳng định chính xác HTTP `401 Unauthorized` và `errorCode = "UNAUTHORIZED"`.
    - Ở tầng Service (`VideoInteractionService.likeComment` gọi `requireActiveUser()`): khẳng định ném `ResourceNotFoundException` với `errorCode = "USER_NOT_FOUND"` (HTTP `404`).
- **File đã chỉnh sửa:**
  - `backend/src/test/java/com/smartshop/modules/video/VideoCommentLikeIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="VideoCommentLikeIntegrationTest,VideoShoppingIntegrationTest,VideoPersistenceIntegrationTest,SocialUpgradeFoundationIntegrationTest,SocialCommentReactionIntegrationTest"`: **`Tests run: 26, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: SOCIAL-UPGRADE-02B-FIX-2 – Assert Service HTTP Status Explicitly

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - Trong `VideoCommentLikeIntegrationTest.rejectsGuestInactiveDeletedUsersMissingCommentAndWrongVideo()`, bổ sung assertion `HttpStatus.NOT_FOUND` (cùng `ResourceNotFoundException` và `errorCode = "USER_NOT_FOUND"`) cho cả hai trường hợp `lockedUser.getId()` và `deletedUser.getId()` ở tầng Service (`VideoInteractionService.likeComment()`).
  - Giữ nguyên assertion HTTP `401 UNAUTHORIZED` ở tầng `MockMvc` và không thay đổi implementation.
- **File đã chỉnh sửa:**
  - `backend/src/test/java/com/smartshop/modules/video/VideoCommentLikeIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="VideoCommentLikeIntegrationTest,VideoShoppingIntegrationTest,VideoPersistenceIntegrationTest,SocialUpgradeFoundationIntegrationTest,SocialCommentReactionIntegrationTest"`: **`Tests run: 26, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: SOCIAL-UPGRADE-03 – Soft Delete & Admin Safety

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai & rà soát:**
  - Rà soát `SocialPostService.deletePost(...)` và `SocialModerationService.moderatePost(...)`:
    - `SocialPostService.deletePost` đã thực thi đúng Soft Delete (`status = DELETED`, `deleted_at = now`), lock `FOR UPDATE`, kiểm tra `401 UNAUTHORIZED` / `403 ACCESS_DENIED` / `404 POST_NOT_FOUND`, detach `SOCIAL_POST` media qua `MediaLinkService.detachMedia(...)` trong cùng transaction trước khi chuyển trạng thái `DELETED`, bảo toàn `social_posts`, `social_comments`, `social_post_reactions`, `social_reports` (gồm `PENDING`) và `social_moderation_logs`, không gọi trực tiếp `StorageProvider`.
    - `SocialModerationService.moderatePost` đã thực thi đúng `HIDE` (`PUBLISHED -> HIDDEN`, không detach media, không tạo outbox, ghi log `HIDE`), `RESTORE` (`HIDDEN -> PUBLISHED`, giữ nguyên media, ghi log `RESTORE`), và chặn `HIDE`/`RESTORE` trên bài viết `DELETED` (`409 POST_ALREADY_DELETED`), `POST_ALREADY_HIDDEN`, `POST_NOT_HIDDEN`.
  - Cập nhật `docs/22-Social-Feed-Design-Review.md` (mục `REV-10`): đồng bộ quyết định đã chốt (Soft Delete vẫn detach media ngay qua `MediaLinkService.detachMedia` + `MediaDeleteOutbox` kể cả khi có report `PENDING`, đồng thời giữ nguyên `social_reports` & `social_moderation_logs`).
  - Bổ sung integration tests trên MariaDB:
    - `SocialPostMediaIntegrationTest.adminHideAndRestorePreserveMediaAndRejectDeletedPostModeration`
    - `SocialPostMediaIntegrationTest.deletePostPreservesSharedMediaAndHistoricalCommentsReactionsReportsLogs`
    - `SocialUpgradeFoundationIntegrationTest.deletePostRollsBackMediaDetachWhenStatusUpdateFails`
- **File đã chỉnh sửa:**
  - `docs/22-Social-Feed-Design-Review.md`
  - `backend/src/test/java/com/smartshop/modules/social/SocialPostMediaIntegrationTest.java`
  - `backend/src/test/java/com/smartshop/modules/media/SocialUpgradeFoundationIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="SocialPostIntegrationTest,SocialPostMediaIntegrationTest,SocialModerationIntegrationTest,SocialCommentIntegrationTest,SocialUpgradeFoundationIntegrationTest,MediaLinkServiceIntegrationTest"`:
    - Tổng: **`Tests run: 43, Failures: 3, Errors: 0, Skipped: 0`**.
    - `SocialPostMediaIntegrationTest` (`6/6`), `SocialCommentIntegrationTest`, `SocialUpgradeFoundationIntegrationTest`, `MediaLinkServiceIntegrationTest` pass hoàn toàn.
    - 3 failure trên `GET /api/v1/social/feed` (`503` thay vì `200`) thuộc `SocialModerationIntegrationTest.directPostAndFourLevelCommentModerationAndBatchRestore` (1) và `SocialPostIntegrationTest` (2) do DB dev `smartshop_dev` đang có 3 bài đăng dev (`id = 1, 2, 4`) gắn `ATTACHED` media trong khi môi trường test chạy với `app.media.r2.enabled=false` (`UnconfiguredStorageProvider`) và 2 class test đó không mock `StorageProvider`.
  - `git diff --check -- backend docs/10-Progress-Log2.md docs/22-Social-Feed-Design-Review.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: SOCIAL-UPGRADE-03-FIX – Isolate Integration Test Data

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - Cô lập `SocialPostIntegrationTest` và `SocialModerationIntegrationTest` khỏi dữ liệu media có sẵn trong `smartshop_dev` khi chạy với `app.media.r2.enabled=false` bằng cách bổ sung `@MockitoBean private StorageProvider storageProvider;` và stub `storageProvider.buildPublicUrl(anyString())` trong `@BeforeEach` (cùng pattern của `SocialPostMediaIntegrationTest`), không xóa/sửa dữ liệu dev và không thay đổi production code.
- **File đã chỉnh sửa:**
  - `backend/src/test/java/com/smartshop/modules/social/SocialPostIntegrationTest.java`
  - `backend/src/test/java/com/smartshop/modules/social/SocialModerationIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="SocialPostIntegrationTest,SocialPostMediaIntegrationTest,SocialModerationIntegrationTest,SocialCommentIntegrationTest,SocialUpgradeFoundationIntegrationTest,MediaLinkServiceIntegrationTest"`:
    - `MediaLinkServiceIntegrationTest`: `11/11` pass
    - `SocialUpgradeFoundationIntegrationTest`: `13/13` pass
    - `SocialCommentIntegrationTest`: `4/4` pass
    - `SocialModerationIntegrationTest`: `5/5` pass
    - `SocialPostIntegrationTest`: `4/4` pass
    - `SocialPostMediaIntegrationTest`: `6/6` pass
    - Tổng: **`Tests run: 43, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### TASK: SOCIAL-UPGRADE-04 – Video Comment Reply, Like & Media

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - Cập nhật DTO `CreateVideoCommentRequest` (cho phép `content` tùy chọn khi có `mediaId`, bổ sung `parentCommentId`, `mediaId`), `VideoCommentMediaSummary` (`mediaId`, `mediaType`, `mimeType`, `url`, `sizeBytes`), và `VideoCommentResponse` (bổ sung `parentCommentId`, `depth`, `likeCount`, `likedByMe`, `replyCount`, `hasMoreReplies`, `media`, `replies`).
  - Bổ sung truy vấn phân trang root/replies, đếm direct replies và `findPreviewRepliesForRoots` (`ROW_NUMBER()`) vào `VideoCommentRepository`.
  - Cập nhật `VideoInteractionService`:
    - `createComment`: hỗ trợ root (`depth = 0`) và direct reply (`depth = 1`), từ chối reply vào reply (`400 VIDEO_COMMENT_REPLY_DEPTH_EXCEEDED`), kiểm tra `content` hoặc `mediaId` không cùng rỗng (`400 VIDEO_COMMENT_EMPTY`), kiểm tra parent thuộc đúng video (`404 VIDEO_COMMENT_NOT_FOUND`), và gắn tối đa 1 media (ảnh hoặc video) qua `MediaLinkService.attachMedia(userId, MediaEntityType.VIDEO_COMMENT, ...)` trong cùng transaction.
    - `getComments` & `getReplies`: trả root comments (kèm preview replies) và phân trang direct replies, batch-hydrate `likeCount`, `likedByMe`, `media` (không N+1).
    - Giữ nguyên API like/unlike comment (`SOCIAL-UPGRADE-02B`) và cascade delete tree + media outbox (`FIX SOCIAL-UPGRADE-01`).
  - Cập nhật `VideoController` (`GET /api/v1/videos/{videoId}/comments` hỗ trợ `replyLimit` + `viewerUserId`, thêm `GET /api/v1/videos/{videoId}/comments/{commentId}/replies`) và `SecurityConfig` (`permitAll` cho `GET .../comments/{commentId}/replies`).
  - Tạo `VideoCommentUpgradeIntegrationTest` kiểm tra đầy đủ trên MariaDB.
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/video/dto/VideoCommentMediaSummary.java`
  - Tạo mới: `backend/src/test/java/com/smartshop/modules/video/VideoCommentUpgradeIntegrationTest.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/video/dto/CreateVideoCommentRequest.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/video/dto/VideoCommentResponse.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/video/repository/VideoCommentRepository.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/video/service/VideoInteractionService.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/video/controller/VideoController.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/security/SecurityConfig.java`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml test -Dtest="VideoCommentUpgradeIntegrationTest,VideoCommentLikeIntegrationTest,VideoShoppingIntegrationTest,VideoPersistenceIntegrationTest,SocialUpgradeFoundationIntegrationTest"`:
    - `SocialUpgradeFoundationIntegrationTest`: `13/13` pass
    - `VideoCommentLikeIntegrationTest`: `3/3` pass
    - `VideoCommentUpgradeIntegrationTest`: `2/2` pass
    - `VideoPersistenceIntegrationTest`: `2/2` pass
    - `VideoShoppingIntegrationTest`: `5/5` pass
    - Tổng: **`Tests run: 25, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `git diff --check -- backend docs/10-Progress-Log2.md`: exit code `0`.
- **Trạng thái:** Implementation completed – awaiting project owner review.


---

### :TASK SOCIAL-UPGRADE-05 – Social Comments UI & Post Delete Action

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - Rà soát Social Comments UI (`SocialCommentsSection`, `SocialCommentNode`, `SocialCommentComposer`, `SocialDeleteCommentDialog`): đã hoàn thiện đầy đủ cây bình luận/phản hồi, composer, sửa/xóa inline + dialog, loading/empty/error/load more và responsive theo API hiện tại; không cần sửa đổi trùng lặp.
  - Bổ sung chức năng Xóa bài đăng Social cho chủ bài viết (`isOwner`):
    - Thêm `useDeleteSocialPostMutation()` và `removePostFromInfiniteCaches(...)` trong `frontend/src/features/social/hooks/useSocialFeed.js` để xóa bài viết khỏi cache `feeds`, `myPostsList`, xóa cache `detail`/`editable-post` và invalidate danh sách.
    - Tạo `frontend/src/features/social/components/SocialDeletePostDialog.jsx` (hộp thoại xác nhận xóa bài viết, hỗ trợ `Escape`, trạng thái `isDeleting`, hiển thị lỗi).
    - Cập nhật `SocialPostHeader.jsx` và `SocialPostCard.jsx` để hiển thị nút `Xóa bài viết` (`Trash2`, chỉ hiện với chủ bài đăng khi có `onDeletePost`).
    - Tích hợp `SocialDeletePostDialog` và thông báo thành công vào `SocialFeedPage.jsx`, `MySocialPostsPage.jsx`, và `SocialPostDetailPage.jsx` (điều hướng về `/feed` sau khi xóa ở trang chi tiết).
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/social/components/SocialDeletePostDialog.jsx`
  - Chỉnh sửa: `frontend/src/features/social/hooks/useSocialFeed.js`
  - Chỉnh sửa: `frontend/src/features/social/components/SocialPostHeader.jsx`
  - Chỉnh sửa: `frontend/src/features/social/components/SocialPostCard.jsx`
  - Chỉnh sửa: `frontend/src/features/social/pages/SocialFeedPage.jsx`
  - Chỉnh sửa: `frontend/src/features/social/pages/MySocialPostsPage.jsx`
  - Chỉnh sửa: `frontend/src/features/social/pages/SocialPostDetailPage.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing, không có warning mới).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.00s`).
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live cho luồng xóa bài đăng và Social Comments UI; frontend hiện chưa hỗ trợ hiển thị media đính kèm hay reaction trên từng bình luận Social do `SocialCommentNodeResponse` ở backend hiện tại chưa trả các trường này.
- **Trạng thái:** Awaiting owner review.


---

### TASK: SOCIAL-UPGRADE-06 – Video Reels Frontend Upgrade

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - Mở rộng `MEDIA_PURPOSES` và `VIDEO_SUPPORTED_PURPOSES` trong `frontend/src/features/media/utils/mediaValidation.js` thêm purpose `VIDEO_COMMENT` (hỗ trợ tối đa 1 ảnh JPG/PNG/WebP <= 5MB hoặc 1 video MP4/WebM <= 50MB).
  - Cập nhật `frontend/src/features/video/api/videoApi.js`:
    - `getComments(videoId, { page, size, replyLimit })`
    - `getCommentReplies(videoId, commentId, { page, size })`
    - `createComment(videoId, { content, parentCommentId, mediaId })`
    - `likeComment(videoId, commentId)` & `unlikeComment(videoId, commentId)`
  - Cập nhật `frontend/src/features/video/hooks/useVideos.js`:
    - Bổ sung `videoKeys.commentRepliesGroup` / `videoKeys.commentReplies`, `useVideoCommentRepliesInfiniteQuery`, `patchVideoCommentInCaches`, và `useToggleVideoCommentLikeMutation` (optimistic update + rollback trên cache bình luận gốc và danh sách phản hồi).
    - Cập nhật `useCreateCommentMutation` (hỗ trợ `{ content, parentCommentId, mediaId }` và invalidate cache replies) và `useDeleteCommentMutation` (hỗ trợ `{ commentId, parentCommentId, deletedCount }` để trừ chính xác `commentCount` và làm mới replies).
  - Tạo mới `frontend/src/features/video/components/VideoCommentItem.jsx`: hiển thị bình luận gốc (`depth === 0`), media đính kèm (ảnh/video), nút ❤️ Like/Unlike, nút `"Trả lời"` (chỉ ở bình luận gốc, không cho phép reply-to-reply), nút xóa cho chủ bình luận, danh sách phản hồi trực tiếp 1 cấp (`ml-8 border-l-2 pl-3`), và lazy `"Xem X phản hồi"` / `"Xem thêm phản hồi"` / `"Thu gọn"` kèm trạng thái loading/error/retry.
  - Cập nhật `frontend/src/features/video/components/VideoCommentsPanel.jsx`: tích hợp luồng reply banner + focus input, đính kèm tối đa 1 media qua `useMediaUpload({ purpose: 'VIDEO_COMMENT', maxFiles: 1 })`, preview media trước khi gửi kèm nút xóa/retry upload, và ❤️ Like bình luận (điều hướng guest tới `/login`), giữ nguyên layout responsive desktop (`380px` aside) và mobile (`72dvh` bottom sheet).
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/video/components/VideoCommentItem.jsx`
  - Chỉnh sửa: `frontend/src/features/media/utils/mediaValidation.js`
  - Chỉnh sửa: `frontend/src/features/video/api/videoApi.js`
  - Chỉnh sửa: `frontend/src/features/video/hooks/useVideos.js`
  - Chỉnh sửa: `frontend/src/features/video/components/VideoCommentsPanel.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác, không có warning trong các file vừa sửa).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.00s`).
  - `git diff --check -- frontend docs/10-Progress-Log2.md`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live cho luồng bình luận/phản hồi/like/media trên Video Reels.
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### FIX: SOCIAL-UPGRADE-06-FIX – Correct Video Comment Media Upload Integration

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - Sửa khớp contract của `useMediaUpload` trong `frontend/src/features/video/components/VideoCommentsPanel.jsx` (không sửa `useMediaUpload.js`):
    - Lấy `mediaId` bằng `activeMediaItem.result?.mediaId`.
    - Hiển thị tên file bằng `activeMediaItem.filename` và dung lượng bằng `activeMediaItem.sizeBytes`.
    - Gọi `mediaUpload.removeItem(activeMediaItem.id)` và `mediaUpload.retryItem(activeMediaItem.id)`.
    - Tạo và thu hồi Object URL an toàn (`URL.createObjectURL` / `URL.revokeObjectURL` qua `previewUrlRef` khi chọn file, gỡ tệp, gửi thành công hoặc unmount) kết hợp fallback `activeMediaItem.result?.url` để preview cả ảnh và video trước khi gửi.
    - Chặn gửi bình luận khi upload đang chạy hoặc khi tệp đính kèm đang ở trạng thái `error`; reset trạng thái upload và thu hồi Object URL sau khi gửi thành công.
  - Bổ sung xử lý lỗi thao tác trong `handleToggleLike` và `handleDelete`:
    - Bắt Promise rejection trong `try / catch / finally`, hiển thị thông báo lỗi qua `actionError` (có nút đóng) và giữ nguyên cơ chế optimistic rollback khi Like/Unlike lỗi cũng như giữ nguyên dữ liệu cache khi xóa bình luận thất bại.
- **File đã chỉnh sửa:**
  - Chỉnh sửa: `frontend/src/features/video/components/VideoCommentsPanel.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.08s`).
  - `git diff --check -- frontend`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live cho luồng upload media, gửi/xóa/like bình luận và hiển thị lại ảnh/video từ Backend.
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-UPGRADE-05-FIX – Complete Social Comment Reactions & Media

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Backend – Social Comment Reactions (6 cảm xúc) & Batch Hydration:**
    - Mở rộng `SocialCommentNodeResponse` bổ sung `myReaction`, `reactionCount`, `reactionBreakdown`, và `media` (`List<SocialPostMediaItem>`).
    - Cập nhật `SocialInteractionController.getRootComments(...)` và `getReplies(...)` truyền `viewerUserId` từ `@AuthenticationPrincipal CustomUserDetails` (`null` cho guest).
    - Cập nhật `SocialCommentService` hydrate hàng loạt (batch query, không N+1) `reactionBreakdown`, `reactionCount`, `myReaction` (chỉ query khi `viewerUserId != null`) và `media` cho cả root comments, preview replies, paginated replies và `updateComment`.
  - **Backend – Social Comment Media (tối đa 1 ảnh + 1 video):**
    - Cập nhật `MediaLinkService` tách giới hạn tổng của `SOCIAL_COMMENT` thành tối đa 2 tệp (giữ `maxAllowedForPurposeAndType` = 1 `IMAGE` và 1 `VIDEO`, nên chỉ cho phép tối đa 1 ảnh và 1 video, không cho phép 2 ảnh hoặc 2 video), đồng thời giữ nguyên `VIDEO_COMMENT` tối đa 1 tệp.
    - Mở rộng `CreateSocialCommentRequest` thêm `mediaIds`, cập nhật `SocialCommentService.createComment(...)` cho phép bình luận/phản hồi chỉ có media hoặc kết hợp chữ + media, xác thực `mediaIds` và attach qua `MediaLinkService`.
    - Cập nhật `SocialCommentService.updateComment(...)` giữ nguyên media đính kèm khi sửa nội dung chữ; cập nhật `deleteComment(...)` gọi `mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_COMMENT, deletedCommentIds)` để tách link và đẩy vào `MediaDeleteOutbox` theo quy trình Media hiện có.
  - **Frontend – Social Comment Reactions & Media Upload/Rendering:**
    - Thêm `'SOCIAL_COMMENT'` vào `MEDIA_PURPOSES` và `VIDEO_SUPPORTED_PURPOSES` trong `frontend/src/features/media/utils/mediaValidation.js`.
    - Mở rộng `socialApi.js` (`createComment` với `mediaIds`, `putCommentReaction`, `deleteCommentReaction`) và `useSocialComments.js` (`useToggleSocialCommentReactionMutation` với optimistic update + rollback trên toàn bộ cache root & replies).
    - Nâng cấp `SocialCommentComposer.jsx` sử dụng `useMediaUpload({ purpose: 'SOCIAL_COMMENT', maxFiles: 2 })`, kiểm tra tối đa 1 ảnh và 1 video, preview cục bộ an toàn bằng `URL.createObjectURL` / `URL.revokeObjectURL`, gỡ từng tệp, retry khi lỗi, chặn gửi khi đang upload hoặc có lỗi upload, hỗ trợ gửi chỉ có media cho cả bình luận gốc và phản hồi.
    - Nâng cấp `SocialCommentNode.jsx` tích hợp `SocialReactionPicker` (6 cảm xúc, thống kê breakdown + count, chuyển guest sang flow đăng nhập) và `CommentMediaGallery` (hiển thị ảnh responsive kèm lightbox phóng to, video có `controls` không tự động phát, trạng thái fallback lỗi, giữ nguyên media khi sửa nội dung).
    - Cập nhật `SocialCommentsSection.jsx` truyền `{ content, mediaIds }` cho tạo bình luận gốc và phản hồi.
- **File đã chỉnh sửa:**
  - Backend:
    - `backend/src/main/java/com/smartshop/modules/media/service/MediaLinkService.java`
    - `backend/src/main/java/com/smartshop/modules/social/dto/CreateSocialCommentRequest.java`
    - `backend/src/main/java/com/smartshop/modules/social/dto/SocialCommentNodeResponse.java`
    - `backend/src/main/java/com/smartshop/modules/social/controller/SocialInteractionController.java`
    - `backend/src/main/java/com/smartshop/modules/social/service/SocialCommentService.java`
    - `backend/src/test/java/com/smartshop/modules/media/SocialUpgradeFoundationIntegrationTest.java`
    - `backend/src/test/java/com/smartshop/modules/social/SocialCommentIntegrationTest.java`
  - Frontend:
    - `frontend/src/features/media/utils/mediaValidation.js`
    - `frontend/src/features/social/api/socialApi.js`
    - `frontend/src/features/social/hooks/useSocialComments.js`
    - `frontend/src/features/social/components/SocialCommentComposer.jsx`
    - `frontend/src/features/social/components/SocialCommentNode.jsx`
    - `frontend/src/features/social/components/SocialCommentsSection.jsx`
  - Progress Log (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="SocialCommentIntegrationTest,SocialCommentReactionIntegrationTest,SocialUpgradeFoundationIntegrationTest"`:
    - `SocialUpgradeFoundationIntegrationTest`: `13/13` pass
    - `SocialCommentIntegrationTest`: `6/6` pass
    - `SocialCommentReactionIntegrationTest`: `4/4` pass
    - Tổng: **`Tests run: 23, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.00s`).
  - `git diff --check -- backend frontend` và `git diff --check -- docs/10-Progress-Log2.md`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live cho luồng Social Comment Reactions & Media (upload thực tế lên R2, thao tác UI trực tiếp và reload trang).
- **Trạng thái:** Implementation completed – awaiting project owner review.

---

### TASK: SOCIAL-UPGRADE-05-FIX-2 – Limit Reply Comment Media to One File

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - Cập nhật `frontend/src/features/social/components/SocialCommentComposer.jsx`:
    - Cấu hình `maxMediaFiles = isReplyMode ? 1 : 2` và truyền `maxFiles: maxMediaFiles` vào `useMediaUpload({ purpose: 'SOCIAL_COMMENT', maxFiles: maxMediaFiles })`.
    - Trong `handleFileChange`:
      - Ở `mode="reply"`: từ chối mọi tệp mới nếu đã có 1 tệp (dù khác loại), và nếu người dùng chọn nhiều tệp cùng lúc thì chỉ nhận tệp đầu tiên kèm thông báo từ chối các tệp vượt giới hạn.
      - Ở `mode="root"`: giữ nguyên giới hạn tối đa 1 ảnh + 1 video (tổng 2 tệp).
    - Đặt `multiple={!isReplyMode}` trên `<input type="file">` và khóa nút chọn tệp khi `mediaUpload.items.length >= maxMediaFiles` (cho phép chọn lại sau khi gỡ tệp).
    - Giữ nguyên cơ chế preview, remove, progress, retry tại chỗ (`retryItem(item.id)` không tạo thêm tệp), gửi media-only và xử lý lỗi hiện tại.
- **File đã chỉnh sửa:**
  - Chỉnh sửa: `frontend/src/features/social/components/SocialCommentComposer.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.11s`).
  - `git diff --check -- frontend`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live cho luồng upload/gửi/gỡ/retry trên composer phản hồi và bình luận chính.
- **Trạng thái:** Awaiting owner review.

---

### TASK: UI-FIX – Product Image & Message Wrapping

- **Ngày thực hiện:** 2026-12-06
- **Nguyên nhân và cách sửa:**
  - **Product Listing (`frontend/src/features/catalog/pages/ProductsPage.jsx`):**
    - Nguyên nhân: Thẻ ảnh sản phẩm trong lưới dùng `object-cover`, khiến ảnh có tỷ lệ khác nhau (điện thoại, laptop, phụ kiện) bị cắt mất phần viền.
    - Cách sửa: Đổi ảnh sang `object-contain`, căn giữa theo cả chiều ngang và chiều dọc trong khung đồng nhất `flex aspect-[4/3] w-full items-center justify-center overflow-hidden rounded-t-xl bg-muted/30 p-2`, giữ nguyên bố cục lưới, kích thước card và responsive.
  - **Messages (`frontend/src/features/chat/components/ChatThread.jsx`):**
    - Nguyên nhân: Bubble tin nhắn dùng `max-w-[calc(100%-2.25rem)]` bên trong flex row nằm trong cột `flex-col items-end/items-start` kết hợp `[overflow-wrap:anywhere]`, làm `100%` bị tính theo độ rộng co gọn và `min-content` co về từng ký tự, khiến tin nhắn ngắn (`hello`, `ok`) bị xuống nhiều dòng bất thường.
    - Cách sửa: Chuyển flex row bọc bubble + nút thao tác sang `w-fit min-w-0 max-w-full`, thay `max-w-[calc(100%-2.25rem)]` trên bubble (cả tin nhắn thường và tin nhắn đã thu hồi) bằng `w-fit min-w-[2.5rem] max-w-full`, và bỏ `[overflow-wrap:anywhere]` để giữ `whitespace-pre-wrap break-words` (hiển thị tin nhắn ngắn trên 1 dòng, vẫn tự xuống dòng với câu dài/nhiều dòng/URL dài).
- **Files đã thay đổi:**
  - Chỉnh sửa: `frontend/src/features/catalog/pages/ProductsPage.jsx`
  - Chỉnh sửa: `frontend/src/features/chat/components/ChatThread.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kết quả kiểm thử:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.19s`).
  - `git diff --check -- frontend` và `git diff --check -- docs/10-Progress-Log2.md`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa kiểm thử trực quan trên trình duyệt live với dữ liệu ảnh đa tỷ lệ và các tin nhắn thực tế trên desktop/mobile.
- **Trạng thái:** Awaiting owner review.

---

### TASK: AUTH-UI-UPGRADE-01 – Integrate Midnight AI + Trust Design

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - Audit luồng xác thực hiện tại (`authApi.js`, `authSchemas.js`, `useAuth.js`, `App.jsx`, `AuthLayout.jsx`, `LoginPage.jsx`, `RegisterPage.jsx`) và đối chiếu **STYLE 3 – MIDNIGHT AI + TRUST** trong `docs/maugiaodien/smartshop_minimal_luxury_dark_4_styles.html`:
    - Hệ thống hiện tại chỉ có `/login`, `/register` và `/account` (chưa có `/forgot-password`, `/terms`, `/privacy`).
    - Bảo toàn hoàn toàn `authApi.login`, `authApi.register`, `loginSchema`, `registerSchema`, `useAuth().setSession`, xử lý `fieldErrors`/`EMAIL_ALREADY_EXISTS`, và redirect theo `location.state?.from?.pathname || '/account'`.
  - Cập nhật `frontend/src/index.css`: thêm keyframes và helper classes (`auth-aurora`, `auth-marquee`, `auth-shake`, `auth-fade-up`, `.auth-marquee-mask`, `.auth-grid-bg`) kèm `@media (prefers-reduced-motion: reduce)`.
  - Nâng cấp `frontend/src/components/layout/AuthLayout.jsx` theo STYLE 3:
    - Desktop 2 cột: cột trái Midnight xanh đen (`#060B18`) với grid background, aurora glow, cursor spotlight, Bento Showcase (Trợ lý mua sắm AI, Video Reels, Tin nhắn & Đơn hàng) và marquee; không dùng các số liệu quảng cáo chưa xác minh.
    - Mobile: header tối gọn bên trên, form trắng bên dưới (`min-h-dvh`, `overflow-x-hidden`, padding đáy an toàn cho bàn phím), bộ chuyển tab `Đăng nhập` / `Đăng ký`.
  - Nâng cấp `frontend/src/features/auth/pages/LoginPage.jsx` và `RegisterPage.jsx`:
    - Input có icon, trạng thái focus rõ ràng, ẩn/hiện mật khẩu, cảnh báo Caps Lock, banner lỗi có hiệu ứng rung, nút submit có loading state + shimmer, và thanh đo độ mạnh mật khẩu hỗ trợ UI trên `RegisterPage` (không thay thế validation Zod/Backend).
- **File đã chỉnh sửa:**
  - `frontend/src/index.css`
  - `frontend/src/components/layout/AuthLayout.jsx`
  - `frontend/src/features/auth/pages/LoginPage.jsx`
  - `frontend/src/features/auth/pages/RegisterPage.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.16s`).
  - `git diff --check -- frontend` và `git diff --check -- docs/10-Progress-Log2.md`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live cho luồng đăng nhập, đăng ký, redirect theo role và kiểm tra responsive trên thiết bị di động thực tế.
- **Trạng thái:** Awaiting owner review.

---

### TASK: AUTH-UI-UPGRADE-01-FIX – Unify Desktop Authentication Layout

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - Kiểm tra router thực tế tại `frontend/src/routes/AppRouter.jsx`: xác nhận route Video Reels là `/videos` (`VideoFeedPage`).
  - Thống nhất bố cục `frontend/src/components/layout/AuthLayout.jsx` trên mọi kích thước màn hình (Mobile, Tablet, Laptop, Desktop) theo chuẩn giao diện mobile đã được duyệt:
    - Bỏ hoàn toàn cột giới thiệu bên trái trên desktop (`<aside>` 2 cột cũ).
    - Sử dụng một Header Midnight đồng nhất (`#060B18`, `auth-grid-bg`, hiệu ứng aurora): logo SmartShop bên trái, slogan và mô tả ngắn bên dưới; bỏ nhãn `AI COMMERCE` và thay bằng liên kết `Khám phá Video Reels` trỏ tới `/videos` ở góc phải.
    - Khối form nền trắng bo tròn góc trên (`-mt-6 rounded-t-[28px]`) căn giữa theo chiều ngang với `max-w-[540px]`, giữ nguyên tab chuyển `Đăng nhập` / `Đăng ký`, typography, khoảng cách cân đối và chống scroll ngang (`min-h-dvh w-full overflow-x-hidden`).
  - Giữ nguyên hoàn toàn logic xác thực, validation, `LoginPage.jsx` và `RegisterPage.jsx`.
- **File đã chỉnh sửa:**
  - `frontend/src/components/layout/AuthLayout.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `1.96s`).
  - `git diff --check -- frontend` và `git diff --check -- docs/10-Progress-Log2.md`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trực quan trên trình duyệt live ở các kích thước `390px`, `768px`, `1366px`, `1920px` và kiểm thử E2E đăng nhập/đăng ký với backend live.
- **Trạng thái:** Awaiting owner review.

---

### TASK: SHOP-01 – Audit Existing Shop Architecture & Plan Storefront

- **Ngày thực hiện:** 2026-12-06
- **Phạm vi:** Chỉ audit kiến trúc hiện có và lập kế hoạch triển khai **Public Shop Storefront**; không sửa source code, API, Database/migration hay Frontend.
- **Kết quả audit chính:**
  - **Store / Shop:** Đã có bảng `stores` (`V1__init_schema.sql`), `Store`, `StoreStatus` (`ACTIVE`, `INACTIVE`, `SUSPENDED`), `PublicStoreController` (`GET /api/v1/stores/{id}` `.permitAll()`), `PublicStoreResponse` (`id`, `storeName`, `slug`, `description`, `logoUrl`, `contactEmail`, `contactPhone`, `status`, `createdAt`). Chưa có `bannerUrl`/`coverUrl` trên `stores` (dù `MediaPurpose.STORE_COVER` đã có sẵn ở module Media), chưa có `address` trên `stores`, chưa có lookup theo `slug`, và `StoreService.getPublicStore` chưa kiểm tra trạng thái `User.status` của chủ Shop (trong khi `ChatService` có kiểm tra).
  - **Product:** `GET /api/v1/products/search` (`.permitAll()`) đã hỗ trợ sẵn `storeId`, `keyword`, `categoryId`, `minPrice`, `maxPrice`, `sort` (`newest`, `price_asc`, `price_desc`), `page`, `size`, tự động lọc `p.deletedAt IS NULL`, `p.status = 'ACTIVE'`, `p.store.status = 'ACTIVE'`, `p.category.status = 'ACTIVE'`.
  - **Review / Rating:** Đã có cả `ProductReview` và `StoreReview` (`store_reviews` ở `V7`), cùng API công khai `GET /api/v1/stores/{storeId}/reviews` và `GET /api/v1/stores/{storeId}/reviews/summary` (`ReviewSummaryResponse` có `averageRating`, `totalVisibleReviews`, `ratingCounts` 1..5 sao), và UI `ReviewSection(targetType="STORE")` đã gắn trong `StoreDetailPage.jsx`.
  - **Chat:** Đã có `POST /api/v1/conversations` (`{ storeId }`) yêu cầu đăng nhập (`CUSTOMER`, `SELLER`, `ADMIN`), chặn tự chat với Shop của chính mình (`409 CANNOT_CHAT_OWN_STORE`) và chặn Shop/chủ Shop không `ACTIVE`.
  - **Follow Shop:** Chưa có bảng, entity, repository hay API theo dõi Shop.
  - **Frontend:** Đã có `/stores/:id` (`StoreDetailPage.jsx`), nhưng hiện đang nằm trong `<ProtectedRoute />` (guest bị đẩy về `/login`), chưa có banner/tabs/danh sách sản phẩm/tìm kiếm lọc trong Shop/voucher Shop/nút Follow, và `ProductsPage.jsx` đang hiển thị tên Shop dạng text tĩnh chưa link tới `/stores/:id`.
- **File đã chỉnh sửa:**
  - Chỉ append `docs/10-Progress-Log2.md` (không sửa bất kỳ file code/migration nào).
- **Trạng thái:** Awaiting project owner review.

---

### TASK: SHOP-02 – Public Shop Storefront & Profile

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Tài liệu trung tâm:** Tạo mới `docs/trangchushop/SHOP-MODULE-OVERVIEW.md` ghi nhận kết quả audit `SHOP-01` (`COMPLETED`), 4 quyết định chính thức từ Project Owner, kiến trúc mục tiêu, roadmap và acceptance criteria (`SHOP-02` trạng thái `REVIEWING`).
  - **Database & Backend:**
    - Thêm Flyway migration `V16__add_store_cover_url.sql` thêm cột `cover_url VARCHAR(1000) NULL` vào `stores`.
    - Mở rộng `Store`, `PublicStoreResponse`, `StoreResponse` với `coverUrl`; tạo `UpdateStoreCoverRequest` và endpoint `PUT /api/v1/seller/stores/me/cover` trong `SellerStoreController`.
    - Cập nhật `StoreService`: tái sử dụng `MediaLinkService` + `MediaPurpose.STORE_COVER` qua helper `updateMyStoreMedia` (kiểm tra ownership và `MediaPurpose`, detach cover cũ vào `MediaDeleteOutbox`, không xóa vật lý trực tiếp); đồng bộ kiểm tra chủ Shop `UserStatus.ACTIVE` & `deletedAt == null` trong `getPublicStore(...)`.
    - Cập nhật `ProductRepository` & `ProductService`: hỗ trợ `sort=best_selling` (ưu tiên `soldCount` ròng cao nhất), đồng thời lọc `p.store.deletedAt IS NULL`, `p.store.user.deletedAt IS NULL`, `p.store.user.status = 'ACTIVE'` cho truy vấn public.
    - Tạo mới `PublicStorefrontIntegrationTest.java` kiểm thử Guest access, 404/locked store, `best_selling`, và lifecycle/security cập nhật banner.
  - **Frontend:**
    - Mở Guest access trong `AppRouter.jsx` cho `/products`, `/products/:id`, `/stores/:id`; thêm guard redirect `/login` khi Guest bấm Thêm vào giỏ/Mua ngay ở `ProductDetailPage.jsx`.
    - Tạo `ProductCard.jsx` dùng chung cho `ProductsPage.jsx` và `StoreDetailPage.jsx`; tạo `useStore.js`; thêm `updateMyStoreCover` vào `storeApi.js` và UI tải/đổi Banner (`STORE_COVER`) vào `SellerStorePage.jsx`.
    - Nâng cấp `StoreDetailPage.jsx` thành Public Shop Storefront gồm: Shop Header + Banner (kèm default fallback & `onError`), Logo, Trạng thái, Mô tả, Điểm đánh giá Shop (`usePublicReviewSummary`), Số sản phẩm, Thông tin liên hệ công khai, nút `Chat với Shop` (Guest redirect `/login`, Customer mở conversation), Navigation Tabs (`Trang chủ`, `Sản phẩm`, `Đánh giá`, `Thông tin Shop`), và Shop Home (Sản phẩm nổi bật theo `soldCount` + Sản phẩm mới nhất).
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="PublicStorefrontIntegrationTest,SellerStoreLogoIntegrationTest,StoreAndSellerIntegrationTest,CatalogIntegrationTest"`: **`Tests run: 33, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.87s`).
  - `git diff --check -- backend frontend`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live và R2 storage thực tế cho giao diện Storefront và upload banner trên desktop/tablet/mobile.
- **Trạng thái:** Awaiting project owner review (`REVIEWING`).

---

### TASK: SHOP-02-FIX – Refine Store Header, About Tab & Cover Image Cropping

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Tinh chỉnh Store Header & Tab Trang chủ / Thông tin Shop (`frontend/src/features/store/pages/StoreDetailPage.jsx`):**
    - Tách `-mt-10 sm:-mt-12` chỉ áp dụng cho `StoreAvatar`, đưa tên Shop, `StoreStatusBadge`, `@slug` và nút `Chat với Shop` nằm gọn trong vùng nền trắng bên dưới ảnh bìa (không còn đè/chồng lên ảnh bìa trên desktop và mobile).
    - Bỏ dòng mô tả ngắn dưới tên Shop trên Store Header.
    - Xóa card `"Giới thiệu cửa hàng"` khỏi tab `Trang chủ`; giữ phần mô tả đầy đủ trong tab `Thông tin Shop` (kèm fallback `"Cửa hàng chưa cập nhật mô tả."`).
  - **Cắt ảnh bìa Shop (`frontend/src/features/store/components/StoreCoverCropDialog.jsx` & `SellerStorePage.jsx`):**
    - Tạo `StoreCoverCropDialog.jsx` tái sử dụng kiến trúc Canvas crop sẵn có (không cài thêm dependency): kéo ảnh chọn vùng hiển thị, phóng to/thu nhỏ (`1x–3x`), xem trước đúng tỷ lệ banner `4:1` (xuất ảnh `1600x400` WebP/JPEG), nút `Hủy` và `Xác nhận`, thanh tiến trình upload và xử lý lỗi giữ nguyên ảnh bìa cũ.
    - Tích hợp vào `SellerStorePage.jsx`: chỉ gọi `POST /media/upload` (`purpose: 'STORE_COVER'`) và `PUT /seller/stores/me/cover` sau khi chủ Shop bấm `Xác nhận` trong hộp thoại cắt ảnh.
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/store/components/StoreCoverCropDialog.jsx`
  - Chỉnh sửa: `frontend/src/features/store/pages/StoreDetailPage.jsx`
  - Chỉnh sửa: `frontend/src/features/store/pages/SellerStorePage.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.08s`).
  - `git diff --check -- frontend` và `git diff --check -- docs/10-Progress-Log2.md`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live và R2 storage thực tế cho luồng cắt/upload ảnh bìa và kiểm tra trực quan Store Header trên desktop/mobile.
- **Trạng thái:** REVIEWING – Awaiting owner review.

---

### TASK: SHOP-03 – Shop Product Listing, Search, Filter & Sort

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Tái sử dụng Backend API (không sửa production Backend):** `GET /api/v1/products/search` đã hỗ trợ đầy đủ `storeId`, `keyword`, `categoryId`, `minPrice`, `maxPrice`, `sort` (`newest`, `best_selling`, `price_asc`, `price_desc`), `page`, `size`; `GET /api/v1/categories` trả danh mục công khai.
  - **Frontend – `ProductCard.jsx`:** Refactor cấu trúc thẻ để liên kết trang chi tiết sản phẩm (`/products/:id`) và liên kết tên Shop (`/stores/:storeId`) hoạt động độc lập, không tạo nested `<a>` / `<Link>`; giữ nguyên hiển thị giá, ảnh, đánh giá và số lượng đã bán trên cả `ProductsPage` và `StoreDetailPage`.
  - **Frontend – `StoreProductsTab.jsx` & `StoreDetailPage.jsx`:**
    - Tìm kiếm theo tên sản phẩm / thương hiệu (chỉ gọi API khi submit / Enter, không gọi liên tục theo từng ký tự, tự động về trang đầu).
    - Lọc danh mục từ `catalogApi.getPublicCategories()` (có `"Tất cả danh mục"`, loading/error/retry).
    - Lọc khoảng giá (kiểm tra giá không âm hợp lệ và `minPrice <= maxPrice`, hiển thị lỗi và không gửi giá trị không hợp lệ lên API).
    - Sắp xếp: `newest`, `best_selling`, `price_asc`, `price_desc`.
    - Phân trang (`Trước` / `Sau`, số trang hiện tại / tổng trang), hiển thị số lượng tìm thấy, loading skeleton, empty state kèm `"Xóa bộ lọc"`, error state kèm `"Thử lại"`.
  - **Backend Integration Test:** Bổ sung `storeProductSearchFiltersByStoreCategoryPriceSortAndPagination()` trong `PublicStorefrontIntegrationTest.java`.
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/store/components/StoreProductsTab.jsx`
  - Chỉnh sửa: `frontend/src/features/catalog/components/ProductCard.jsx`
  - Chỉnh sửa: `frontend/src/features/store/pages/StoreDetailPage.jsx`
  - Chỉnh sửa (test): `backend/src/test/java/com/smartshop/modules/store/PublicStorefrontIntegrationTest.java`
  - Cập nhật: `docs/trangchushop/SHOP-MODULE-OVERVIEW.md` (`SHOP-03: REVIEWING`)
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="PublicStorefrontIntegrationTest,CatalogIntegrationTest"`:
    - `PublicStorefrontIntegrationTest`: `4/4` pass
    - `CatalogIntegrationTest`: `5/5` pass
    - Tổng: **`Tests run: 9, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.90s`).
  - `git diff --check -- backend frontend`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live cho thao tác tìm kiếm/lọc/sắp xếp/phân trang trên tab Sản phẩm của `StoreDetailPage` và click link Shop trên `ProductCard`.
- **Trạng thái:** REVIEWING – Awaiting owner review.

---

### TASK: SHOP-03-FIX – Correct Price Range Filtering

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Backend (`ProductRepository.java`):** Hợp nhất hai điều kiện `EXISTS` độc lập (`minPrice` và `maxPrice`) thành một `EXISTS` duy nhất trên cùng một `ProductVariant vp` (`vp.status = 'ACTIVE' AND (:minPrice IS NULL OR vp.price >= :minPrice) AND (:maxPrice IS NULL OR vp.price <= :maxPrice)`) cho cả `value` và `countQuery` của cả 4 query (`searchPublicProductIdsNewest`, `searchPublicProductIdsPriceAsc`, `searchPublicProductIdsPriceDesc`, `searchPublicProductIdsBestSelling`).
  - **Backend Integration Test (`PublicStorefrontIntegrationTest.java`):** Bổ sung `priceRangeFilterRequiresSingleVariantMatchingBothBoundsAcrossAllSorts()` kiểm thử sản phẩm có 2 biến thể (100.000 và 500.000) qua cả 4 kiểu sắp xếp (`newest`, `price_asc`, `price_desc`, `best_selling`) với khoảng `200.000–300.000`, `400.000–600.000`, `minPrice = 200.000`, `maxPrice = 300.000`.
  - **Frontend (`StoreProductsTab.jsx`):** Chỉ áp dụng khoảng giá (`appliedPrice`) khi submit form cùng từ khóa (không gọi API liên tục khi đang gõ giá), hiển thị lỗi validation nếu giá âm/không hợp lệ/`minPrice > maxPrice` và giữ nguyên bộ lọc đang áp dụng khi giá nhập tạm thời không hợp lệ.
- **File đã chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/catalog/repository/ProductRepository.java`
  - `backend/src/test/java/com/smartshop/modules/store/PublicStorefrontIntegrationTest.java`
  - `frontend/src/features/store/components/StoreProductsTab.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="PublicStorefrontIntegrationTest,CatalogIntegrationTest"`:
    - `PublicStorefrontIntegrationTest`: `5/5` pass
    - `CatalogIntegrationTest`: `5/5` pass
    - Tổng: **`Tests run: 10, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `3.64s`).
  - `git diff --check -- backend frontend` và `git diff --check -- docs/10-Progress-Log2.md`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live cho thao tác nhập/submit khoảng giá trên `StoreProductsTab`.
- **Trạng thái:** REVIEWING – Awaiting owner review.

---

### TASK: SHOP-05 – Follow Shop (Database, API & Frontend UI)

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Database (`V17__add_store_followers.sql`):** Tạo bảng `store_followers` (`id`, `store_id`, `user_id`, `created_at`) kèm khóa ngoại tới `stores` và `users`, ràng buộc duy nhất `uk_store_followers_store_user (store_id, user_id)` và các index `idx_store_followers_store_id`, `idx_store_followers_user_id`.
  - **Backend (`StoreFollower`, `StoreFollowerRepository`, `StoreFollowService`, `PublicStoreController`, `SecurityConfig`):**
    - Public endpoint: `GET /api/v1/stores/{storeId}/followers/count` trả `StoreFollowerCountResponse { storeId, followerCount }`.
    - `CUSTOMER` endpoints: `GET /api/v1/stores/{storeId}/follow/status`, `POST /api/v1/stores/{storeId}/follow` (idempotent qua `INSERT IGNORE`), `DELETE /api/v1/stores/{storeId}/follow` (safe no-op khi chưa follow), trả `StoreFollowStatusResponse { storeId, following, followerCount }`.
    - Phân quyền & validation: Guest nhận `401`, `SELLER`-only nhận `403`, tự follow Shop của mình (`store.user.id == actorUserId`) trả `409 CANNOT_FOLLOW_OWN_STORE`, Shop không tồn tại/không active/chủ Shop bị khóa trả `404 STORE_NOT_FOUND`.
  - **Backend Integration Test (`StoreFollowIntegrationTest.java`):** Kiểm thử luồng follow/unfollow/status/count, idempotency, phân quyền Guest/Seller/Customer, self-follow và store không khả dụng.
  - **Frontend (`storeApi.js`, `useStore.js`, `StoreDetailPage.jsx`):**
    - Hiển thị chỉ số `Người theo dõi` (`followerCount`) và nút `Theo dõi` / `Đang theo dõi` trên trang Shop.
    - Guest bấm theo dõi sẽ chuyển hướng sang `/login` kèm `state={{ from: location }}`.
    - Seller xem chính Shop của mình hiển thị liên kết `Quản lý cửa hàng` (`/seller/store`) thay cho nút Follow/Chat.
    - Query keys React Query tách theo `storeId` và `userId` (`storeKeys.followerCount`, `storeKeys.followStatus`).
- **File đã tạo / chỉnh sửa:**
  - Tạo mới: `backend/src/main/resources/db/migration/V17__add_store_followers.sql`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/store/entity/StoreFollower.java`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/store/repository/StoreFollowerRepository.java`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/store/dto/StoreFollowerCountResponse.java`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/store/dto/StoreFollowStatusResponse.java`
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/store/service/StoreFollowService.java`
  - Tạo mới: `backend/src/test/java/com/smartshop/modules/store/StoreFollowIntegrationTest.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/store/controller/PublicStoreController.java`
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/security/SecurityConfig.java`
  - Chỉnh sửa: `frontend/src/features/store/api/storeApi.js`
  - Chỉnh sửa: `frontend/src/features/store/hooks/useStore.js`
  - Chỉnh sửa: `frontend/src/features/store/pages/StoreDetailPage.jsx`
  - Cập nhật: `docs/trangchushop/SHOP-MODULE-OVERVIEW.md`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="StoreFollowIntegrationTest,PublicStorefrontIntegrationTest,StoreAndSellerIntegrationTest"`:
    - Tổng: **`Tests run: 31, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `4 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `2.48s`).
  - `git diff --check -- backend frontend`: exit code `0`.
- **Vấn đề còn tồn tại:**
  - Chưa chạy kiểm thử trình duyệt E2E trực tiếp với backend live cho luồng bấm Theo dõi / Bỏ theo dõi và redirect Guest trên `StoreDetailPage`.
- **Trạng thái:** REVIEWING – Awaiting owner review.

---

### TASK: ADMIN-ACCOUNT-01 – Audit Existing User & Security Architecture

- **Ngày thực hiện:** 2026-12-06
- **Phạm vi audit:** Kiểm tra kiến trúc User/Role, Authentication/Authorization/JWT, Database & Foreign Keys (`V1`–`V17`), và Admin Dashboard/Frontend conventions để chuẩn bị triển khai Admin Account Management (chỉ audit, không chỉnh sửa code nghiệp vụ).
- **Những file quan trọng đã kiểm tra:**
  - Backend: `User.java`, `UserStatus.java`, `Role.java`, `UserRole.java`, `UserRoleId.java`, `UserRepository.java`, `RoleRepository.java`, `UserRoleRepository.java`, `UserResponse.java`, `UserService.java`, `AuthService.java`, `SecurityConfig.java`, `CustomUserDetails.java`, `CustomUserDetailsService.java`, `JwtService.java`, `JwtAuthenticationFilter.java`, `GlobalExceptionHandler.java`, cùng các controller `/api/v1/admin/**`.
  - Database: `V1__init_schema.sql` đến `V17__add_store_followers.sql` (tổng cộng 38 khóa ngoại trỏ về `users(id)`).
  - Frontend: `AppRouter.jsx`, `ProtectedRoute.jsx`, `AppShell.jsx`, `navigationConfig.js`, `authContext.jsx`, `tokenStorage.js`, `apiClient.js`, các trang `Admin*Page.jsx` hiện có và `frontend/src/components/ui/`.
- **Những phần đã có và còn thiếu:**
  - **Đã có:** Bảng `users`, `roles` (`CUSTOMER`, `SELLER`, `ADMIN`), `user_roles` (hỗ trợ multi-role), `UserStatus` (`ACTIVE`, `INACTIVE`, `LOCKED`, `PENDING`), `deleted_at`, `BCryptPasswordEncoder`, bảo vệ `/api/v1/admin/**` bằng `hasRole("ADMIN")`, và `JwtAuthenticationFilter` kiểm tra `status` & `deletedAt` từ DB trên từng request (khóa/xóa mềm có hiệu lực ngay).
  - **Còn thiếu:** Query tìm kiếm/lọc phân trang tài khoản cho Admin trong `UserRepository`, `AdminUserService` + `AdminUserController` (`/api/v1/admin/users*`), guard chặn tự khóa/xóa và khóa/xóa Admin cuối cùng, route `/admin/users` và UI quản lý tài khoản trên Frontend.
- **Các rủi ro phát hiện:**
  - Tất cả 38 khóa ngoại trỏ tới `users(id)` đều dùng `ON DELETE RESTRICT` -> không thể và không được xóa vật lý; bắt buộc dùng Soft Delete (`deleted_at` + `status = INACTIVE`).
  - `uk_users_email(email)` là `UNIQUE` toàn bảng (gồm cả bản ghi `deleted_at IS NOT NULL`) và `UserRepository.existsByEmail` chưa lọc `deletedAt` -> cần chốt chính sách giữ nguyên email hay anonymize khi soft-delete.
  - Đổi mật khẩu bởi Admin không tự hủy JWT đang còn hạn (tối đa 1 giờ) do chưa có `tokenVersion` / `passwordChangedAt`.
  - Cần xác nhận đồng bộ trạng thái `stores` / sản phẩm công khai khi khóa hoặc soft-delete tài khoản `SELLER`.
- **Tài liệu đã tạo / cập nhật:**
  - Tạo mới: `docs/admin/ADMIN-ACCOUNT-OVERVIEW.md`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Trạng thái:** AUDIT_COMPLETED – AWAITING OWNER REVIEW.

---

### TASK: ADMIN-ACCOUNT-02 – Backend Core & Security

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Database & Entity (`V18__add_user_token_version.sql`, `User.java`, `CustomUserDetails.java`):** Thêm cột `token_version INT NOT NULL DEFAULT 0` trên bảng `users` và đồng bộ qua `CustomUserDetails`.
  - **JWT Version & Security (`JwtService.java`, `JwtAuthenticationFilter.java`, `AuthService.java`):**
    - Phát hành JWT kèm claim `tokenVersion`, bắt buộc kiểm tra claim này tồn tại và khớp với `user.tokenVersion` trong DB ở `JwtAuthenticationFilter`. Token thiếu claim `tokenVersion` hoặc có `tokenVersion` cũ bị từ chối ngay (`401 UNAUTHORIZED`).
  - **Admin User API (`UserRepository.java`, `AdminUserResponse.java`, `AdminUpdateUserRequest.java`, `AdminResetPasswordRequest.java`, `AdminUserService.java`, `AdminUserController.java`):**
    - `GET /api/v1/admin/users`: phân trang, tìm theo tên/email/ID, lọc theo `role`, `status`, `includeDeleted`, batch load role tránh N+1.
    - `GET /api/v1/admin/users/{userId}`: chi tiết tài khoản (không trả `passwordHash`).
    - `PATCH /api/v1/admin/users/{userId}`: cập nhật `fullName` & `email` (chặn email trùng `409 EMAIL_ALREADY_EXISTS`, không nhận/không sửa `roles`).
    - `PATCH /api/v1/admin/users/{userId}/password`: đặt lại mật khẩu bằng `BCryptPasswordEncoder` và tăng `tokenVersion` vô hiệu hóa JWT cũ ngay lập tức.
    - `PATCH /api/v1/admin/users/{userId}/lock` & `/unlock`: khóa/mở khóa, chặn tự khóa (`409 CANNOT_LOCK_SELF`), chặn khóa Admin active cuối cùng (`409 CANNOT_LOCK_LAST_ADMIN`).
    - `DELETE /api/v1/admin/users/{userId}`: xóa mềm (`deleted_at` + `status = INACTIVE`), ẩn danh email sang `deleted.<userId>.<uuid>@deleted.smartshop.invalid`, tăng `tokenVersion`, chặn tự xóa (`409 CANNOT_DELETE_SELF`) và Admin active cuối cùng (`409 CANNOT_DELETE_LAST_ADMIN`).
  - **Seller Suspension (`PublicReviewQueryService.java`, `CartService.java`, `CheckoutService.java`, `SocialPostService.java`, `VideoService.java`, `VoucherService.java`, `VoucherRepository.java`):** Đồng bộ kiểm tra `store.user.deletedAt IS NULL AND store.user.status = ACTIVE` cùng với các query sẵn có ở `StoreService`, `StoreFollowService`, `ProductRepository`, `StoreRepository` mà không ghi đè trạng thái riêng của `Store`/`Product`.
  - **Integration Test (`AdminUserIntegrationTest.java`):** Kiểm thử phân quyền `ADMIN`/non-`ADMIN`, legacy JWT thiếu `tokenVersion`, tìm kiếm/lọc, cập nhật không đổi role, reset password + vô hiệu hóa JWT cũ, lock/unlock, soft delete + anonymize email + đăng ký lại email cũ, chặn tự khóa/xóa & Admin cuối cùng, và Seller suspension trên Store/Product public.
- **File chính đã tạo / chỉnh sửa:**
  - Tạo mới: `backend/src/main/resources/db/migration/V18__add_user_token_version.sql`, `AdminUserResponse.java`, `AdminUpdateUserRequest.java`, `AdminResetPasswordRequest.java`, `AdminUserService.java`, `AdminUserController.java`, `AdminUserIntegrationTest.java`, `docs/admin/ADMIN-ACCOUNT-IMPLEMENTATION.md`.
  - Chỉnh sửa: `User.java`, `UserRepository.java`, `CustomUserDetails.java`, `JwtService.java`, `JwtAuthenticationFilter.java`, `AuthService.java`, `PublicReviewQueryService.java`, `CartService.java`, `CheckoutService.java`, `SocialPostService.java`, `VideoService.java`, `VoucherService.java`, `VoucherRepository.java`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="AdminUserIntegrationTest,JwtServiceTest,AuthControllerIntegrationTest,UserPasswordIntegrationTest,UserProfileIntegrationTest,PublicStorefrontIntegrationTest"`:
    - **`Tests run: 28, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
- **Trạng thái:** COMPLETED – Awaiting owner review (Frontend sẽ triển khai ở `ADMIN-ACCOUNT-03` / `04`).

---

### TASK: ADMIN-ACCOUNT-02-FIX – JWT Invalidation

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **`AdminUserService.lockUser()`:** Tăng `tokenVersion` trong cùng transaction khi chuyển trạng thái sang `LOCKED` (không tăng lại nếu tài khoản đã ở trạng thái `LOCKED` — giữ tính idempotent). Khi `unlockUser()` mở khóa về `ACTIVE`, giữ nguyên `tokenVersion` nên mọi JWT phát hành trước khi khóa vẫn bị từ chối (`401`), buộc người dùng đăng nhập lại.
  - **`UserService.changePassword()`:** Tăng `tokenVersion` trong cùng transaction sau khi xác thực mật khẩu hiện tại và cập nhật `passwordHash`, khiến JWT cũ bị từ chối ngay ở request kế tiếp (`401`); không tăng `tokenVersion` nếu đổi mật khẩu thất bại.
  - **Integration Tests (`AdminUserIntegrationTest.java`, `UserPasswordIntegrationTest.java`):** Bổ sung kiểm chứng JWT cũ vẫn bị từ chối sau khi lock rồi unlock, idempotency của lock không tăng `tokenVersion` lặp lại, `changePassword()` vô hiệu hóa JWT cũ ngay lập tức, đăng nhập lại bằng mật khẩu mới cấp JWT hoạt động bình thường, và thao tác thất bại không làm tăng `tokenVersion`.
  - **Tài liệu (`docs/admin/ADMIN-ACCOUNT-IMPLEMENTATION.md`):** Cập nhật đầy đủ danh sách các thao tác tăng `tokenVersion` và hành vi `lock`/`unlock`.
- **File đã chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/user/service/AdminUserService.java`
  - `backend/src/main/java/com/smartshop/modules/user/service/UserService.java`
  - `backend/src/test/java/com/smartshop/modules/user/AdminUserIntegrationTest.java`
  - `backend/src/test/java/com/smartshop/modules/user/UserPasswordIntegrationTest.java`
  - `docs/admin/ADMIN-ACCOUNT-IMPLEMENTATION.md`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="AdminUserIntegrationTest,UserPasswordIntegrationTest,JwtServiceTest,AuthControllerIntegrationTest,UserProfileIntegrationTest"`:
    - **`Tests run: 23, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
- **Trạng thái:** COMPLETED – Awaiting owner review.

---

### TASK: ADMIN-ACCOUNT-03 – Admin Account Management Frontend

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **API, Validation & React Query (`frontend/src/features/admin/`):**
    - `adminUserApi.js` kết nối `/api/v1/admin/users*` qua `apiClient` hiện có.
    - `adminUserSchemas.js` với `adminUpdateUserSchema` và `adminResetPasswordSchema` (Zod).
    - `useAdminUsers.js` với `adminUserKeys`, `useAdminUsersQuery` (`keepPreviousData`), `useAdminUserDetailQuery` và các mutation tự invalidate cache `adminUserKeys.all`.
  - **UI Pages & Dialogs (`frontend/src/features/admin/`):**
    - `AdminUsersPage.jsx` tại `/admin/users`: server-side pagination, tìm kiếm debounce theo tên/email/ID, lọc `role`, `status`, `includeDeleted`, nút làm mới, loading/empty/error states, responsive desktop table + mobile cards.
    - `AdminUserDetailDialog.jsx`: xem chi tiết tài khoản (không hiển thị mật khẩu/hash).
    - `AdminUserEditDialog.jsx`: chỉnh sửa họ tên & email, vai trò chỉ đọc (không cho phép sửa Role).
    - `AdminUserPasswordDialog.jsx`: đặt mật khẩu mới + xác nhận mật khẩu + nút hiện/ẩn + bước xác nhận trước khi gửi.
    - `AdminUserConfirmActionDialog.jsx`: xác nhận khóa, mở khóa và xóa mềm (cảnh báo rõ xóa mềm/ẩn danh email; ẩn nút Khóa/Xóa với tài khoản đang đăng nhập).
  - **Routing & Navigation:** Đăng ký `/admin/users` trong `<ProtectedRoute allowedRoles={['ADMIN']} />` tại `AppRouter.jsx` và thêm mục `Tài khoản` vào nhóm `Quản trị` trong `navigationConfig.js`.
- **File tạo mới / chỉnh sửa:**
  - Tạo mới: `adminUserApi.js`, `adminUserSchemas.js`, `useAdminUsers.js`, `AdminUserBadges.jsx`, `AdminUserModalFrame.jsx`, `AdminUserDetailDialog.jsx`, `AdminUserEditDialog.jsx`, `AdminUserPasswordDialog.jsx`, `AdminUserConfirmActionDialog.jsx`, `AdminUsersPage.jsx`.
  - Chỉnh sửa: `AppRouter.jsx`, `navigationConfig.js`, `docs/admin/ADMIN-ACCOUNT-IMPLEMENTATION.md`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (1 warning `only-export-components` ở `AdminUserBadges.jsx` do export helper `formatAdminDateTime`, 4 warnings pre-existing).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công trong `3.02s`).
  - `git diff --check -- frontend`: exit code `0`.
- **Phần chưa kiểm thử tự động:**
  - Chưa chạy kiểm thử trình duyệt E2E tương tác trực tiếp với backend live cho trang `/admin/users` (frontend chưa có unit/E2E test runner trong `package.json`).
- **Trạng thái:** COMPLETED – Awaiting owner review.

---

### TASK: FORGOT-PASSWORD-01 – Audit & Design

- **Ngày thực hiện:** 2026-12-06
- **Phạm vi audit:** Khảo sát Backend (`pom.xml`, `application.properties`, `AuthController`, `AuthService`, `User`, `UserRepository`, `SecurityConfig`, `JwtService`, `JwtAuthenticationFilter`) và Frontend (`AppRouter.jsx`, `LoginPage.jsx`, `authApi.js`, `authSchemas.js`, `AuthLayout.jsx`) để thiết kế tính năng Quên mật khẩu qua Email Reset Link (chỉ audit & thiết kế, không sửa code).
- **Những phần đã có & thiếu:**
  - Đã có `BCryptPasswordEncoder`, `User.tokenVersion` + kiểm tra `tokenVersion`/`status`/`deletedAt` trong `JwtAuthenticationFilter`, chuẩn `application.properties` đọc `.env`, và `AuthLayout` + `react-hook-form` + `zod` ở Frontend.
  - Chưa có `spring-boot-starter-mail` trong `pom.xml`, chưa có `spring.mail.*` / `app.auth.password-reset.*`, chưa có bảng `password_reset_tokens` (`V19`), và chưa có endpoint/trang `/forgot-password`, `/reset-password`.
- **Tài liệu đã tạo / cập nhật:**
  - Tạo mới: `docs/auth/FORGOT-PASSWORD-DESIGN.md`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Trạng thái:** DESIGN_COMPLETED – AWAITING OWNER REVIEW.

---

### TASK: FORGOT-PASSWORD-02 – Backend Core, Database & Email Integration

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Dependency & Config (`pom.xml`, `application.properties`, `test/application.properties`):** Thêm `spring-boot-starter-mail` và cấu hình SMTP + `app.auth.password-reset.*` hoàn toàn qua environment variables.
  - **Migration (`V19__add_password_reset_tokens.sql`):** Tạo bảng `password_reset_tokens` (`id`, `user_id`, `token_hash` `CHAR(64) UNIQUE`, `expires_at`, `used_at`, `created_at`) với FK tới `users(id)` và index `(user_id, created_at)`, `(expires_at)`.
  - **Backend (`PasswordResetProperties`, `PasswordResetToken`, `PasswordResetTokenRepository`, `ForgotPasswordRequest`, `VerifyResetTokenResponse`, `ResetPasswordRequest`, `PasswordResetMailService`, `PasswordResetService`, `AuthController`, `SecurityConfig`):**
    - `POST /api/v1/auth/forgot-password`: tạo token `SecureRandom` 32 bytes (Base64URL), lưu `SHA-256` hash, vô hiệu hóa token cũ chưa dùng, gửi link qua `JavaMailSender`, luôn trả `200 OK` trung tính với email không tồn tại / `LOCKED` / đã xóa mềm, áp dụng cooldown 60s, giới hạn 5 lần/giờ/email và rate limit theo IP (`429 TOO_MANY_REQUESTS`), rollback khi gửi mail thất bại (`503 EMAIL_DELIVERY_FAILED`).
    - `GET /api/v1/auth/reset-password/verify?token=...`: xác minh token hợp lệ, chưa dùng, còn hạn và tài khoản `ACTIVE` (`deletedAt == null`).
    - `POST /api/v1/auth/reset-password`: dùng scalar lookup `findUserIdByTokenHash` + khóa `User` trước `PasswordResetToken FOR UPDATE` (chống deadlock & stale L1 cache), cập nhật mật khẩu bằng `BCryptPasswordEncoder`, tăng `tokenVersion`, đánh dấu token đã dùng trong cùng transaction.
  - **Integration Tests (`PasswordResetIntegrationTest.java`):** Kiểm thử đầy đủ tạo token hash, gửi mail mock, neutral response cho missing/locked/deleted, token hết hạn/đã dùng/sai, mismatch password, tăng `tokenVersion` vô hiệu hóa JWT cũ, vô hiệu hóa token cũ khi cấp mới, cooldown + hourly limit, race condition 2 luồng đồng thời, và rollback khi SMTP lỗi.
- **Tài liệu:** Cập nhật `docs/auth/FORGOT-PASSWORD-DESIGN.md` và append `docs/10-Progress-Log2.md`.
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="PasswordResetIntegrationTest,AuthControllerIntegrationTest,AdminUserIntegrationTest,UserPasswordIntegrationTest"`: **`Tests run: 21, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
- **Trạng thái:** COMPLETED – Awaiting owner review (Frontend sẽ triển khai ở `FORGOT-PASSWORD-03`).

---

### TASK: FORGOT-PASSWORD-02-FIX – Harden IP Rate Limiting

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **`AuthController.resolveClientIp()` & `PasswordResetProperties`:** Mặc định chỉ sử dụng `HttpServletRequest.getRemoteAddr()`, bỏ qua `X-Forwarded-For` để chống giả mạo IP; chỉ đọc `X-Forwarded-For` (duyệt từ phải sang trái bỏ qua các proxy tin cậy) khi `remoteAddr` nằm trong danh sách cấu hình tường minh `app.auth.password-reset.trusted-proxies` (`PASSWORD_RESET_TRUSTED_PROXIES`).
  - **`PasswordResetService`:** Thay `ConcurrentHashMap` không giới hạn bằng `LinkedHashMap` (access-ordered LRU) được bảo vệ bởi `ReentrantLock`, tự động dọn entry hết hạn khi chạm ngưỡng `ipMaxTrackedEntries` (mặc định `10.000`) và loại bỏ entry ít dùng gần nhất nếu vẫn đầy, đồng thời giữ nguyên giới hạn `429 TOO_MANY_REQUESTS`. Ghi chú rõ đây là limiter **per application instance**, không phải distributed rate limiter.
  - **Tests (`PasswordResetIntegrationTest.java`):** Bổ sung kiểm thử chống giả mạo `X-Forwarded-For`, chỉ nhận forwarded IP qua `trustedProxies`, giới hạn kích thước lưu trữ `ipMaxTrackedEntries` và dọn entry hết hạn.
- **File đã chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/auth/config/PasswordResetProperties.java`
  - `backend/src/main/resources/application.properties`
  - `backend/src/main/java/com/smartshop/modules/auth/controller/AuthController.java`
  - `backend/src/main/java/com/smartshop/modules/auth/service/PasswordResetService.java`
  - `backend/src/test/java/com/smartshop/modules/auth/PasswordResetIntegrationTest.java`
  - `docs/auth/FORGOT-PASSWORD-DESIGN.md`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="PasswordResetIntegrationTest,AuthControllerIntegrationTest,AdminUserIntegrationTest,UserPasswordIntegrationTest"`: **`Tests run: 22, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
- **Trạng thái:** COMPLETED – Awaiting owner review.

---

### TASK: FORGOT-PASSWORD-02-FIX-2 – Preserve IP Rate Limits When Bounded Storage Is Full

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **`PasswordResetService.enforceIpRateLimit()`:** Khi `ipRequestHistory` đạt ngưỡng `ipMaxTrackedEntries`, chỉ dọn các entry đã hết hạn; nếu dung lượng vẫn đầy (toàn bộ entry đang còn trong cửa sổ 1 giờ), giữ nguyên toàn bộ lịch sử các IP đang theo dõi và từ chối IP mới chưa được theo dõi bằng `429 TOO_MANY_REQUESTS` thay vì đẩy entry đang hoạt động ra khỏi bộ nhớ.
  - **Tests (`PasswordResetIntegrationTest.java`):** Bổ sung kiểm thử IP mới nhận `429` khi bộ nhớ đầy, IP đang theo dõi vẫn giữ nguyên lịch sử đếm và bị chặn ở lần vượt ngưỡng, dọn entry hết hạn giải phóng chỗ cho IP mới, và kiểm thử đồng thời (concurrent distinct IPs) không vượt quá `ipMaxTrackedEntries`.
- **File đã chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/auth/service/PasswordResetService.java`
  - `backend/src/test/java/com/smartshop/modules/auth/PasswordResetIntegrationTest.java`
  - `docs/auth/FORGOT-PASSWORD-DESIGN.md`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="PasswordResetIntegrationTest,AuthControllerIntegrationTest,AdminUserIntegrationTest,UserPasswordIntegrationTest"`: **`Tests run: 22, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
- **Trạng thái:** COMPLETED – Awaiting owner review.

---

### TASK: FORGOT-PASSWORD-03 – Frontend Forgot & Reset Password

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **API & Validation (`authApi.js`, `authSchemas.js`):** Bổ sung `forgotPassword`, `verifyResetToken`, `resetPassword` qua `apiClient`, cùng `forgotPasswordSchema` và `resetPasswordSchema` (Zod, mật khẩu 8–72 ký tự, không chỉ gồm khoảng trắng, khớp `confirmPassword`).
  - **Pages (`ForgotPasswordPage.jsx`, `ResetPasswordPage.jsx`):**
    - `ForgotPasswordPage`: sử dụng `AuthLayout`, React Hook Form + Zod, `useMutation`, chống double-submit khi đang gửi, hiển thị thông báo trung tính sau HTTP 200 (không tiết lộ email có tồn tại hay không), có link quay lại `/login`.
    - `ResetPasswordPage`: đọc `token` từ URL và xóa khỏi thanh địa chỉ (`navigate(..., { replace: true })`), giữ token trong state cục bộ (không lưu storage/cache, không log/hiển thị), xác minh token qua `GET /auth/reset-password/verify`, xử lý thiếu/hết hạn/sai token, form dùng `PasswordInput` hiện/ẩn mật khẩu, gửi `POST /auth/reset-password` và điều hướng về `/login` khi thành công.
  - **Login & Routing (`LoginPage.jsx`, `AppRouter.jsx`):** Thêm liên kết `"Quên mật khẩu?"` ở nhãn Mật khẩu và đăng ký `/forgot-password`, `/reset-password` dạng public routes (truy cập được cả khi đang đăng nhập).
- **File tạo mới / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/auth/pages/ForgotPasswordPage.jsx`, `frontend/src/features/auth/pages/ResetPasswordPage.jsx`.
  - Chỉnh sửa: `frontend/src/features/auth/api/authApi.js`, `frontend/src/features/auth/schemas/authSchemas.js`, `frontend/src/features/auth/pages/LoginPage.jsx`, `frontend/src/routes/AppRouter.jsx`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
- **Phần chưa kiểm thử tự động / thực tế:**
  - Chưa chạy kiểm thử trình duyệt E2E với Gmail SMTP thật (do chưa cấu hình SMTP credentials thật).
- **Trạng thái:** COMPLETED – Awaiting owner review.

---

### TASK: FIX FORGOT PASSWORD SMTP TIMEOUT – ASYNC EMAIL AFTER COMMIT

- **Ngày thực hiện:** 2026-12-06
- **Nguyên nhân:** SMTP gửi đồng bộ bên trong `@Transactional` và HTTP thread gây vượt quá timeout 15 giây của Axios khi Gmail SMTP phản hồi chậm.
- **Giải pháp:** Tách gửi email bằng `TransactionSynchronizationManager.afterCommit()` + `@Async("mailTaskExecutor")` (`AsyncConfig` với `ThreadPoolTaskExecutor`: `corePoolSize = 2`, `maxPoolSize = 4`, `queueCapacity = 50`, `mail-async-`, `AbortPolicy`, `waitForTasksToCompleteOnShutdown = true`, `awaitTerminationSeconds = 10`, để Spring tự quản lý vòng đời bean).
- **Xử lý lỗi SMTP:** Bắt `MessagingException | MailException` (và `TaskRejectedException`) mà không làm ảnh hưởng HTTP response, và vô hiệu hóa an toàn đúng `tokenId` thất bại trong transaction `PROPAGATION_REQUIRES_NEW` (`markTokenAsUsedByIdIfUnused`), không chạm tới token mới hơn hay user khác.
- **File đã tạo / chỉnh sửa:** `AsyncConfig.java`, `PasswordResetTokenRepository.java`, `PasswordResetMailService.java`, `PasswordResetService.java`, `PasswordResetIntegrationTest.java`, `docs/10-Progress-Log2.md`.
- **Kiểm tra đã thực hiện & kết quả:** `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="PasswordResetIntegrationTest,AuthControllerIntegrationTest,AdminUserIntegrationTest,UserPasswordIntegrationTest,JwtServiceTest"` → `Tests run: 27, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`).
- **Ghi chú:** Chưa kiểm thử gửi Gmail SMTP thật sau thay đổi Async (test dùng `@MockitoBean JavaMailSender`).
- **Trạng thái:** COMPLETED – Awaiting owner review.

---

### TASK: EMAIL-02 – Implement Backend Email Verification

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Migration (`V20__add_email_verification_tokens.sql`):** Tạo bảng `email_verification_tokens` (`id`, `user_id`, `email`, `token_hash` `CHAR(64) UNIQUE`, `expires_at`, `used_at`, `created_at`) với FK tới `users(id)` và index `(user_id, created_at)`, `(expires_at)`. Giữ nguyên `users.email_verified` của các tài khoản cũ (`FALSE`).
  - **Entity, Repository, Config & DTO (`EmailVerificationToken`, `EmailVerificationTokenRepository`, `EmailVerificationProperties`, `ConfirmEmailVerificationRequest`):** Lưu SHA-256 hash của raw token (`SecureRandom` 32 bytes Base64URL), thời hạn 30 phút, cooldown 60 giây, tối đa 5 lần/giờ (đếm toàn bộ lịch sử gửi trong bảng theo `created_at` kể cả token đã bị thay thế).
  - **Services & Async Mail (`EmailVerificationService`, `EmailVerificationMailService`):**
    - Tái sử dụng `AsyncConfig` (`@Async("mailTaskExecutor")`) + `TransactionSynchronizationManager.afterCommit()` để gửi email bất đồng bộ sau khi commit transaction.
    - Khóa `User` (`lockByIdForUpdate`) trước khi kiểm tra rate limit và khóa `EmailVerificationToken FOR UPDATE` (qua scalar `findUserIdByTokenHash`) khi xác nhận, chống concurrency và deadlock.
    - Xác nhận token bắt buộc `token.user_id == currentUser.id` (`403 EMAIL_VERIFICATION_FORBIDDEN` nếu khác user), không đổi email và không tăng `tokenVersion`.
    - Lỗi SMTP sau commit được bắt an toàn và vô hiệu hóa riêng `tokenId` thất bại trong `PROPAGATION_REQUIRES_NEW`.
  - **API & Security (`EmailVerificationController`, `SecurityConfig`):**
    - `POST /api/v1/account/email-verification/request`
    - `POST /api/v1/account/email-verification/confirm`
    - *(Tái sử dụng `GET /api/v1/users/me` cho trường `emailVerified`, không tạo endpoint thừa).*
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="EmailVerificationIntegrationTest,PasswordResetIntegrationTest,AuthControllerIntegrationTest,UserProfileIntegrationTest,UserPasswordIntegrationTest"` (dùng `@MockitoBean JavaMailSender` cho SMTP):
    - **`Tests run: 21, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
- **Giới hạn / Chưa triển khai:**
  - Chưa test gửi email thật qua Gmail SMTP cho luồng xác minh email; chưa triển khai `EMAIL-03` (Đổi email) và Frontend (`EMAIL-04`).
- **Trạng thái:** COMPLETED – Awaiting owner review before EMAIL-03.

---

### TASK: EMAIL-03 – Implement Backend Email Change

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Migration (`V21__add_email_change_requests.sql`):** Tạo bảng `email_change_requests` (`id`, `user_id` FK `users(id)`, `old_email`, `new_email`, `token_hash` `CHAR(64) UNIQUE`, `status` `ENUM('PENDING','COMPLETED','CANCELLED','EXPIRED','FAILED')`, `expires_at`, `used_at`, `cancelled_at`, `created_at`, `updated_at`) với index `(user_id, status, created_at)`, `(new_email, status)`, `(expires_at)`.
  - **Entity, Repository, Config & DTOs:** `EmailChangeStatus`, `EmailChangeRequest`, `EmailChangeRequestRepository`, `EmailChangeProperties`, `CreateEmailChangeRequest`, `ConfirmEmailChangeRequest`, `EmailChangeStatusResponse` (không trả `tokenHash` hoặc raw token).
  - **Xác thực mật khẩu & Token/Rate Limit:** Kiểm tra `passwordHash` local tồn tại trước khi gọi `passwordEncoder.matches()`, token `SecureRandom` 32 bytes (Base64URL), DB chỉ lưu `SHA-256` hash, thời hạn 15 phút, cooldown 60 giây và tối đa 5 lần/giờ (kiểm tra theo cả `user_id` lẫn `new_email` trên lịch sử gửi bền vững), hủy yêu cầu `PENDING` cũ khi tạo mới.
  - **Locking, Race Condition & JWT `tokenVersion` (`EmailChangeService`):**
    - Khóa `User` (`lockByIdForUpdate`) trước khi kiểm tra rate limit & tạo yêu cầu; khi confirm dùng scalar `findUserIdByTokenHash`, kiểm tra chủ sở hữu (`token.user_id == currentUser.id`, `403 EMAIL_CHANGE_FORBIDDEN`), khóa `User` trước rồi khóa `EmailChangeRequest FOR UPDATE` sau (tránh deadlock).
    - Chống 2 tài khoản cùng confirm 1 `newEmail` bằng `existsByEmailAndIdNot` dưới lock + bắt `DataIntegrityViolationException` từ `uk_users_email` (`409 EMAIL_ALREADY_EXISTS`).
    - Confirm thành công: cập nhật `user.email`, đặt `emailVerified = true`, tăng `user.tokenVersion` (vô hiệu hóa JWT cũ ngay lập tức theo Phương án A), đánh dấu `COMPLETED` + `usedAt`, vô hiệu hóa các `EmailVerificationToken` cũ chưa dùng.
  - **Async Email (`EmailChangeMailService`):** Tái sử dụng `mailTaskExecutor` + `TransactionSynchronizationManager.afterCommit()` gửi link xác nhận tới `newEmail`, và gửi cảnh báo bảo mật tới `oldEmail` + thông báo thành công tới `newEmail` sau khi confirm commit (lỗi gửi thông báo được log an toàn, không làm rollback giao dịch đổi email).
  - **API & Security (`EmailChangeController`, `SecurityConfig`):** `GET /api/v1/account/email-change/status`, `POST /api/v1/account/email-change/request`, `POST /api/v1/account/email-change/confirm`, `DELETE /api/v1/account/email-change/request` (tất cả yêu cầu xác thực `CUSTOMER`/`SELLER`/`ADMIN`).
- **Kiểm tra đã thực hiện & kết quả:**
  - `.\backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test -Dtest="EmailChangeIntegrationTest,EmailVerificationIntegrationTest,PasswordResetIntegrationTest,AuthControllerIntegrationTest,UserProfileIntegrationTest,UserPasswordIntegrationTest"` (dùng `@MockitoBean JavaMailSender` cho SMTP):
    - **`Tests run: 24, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
- **Giới hạn / Chưa triển khai:**
  - Chưa test gửi email thật qua Gmail SMTP cho luồng đổi email; chưa triển khai Frontend (`EMAIL-04`).
- **Trạng thái:** COMPLETED – Awaiting owner review before EMAIL-04.

---

### TASK EMAIL-04 – IMPLEMENT FRONTEND EMAIL VERIFICATION & EMAIL CHANGE

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **API & Validation (`authApi.js`, `authSchemas.js`):** Bổ sung `requestEmailVerification`, `confirmEmailVerification`, `getEmailChangeStatus`, `requestEmailChange`, `confirmEmailChange`, `cancelEmailChangeRequest` qua `apiClient`, cùng `createChangeEmailSchema(currentEmail)` (Zod).
  - **AccountPage (`AccountPage.jsx`) & `ChangeEmailDialog.jsx`:**
    - Hiển thị badge `Đã xác minh` / `Chưa xác minh`, nút `Xác minh email` (khi `!emailVerified`), nút `Thay đổi email`.
    - `ChangeEmailDialog`: nhập `newEmail` + `currentPassword` (dùng `PasswordInput`), xử lý đầy đủ errorCode (`LOCAL_PASSWORD_REQUIRED`, `INVALID_CURRENT_PASSWORD`, `EMAIL_UNCHANGED`, `EMAIL_ALREADY_EXISTS`, `EMAIL_CHANGE_COOLDOWN`, `EMAIL_CHANGE_RATE_LIMIT`, `EMAIL_CHANGE_UNAVAILABLE`), không lưu mật khẩu và reset khi đóng.
    - Hiển thị trạng thái `Đang chờ xác minh email mới` từ `GET /api/v1/account/email-change/status`, hỗ trợ `Gửi lại email` (mở lại dialog xác thực mật khẩu theo đúng API backend hiện có) và `Hủy yêu cầu` (có xác nhận trước khi gọi `DELETE /api/v1/account/email-change/request`).
  - **Trang xác nhận & Routing (`VerifyEmailPage.jsx`, `ConfirmEmailChangePage.jsx`, `LoginPage.jsx`, `AppRouter.jsx`):**
    - `/verify-email` và `/confirm-email-change` được bảo vệ bởi `<ProtectedRoute />`.
    - Đọc `token` vào state cục bộ và xóa khỏi URL ngay lập tức (`navigate(..., { replace: true })`), dùng `useRef` chống gọi trùng dưới React StrictMode, không lưu `localStorage`/`sessionStorage` hoặc React Query cache, không log token.
    - `ConfirmEmailChangePage` sau khi confirm thành công gọi `logout()` xóa JWT cũ và điều hướng sang `/login` với `state: { emailChangedSuccess: true }` để `LoginPage` hiển thị thông báo yêu cầu đăng nhập lại bằng email mới; `LoginPage` cũng giữ `location.state.from.search` khi chuyển hướng sau đăng nhập.
- **File tạo mới / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/auth/components/ChangeEmailDialog.jsx`, `frontend/src/features/auth/pages/VerifyEmailPage.jsx`, `frontend/src/features/auth/pages/ConfirmEmailChangePage.jsx`.
  - Chỉnh sửa: `frontend/src/features/auth/api/authApi.js`, `frontend/src/features/auth/schemas/authSchemas.js`, `frontend/src/features/auth/pages/AccountPage.jsx`, `frontend/src/features/auth/pages/LoginPage.jsx`, `frontend/src/routes/AppRouter.jsx`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Kiểm tra đã thực hiện & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` hoàn tất).
- **Phần chưa kiểm thử E2E / Gmail:**
  - Chưa chạy kiểm thử trình duyệt E2E tương tác trực tiếp với backend live và Gmail SMTP thật (`EMAIL-05`).
- **Trạng thái:** COMPLETED – Awaiting owner review before EMAIL-05.


---

### TASK PROFILE-01 – BACKEND & DATABASE NỀN TẢNG HỒ SƠ CÔNG KHAI

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Database Migration (`V22__add_user_social_profile_and_follows.sql`):**
    - Thêm `username VARCHAR(50)` và `bio VARCHAR(500)` vào bảng `users`, backfill `username = CONCAT('user', id)` cho dữ liệu hiện có rồi áp dụng `NOT NULL` + `UNIQUE (uk_users_username)`.
    - Tạo bảng `user_follows` (`id`, `follower_user_id`, `following_user_id`, `created_at`) với unique constraint `uk_user_follows_pair`, foreign key tới `users(id)` và index `idx_user_follows_following`, `idx_user_follows_follower`.
  - **User & Registration (`User.java`, `UserResponse.java`, `UserRepository.java`, `AuthService.java`):**
    - Ánh xạ `username`, `bio` trong `User` entity (có fallback an toàn trong `@PrePersist` nếu tạo user chưa truyền `username`) và cập nhật `AuthService.register` sinh `username` mặc định `user<id>`.
    - Bổ sung `username`, `bio` vào `UserResponse` và thêm `existsByUsername`, `findByIdAndStatusAndDeletedAtIsNull` trong `UserRepository`.
  - **Profile Module (`com.smartshop.modules.profile` + `SecurityConfig.java`):**
    - Tạo `UserFollow`, `UserFollowRepository`, `PublicUserProfileResponse`, `ProfileService`, `ProfileController` (`GET /api/v1/users/{userId:\d+}/profile`).
    - Dùng các truy vấn `COUNT` theo index (`SocialPostRepository.countByAuthorUserIdAndStatusAndDeletedAtIsNull`, `VideoRepository.countByUserId`, `UserFollowRepository.countByFollowingUserId`, `countByFollowerUserId`), không tải toàn bộ danh sách để đếm.
    - Hỗ trợ optional JWT (`@AuthenticationPrincipal CustomUserDetails`) cho guest và user đăng nhập; chỉ trả hồ sơ khi user `ACTIVE` và chưa soft-delete (còn lại trả `404`); không trả PII (`email`, `phone`, `passwordHash`, `tokenVersion`, `emailVerified`).
    - Cập nhật `SecurityConfig` cho phép `GET /api/v1/users/{userId}/profile` `permitAll()`, giữ nguyên bảo vệ cho `/api/v1/users/me*`.
  - **Frontend (`frontend/src/features/profile/`, `AppRouter.jsx`):**
    - Tạo `profileApi.js`, `useProfile.js` (`usePublicProfileQuery`), `ProfileHeader.jsx`, `ProfilePage.jsx` và thêm route công khai `/users/:userId` (hiển thị Avatar, tên hiển thị, `@username`, Bio, thống kê, cùng trạng thái loading, error và 404/tài khoản không khả dụng).
- **File tạo mới / chỉnh sửa:**
  - Tạo mới: `backend/src/main/resources/db/migration/V22__add_user_social_profile_and_follows.sql`, `backend/src/main/java/com/smartshop/modules/profile/entity/UserFollow.java`, `backend/src/main/java/com/smartshop/modules/profile/repository/UserFollowRepository.java`, `backend/src/main/java/com/smartshop/modules/profile/dto/PublicUserProfileResponse.java`, `backend/src/main/java/com/smartshop/modules/profile/service/ProfileService.java`, `backend/src/main/java/com/smartshop/modules/profile/controller/ProfileController.java`, `backend/src/test/java/com/smartshop/modules/profile/PublicProfileIntegrationTest.java`, `frontend/src/features/profile/api/profileApi.js`, `frontend/src/features/profile/hooks/useProfile.js`, `frontend/src/features/profile/components/ProfileHeader.jsx`, `frontend/src/features/profile/pages/ProfilePage.jsx`.
  - Chỉnh sửa: `User.java`, `UserResponse.java`, `UserRepository.java`, `AuthService.java`, `SocialPostRepository.java`, `VideoRepository.java`, `SecurityConfig.java`, `AppRouter.jsx`.
- **Kiểm tra đã thực hiện & kết quả:**
  - `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=PublicProfileIntegrationTest,UserProfileIntegrationTest,AuthControllerIntegrationTest"`: Flyway validate/migrate 22 migrations thành công trên `smartshop_test`; **`Tests run: 12, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0` (`0 errors`, `5 warnings` pre-existing ngoài `profile`).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
- **Trạng thái:** `PROFILE-01 – Implementation Completed – Awaiting Review`.


---

### TASK PROFILE-01-REVIEW-FIX – RÀ SOÁT VÀ HOÀN THIỆN NỀN TẢNG HỒ SƠ CÔNG KHAI

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã rà soát & điều chỉnh:**
  - **1. Thống nhất sinh `username` khi đăng ký (`User.java`, `AuthService.java`):**
    - Thêm `User.generateDefaultUsername()` sinh `user_<10-hex-chars>` (lowercase, không chứa email), dùng chung cho cả `AuthService.register()` và `User.@PrePersist`.
    - Loại bỏ bước `existsByUsername` + `save()` thứ hai sau `saveAndFlush` trong `AuthService.register()`, giúp đăng ký chỉ cần 1 lệnh `INSERT` duy nhất trong khi vẫn đảm bảo `NOT NULL UNIQUE` và giữ nguyên dữ liệu backfill `user<id>` của migration `V22`.
  - **2. Làm rõ ngữ nghĩa `canMessage` (`ProfileController.java`, `ProfileService.java`, `PublicUserProfileResponse.java`):**
    - Đối chiếu `SecurityConfig` (`/api/v1/conversations/**` yêu cầu `CUSTOMER`/`SELLER`/`ADMIN`) và `ChatService.resolveAndValidateIdentities` (cấm tự nhắn tin với chính mình).
    - Điều chỉnh `canMessage = viewerUserId != null && viewerHasChatRole && !isOwnProfile`: phản ánh chính xác việc người xem hiện tại đã đăng nhập với role hợp lệ để mở hội thoại 1-1 `USER <-> USER` hay chưa (`false` với Guest và khi xem trang của chính mình; Frontend vẫn có thể dựa vào `!isOwnProfile` để hiển thị nút Nhắn tin và mời Guest đăng nhập khi bấm).
  - **3. Bổ sung kiểm thử (`PublicProfileIntegrationTest.java`):**
    - Test JWT sai định dạng hoặc JWT bị thu hồi (`tokenVersion` cũ) không chặn truy cập công khai `GET /api/v1/users/{userId}/profile` (`200 OK`, trả về như Guest).
    - Test `POST /api/v1/auth/register` sinh `username` mặc định `^user_[a-f0-9]{10}$`, duy nhất và không lộ email.
- **File chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/user/entity/User.java`
  - `backend/src/main/java/com/smartshop/modules/auth/service/AuthService.java`
  - `backend/src/main/java/com/smartshop/modules/profile/dto/PublicUserProfileResponse.java`
  - `backend/src/main/java/com/smartshop/modules/profile/service/ProfileService.java`
  - `backend/src/main/java/com/smartshop/modules/profile/controller/ProfileController.java`
  - `backend/src/test/java/com/smartshop/modules/profile/PublicProfileIntegrationTest.java`
  - `docs/10-Progress-Log2.md` (append)
- **Kiểm tra hồi quy đã chạy & kết quả:**
  - `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=PublicProfileIntegrationTest,UserProfileIntegrationTest,AuthControllerIntegrationTest"`: **`Tests run: 14, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0` (`0 errors`, `5 warnings` pre-existing ngoài `profile`).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
- **Trạng thái:** `PROFILE-01-REVIEW-FIX – Completed – Awaiting Review`.


---

### TASK PROFILE-02 – IMPLEMENT EDIT SOCIAL PROFILE

- **Ngày thực hiện:** 2026-12-06
- **Nội dung đã triển khai:**
  - **Backend (`PUT /api/v1/users/me` mở rộng, tương thích ngược `AccountPage`):**
    - Mở rộng `UpdateProfileRequest` thêm optional `username`, `bio` (`@Size(max = 500)`).
    - Thêm `existsByUsernameAndIdNot(String username, Long id)` vào `UserRepository`.
    - `UserService.updateProfile`:
      - `fullName` bắt buộc, trim, tối đa 150 ký tự.
      - Nếu `username != null`: trim + lowercase (`Locale.ROOT`), không rỗng, khớp `^[a-z0-9._]{3,30}$` (`INVALID_USERNAME`), kiểm tra trùng trừ chính mình (`USERNAME_ALREADY_TAKEN`, `409 Conflict`), bắt `DataIntegrityViolationException` từ `uk_users_username` trả `USERNAME_ALREADY_TAKEN` (không nhầm sang lỗi trùng email).
      - Nếu `bio != null`: trim, chuỗi rỗng chuẩn hóa thành `null`, tối đa 500 ký tự (`INVALID_BIO`).
      - Giữ nguyên `phone` khi gọi từ Social Profile (không truyền `phone`) và vẫn cho phép `AccountPage` cập nhật/xóa `phone` như cũ; không thay đổi `email`, `passwordHash`, `tokenVersion`, `emailVerified`, `roles`.
    - Tái sử dụng `POST /api/v1/media/upload` (`USER_AVATAR`) và `PUT /api/v1/users/me/avatar` (`UserService.updateAvatar`), không tạo API upload mới.
  - **Frontend (`frontend/src/features/profile/`):**
    - Tạo `profileSchemas.js` (Zod schema cho `fullName`, `username`, `bio` khớp quy tắc Backend) và `EditProfileDialog.jsx` (React Hook Form + Zod, hiển thị lỗi từng trường, xử lý `USERNAME_ALREADY_TAKEN`, disable chống gửi trùng, hủy/đóng không lưu thay đổi chưa submit, tích hợp đổi avatar qua `validateMediaFile(..., 'USER_AVATAR')` + `AvatarCropDialog`).
    - Bổ sung `useUpdateSocialProfileMutation` trong `useProfile.js` cập nhật trực tiếp cache `profileKeys.detail(userId)`, invalidate query và đồng bộ `useAuth().updateCurrentUser(...)` không cần F5.
    - Cập nhật `ProfileHeader.jsx` và `ProfilePage.jsx` chỉ hiển thị nút `Chỉnh sửa hồ sơ` và chỉ cho phép mở `EditProfileDialog` khi `profile.isOwnProfile === true`.
- **File tạo mới / chỉnh sửa:**
  - Tạo mới: `backend/src/test/java/com/smartshop/modules/profile/SocialProfileEditIntegrationTest.java`, `frontend/src/features/profile/schemas/profileSchemas.js`, `frontend/src/features/profile/components/EditProfileDialog.jsx`.
  - Chỉnh sửa: `UserRepository.java`, `UpdateProfileRequest.java`, `UserService.java`, `useProfile.js`, `ProfileHeader.jsx`, `ProfilePage.jsx`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Kiểm tra đã thực hiện & kết quả:**
  - `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=SocialProfileEditIntegrationTest,PublicProfileIntegrationTest,UserProfileIntegrationTest,AuthControllerIntegrationTest"`: **`Tests run: 19, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0` (`0 errors`, `6 warnings` pre-existing / React Compiler `watch()` warning ở `EditProfileDialog.jsx`).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
- **Trạng thái:** `PROFILE-02 – Implementation Completed – Awaiting Review`.


---

### TASK PROFILE-02 – REVIEW FIX

- **Ngày thực hiện:** 2026-12-07
- **Nội dung đã sửa:**
  - **1. Thu hẹp xử lý `DataIntegrityViolationException` (`UserService.java`):**
    - Thay vì bắt mọi `DataIntegrityViolationException` thành `USERNAME_ALREADY_TAKEN`, bổ sung `UserService.isUsernameUniqueConstraintViolation(Throwable)` duyệt chuỗi cause: kiểm tra `org.hibernate.exception.ConstraintViolationException.getConstraintName()` chứa `uk_users_username` hoặc `SQLException` mã `1062` có thông điệp chứa `uk_users_username`.
    - Các lỗi constraint/integrity khác được ném lại nguyên bản cho cơ chế xử lý lỗi chung và rollback transaction an toàn.
  - **2. Phân biệt `bio` bị bỏ qua và `"bio": null` (`UpdateProfileRequest.java`, `UserService.java`):**
    - Thêm cờ `@JsonIgnore private boolean bioPresent;` và `setBio(String bio)` đặt `bioPresent = true` (bỏ `@AllArgsConstructor` để Jackson 3 dùng `@NoArgsConstructor` + setter).
    - Khi không gửi `bio` (`bioPresent == false`): giữ nguyên `bio` hiện tại; khi gửi `"bio": null` hoặc `""` / `"   "` (`bioPresent == true`): chuẩn hóa và lưu `NULL`; khi có nội dung: trim và lưu (tối đa 500 ký tự). Giữ nguyên tương thích ngược với `AccountPage` (`{ fullName, phone }`) và bảo toàn `phone` khi gọi từ Social Profile.
  - **3. Bổ sung kiểm thử (`SocialProfileEditIntegrationTest.java`):**
    - Bổ sung test `"bio": null` xóa Bio, bỏ qua `bio` giữ nguyên Bio, `""` xóa Bio, và kiểm tra `isUsernameUniqueConstraintViolation` chỉ khớp `uk_users_username` (không nhận nhầm `uk_users_email` hay lỗi integrity khác).
  - **4. Frontend warning (`EditProfileDialog.jsx`):**
    - Thay `watch('bio')` bằng `useWatch({ control, name: 'bio', defaultValue: '' })` đặt trước lệnh `return null`, loại bỏ hoàn toàn warning `react(incompatible-library)`.
- **Kiểm tra đã chạy & kết quả:**
  - `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=SocialProfileEditIntegrationTest,PublicProfileIntegrationTest,UserProfileIntegrationTest,AuthControllerIntegrationTest"`: **`Tests run: 20, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0` (`0 errors`, `6 warnings` — không còn `react(incompatible-library)` ở `EditProfileDialog.jsx`; còn 1 warning `react(set-state-in-effect)` ở `EditProfileDialog.jsx` khi reset state trong `useEffect` theo `open` và 5 warnings pre-existing ở các file khác).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
- **Trạng thái:** `PROFILE-02-REVIEW-FIX – Completed – Awaiting Review`.


---

### TASK PROFILE-02 – FINAL FRONTEND REVIEW FIX

- **Ngày thực hiện:** 2026-12-07
- **File chỉnh sửa:** `frontend/src/features/profile/components/EditProfileDialog.jsx`, `docs/10-Progress-Log2.md` (append).
- **Nội dung đã sửa:**
  - Tách `EditProfileDialog` thành wrapper kiểm tra điều kiện mở (`open && profile?.isOwnProfile`) và `EditProfileDialogBody` (`key={profile.id}`), khởi tạo giá trị form qua `defaultValues` khi mount phiên chỉnh sửa mới.
  - Loại bỏ `useEffect` gọi `reset()` và `setState` khi `updateMutation.isPending`, `cropFile` hoặc object `profile` thay đổi sau refetch, đảm bảo dữ liệu người dùng đang nhập không bị ghi đè.
  - Dùng `isPendingRef`, `hasCropFileRef`, `onCloseRef` trong `useEffect` chỉ quản lý `document.body.style.overflow` và phím `Escape` khi dialog mở.
- **Kiểm tra đã chạy & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (toàn bộ là warning pre-existing ngoài `profile`; `EditProfileDialog.jsx` không còn warning nào).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
- **Trạng thái:** `PROFILE-02-FINAL-FRONTEND-FIX – Completed – Awaiting Review`.


---

### TASK PROFILE-03 – IMPLEMENT PROFILE POSTS TAB

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Triển khai tab **Bài đăng** trên trang cá nhân `/users/:userId`, hiển thị bài viết công khai (`PUBLISHED`) của đúng người dùng đó từ Social Feed mà không tạo API, bảng dữ liệu hay logic nghiệp vụ trùng lặp.
- **File tạo mới / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/profile/components/ProfilePostsTab.jsx`
  - Chỉnh sửa: `frontend/src/features/profile/pages/ProfilePage.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Tái sử dụng API và Social Feed:**
  - Dùng `useSocialFeedInfiniteQuery({ sort: 'LATEST', size: 10, authorUserId })` gọi `GET /api/v1/social/feed?authorUserId={userId}&sort=LATEST&page={page}&size=10` (chỉ trả bài `PUBLISHED`, loại `HIDDEN`/`DELETED`, không dùng `/api/v1/social/posts/me`).
  - Tái sử dụng `socialKeys.feed()` cache, `flattenSocialFeedPages()`, `SocialPostCard`, `SocialFeedSkeleton`, `SocialEmptyState`, `SocialReportDialog`, `SocialDeletePostDialog`, `GuestLoginPromptDialog` và các mutation `useToggleSocialReactionMutation`, `useShareSocialPostMutation`, `useDeleteSocialPostMutation`.
- **Xử lý Loading, Empty, Error, Pagination:**
  - Loading: `SocialFeedSkeleton`.
  - Empty: `SocialEmptyState` với thông điệp `"Người dùng chưa có bài đăng công khai nào."` (hiển thị nút `"Đăng bài viết"` nếu `profile?.isOwnProfile`).
  - Error: `Alert` lỗi kèm nút `Thử lại` gọi `feedQuery.refetch()`, không làm sập phần header trang cá nhân.
  - Pagination: Nút `"Xem thêm bài viết"` khi `feedQuery.hasNextPage`, chống gọi trùng khi `feedQuery.isFetchingNextPage`.
- **Xử lý Reaction / Share / Report / Delete:**
  - Guest thực hiện hành động cần đăng nhập mở `GuestLoginPromptDialog`.
  - User đã đăng nhập react, share, report, hoặc chủ bài xóa bài đều dùng trực tiếp mutation từ `useSocialFeed.js`; sau khi xóa bài thành công còn invalidate thêm `profileKeys.detail(authorUserId)` để cập nhật `postCount` không cần F5.
  - Tích hợp 2 tab (`Bài đăng` và placeholder `Video ngắn`) vào `ProfilePage.jsx`.
- **Kiểm tra đã chạy:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (pre-existing ngoài `profile`).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
  - Chưa chạy browser test trực quan trên trình duyệt live.
- **Hạn chế còn lại:** Tab `Video ngắn` đang ở trạng thái placeholder (thuộc `PROFILE-04`); điều hướng tác giả toàn hệ thống thuộc `PROFILE-07`.
- **Trạng thái:** `PROFILE-03 – Completed – Awaiting Review`.


---

### TASK PROFILE-04 – IMPLEMENT PROFILE VIDEOS TAB

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Triển khai tab **Video ngắn** trên trang cá nhân `/users/:userId`, hiển thị danh sách video công khai của đúng người dùng đó từ module Video Reels và mở `/videos/:videoId` khi nhấn vào video.
- **Backend API mới (`VideoController.java`, `VideoService.java`):**
  - Thêm endpoint `GET /api/v1/users/{userId:\d+}/videos?page=0&size=12` trả `ApiResponse<Page<VideoResponse>>`.
  - Mở rộng `VideoService.getPublicUserVideos(userId, viewerUserId, page, size)` kiểm tra target user tồn tại, `status == ACTIVE` và `deletedAt == null` (nếu không trả `404`), validate `page >= 0` (`INVALID_PAGE`), giới hạn `size` qua `resolveBoundedSize` (`INVALID_PAGE_SIZE`), tái sử dụng `VideoRepository.findByUserIdOrderByCreatedAtDescIdDesc()` và `hydrateVideos()` để dựng `VideoResponse` kèm `likedByMe` theo optional JWT.
- **Security (`SecurityConfig.java`):**
  - Đặt `.requestMatchers(HttpMethod.GET, "/api/v1/users/me/videos").hasAnyRole("CUSTOMER", "SELLER")` **trước** `.requestMatchers(HttpMethod.GET, "/api/v1/users/{userId}/profile", "/api/v1/users/{userId}/videos").permitAll()` để đảm bảo `/users/me/videos` vẫn được bảo vệ chặt chẽ.
- **Frontend API & Hooks (`videoApi.js`, `useVideos.js`):**
  - Thêm `videoApi.getUserVideos(userId, { page, size })`.
  - Thêm `videoKeys.userVideosGroup(userId)`, `videoKeys.userVideos(userId, size)` và `usePublicUserVideosInfiniteQuery(userId, { size: 12 })` (bắt đầu từ `page = 0`, dừng khi `last === true`, không dùng chung key với `myVideos` hoặc `feed`).
  - Mở rộng `useDeleteVideoMutation()` invalidate thêm `['profile', 'detail']` bên cạnh `videoKeys.all` để cập nhật cả danh sách video lẫn `profile.videoCount` không cần F5.
- **`ProfileVideosTab.jsx` & `ProfilePage.jsx`:**
  - Tạo `ProfileVideosTab.jsx` hiển thị lưới responsive (2 cột Mobile, 3 cột Desktop), thumbnail `aspect-[9/12]` dùng `muted`, `playsInline`, `preload="metadata"` (không autoplay), overlay Play + `likeCount` + `commentCount` + `formatRelativeTime` + caption, click mở `/videos/:videoId`.
  - Hỗ trợ Loading skeleton grid, Empty state (`"Người dùng chưa đăng video ngắn nào."` + CTA `Đăng video` chỉ cho `isOwnProfile`), Error alert với nút `Thử lại`, và nút `Xem thêm video` chống gọi trùng.
  - Thay placeholder trong `ProfilePage.jsx` bằng `<ProfileVideosTab key={profile.id} userId={profile.id} profile={profile} />`.
- **Kiểm tra đã chạy & kết quả:**
  - `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=PublicUserVideosIntegrationTest,VideoShoppingIntegrationTest,PublicProfileIntegrationTest,SocialProfileEditIntegrationTest,UserProfileIntegrationTest"`: **`Tests run: 20, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (pre-existing ngoài `profile`/`video`).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
  - Chưa chạy browser test trực quan trên trình duyệt live.
- **Hạn chế còn lại:** Chưa có nút Follow/Nhắn tin (`PROFILE-05`), danh sách Followers/Following (`PROFILE-06`), điều hướng tác giả toàn hệ thống (`PROFILE-07`).
- **Trạng thái:** `PROFILE-04 – Completed – Awaiting Review`.


---

### TASK PROFILE-05 – FOLLOW / UNFOLLOW USER + MESSAGE

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Triển khai chức năng Follow / Unfollow người dùng (`POST`/`DELETE /api/v1/users/{userId}/follow`) và nút **Nhắn tin** (`USER <-> USER`) trên trang cá nhân `/users/:userId`.
- **Backend API & DTO (`ProfileController.java`, `ProfileService.java`, `UserFollowRepository.java`, `UserFollowStatusResponse.java`, `SecurityConfig.java`):**
  - Tạo `UserFollowStatusResponse` (`targetUserId`, `followingByMe`, `followerCount`).
  - Thêm `insertIgnore(...)` (`INSERT IGNORE INTO user_follows ...`) và `deleteByFollowerUserIdAndFollowingUserId(...)` trong `UserFollowRepository` (tái sử dụng entity `UserFollow` và bảng `user_follows` từ `V22`).
  - `ProfileService.followUser` & `unfollowUser`: lấy `actorUserId` từ JWT, kiểm tra cả actor và target đều `ACTIVE` và chưa soft-delete (target không hợp lệ trả `404`), chặn tự follow/unfollow chính mình (`409 CANNOT_FOLLOW_SELF`), đảm bảo idempotent và xử lý an toàn concurrent follow qua `INSERT IGNORE`, tính `followerCount` từ DB sau thao tác.
  - `SecurityConfig`: yêu cầu role `CUSTOMER`, `SELLER`, `ADMIN` cho `POST` và `DELETE` `/api/v1/users/{userId}/follow`, giữ nguyên các route `/users/me*`, `/users/{userId}/profile`, `/users/{userId}/videos`.
- **Frontend (`profileApi.js`, `useProfile.js`, `ProfileHeader.jsx`, `ProfilePage.jsx`):**
  - Thêm `profileApi.followUser`, `profileApi.unfollowUser` và `useFollowUserMutation(userId)`, `useUnfollowUserMutation(userId)` cập nhật `profileKeys.detail(userId)` theo `followingByMe` và `followerCount` từ backend (không tự cộng/trừ tay, giữ nguyên các field khác).
  - `ProfileHeader.jsx`:
    - Hồ sơ chính mình: giữ nguyên nút `Chỉnh sửa hồ sơ`, không hiện Follow/Nhắn tin.
    - Hồ sơ người khác: hiện nút `Theo dõi` / `Đang theo dõi` (disable + spinner khi pending, cố định `min-w-[132px]` tránh nhảy layout) và nút `Nhắn tin` (hiển thị với Guest hoặc khi `profile.canMessage === true`).
  - Guest UI: bấm `Theo dõi` hoặc `Nhắn tin` mở `GuestLoginPromptDialog` (điều hướng về `/login` kèm `state.from` để quay lại trang cá nhân sau đăng nhập), không gọi API 401.
  - Nút `Nhắn tin` (khi đã đăng nhập & `canMessage === true`): gọi `useOpenConversationMutation()` với `{ senderIdentityType: 'USER', targetIdentityType: 'USER', targetId: profile.id }` và điều hướng sang `/messages?conversationId=${conversationId}` kèm `state: { initialConversation }`.
- **Kiểm tra đã chạy & kết quả:**
  - `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=UserFollowIntegrationTest,PublicProfileIntegrationTest,SocialProfileEditIntegrationTest,PublicUserVideosIntegrationTest,ChatIntegrationTest"`: **`Tests run: 23, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (pre-existing ngoài `profile`).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
  - Chưa chạy browser test trực quan trên trình duyệt live.
- **Hạn chế còn lại:** Chưa triển khai danh sách Followers / Following (`PROFILE-06`), điều hướng tác giả toàn hệ thống (`PROFILE-07`).
- **Trạng thái:** `PROFILE-05 – Completed – Awaiting Review`.


---

### TASK PROFILE-06 – IMPLEMENT FOLLOWERS / FOLLOWING LIST

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu đã hoàn thành:** Triển khai đầy đủ API công khai và giao diện modal danh sách **Người theo dõi (Followers)** và **Đang theo dõi (Following)** có phân trang, hỗ trợ Follow/Unfollow trực tiếp, Guest prompt và điều hướng tới `/users/{id}`.
- **File tạo mới:**
  - `backend/src/main/java/com/smartshop/modules/profile/dto/UserFollowListItemResponse.java`
  - `backend/src/test/java/com/smartshop/modules/profile/UserFollowListIntegrationTest.java`
  - `frontend/src/features/profile/components/FollowListDialog.jsx`
- **File chỉnh sửa:**
  - `backend/src/main/java/com/smartshop/modules/profile/repository/UserFollowRepository.java`
  - `backend/src/main/java/com/smartshop/modules/profile/service/ProfileService.java`
  - `backend/src/main/java/com/smartshop/modules/profile/controller/ProfileController.java`
  - `backend/src/main/java/com/smartshop/security/SecurityConfig.java`
  - `frontend/src/features/profile/api/profileApi.js`
  - `frontend/src/features/profile/hooks/useProfile.js`
  - `frontend/src/features/profile/components/ProfileHeader.jsx`
  - `frontend/src/features/profile/pages/ProfilePage.jsx`
  - `docs/10-Progress-Log2.md` (append)
- **API mới & DTO:**
  - `GET /api/v1/users/{userId:\d+}/followers?page=0&size=20` (`permitAll()`, optional JWT)
  - `GET /api/v1/users/{userId:\d+}/following?page=0&size=20` (`permitAll()`, optional JWT)
  - Trả về `ApiResponse<Page<UserFollowListItemResponse>>` gồm: `id`, `fullName`, `username`, `avatarUrl`, `followingByMe`, `isOwnProfile` (không trả `email`, `phone` hay thông tin bảo mật).
- **Phân trang & tối ưu query / tính `followingByMe`:**
  - Phân trang trực tiếp tại DB (`findActiveFollowers`, `findActiveFollowing`) bằng JPQL `JOIN` với `users` lọc `u.status = ACTIVE AND u.deletedAt IS NULL`, sắp xếp `uf.createdAt DESC, uf.id DESC`, `page >= 0`, `size` mặc định 20 và tối đa 50.
  - Tính `followingByMe` cho toàn bộ trang hiện tại bằng **1 truy vấn batch duy nhất** `findFollowingUserIdsIn(viewerUserId, targetIds)` (tránh N+1 query); Guest nhận `followingByMe = false`; item là chính mình nhận `isOwnProfile = true, followingByMe = false`.
- **Tích hợp `FollowListDialog`:**
  - `ProfileHeader` biến 2 chỉ số `Người theo dõi` và `Đang theo dõi` thành nút bấm mở `FollowListDialog` tương ứng trên `ProfilePage`.
  - `FollowListDialog` có skeleton loading, empty state, error + nút `Thử lại`, vùng cuộn riêng, nút `Xem thêm`, khóa scroll nền & đóng bằng `Escape`; tái sử dụng `useFollowUserMutation` / `useUnfollowUserMutation` và đồng bộ cache cả list lẫn `profileKeys.detail(...)`; Guest bấm Follow mở `GuestLoginPromptDialog`.
- **Kết quả kiểm tra:**
  - Backend: `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=UserFollowListIntegrationTest,UserFollowIntegrationTest,PublicProfileIntegrationTest,SocialProfileEditIntegrationTest,PublicUserVideosIntegrationTest,ChatIntegrationTest"` → **`Tests run: 25, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - Frontend:
    - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (pre-existing ngoài `profile`).
    - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
  - Browser test trực quan trên trình duyệt live: chưa chạy.
- **Vấn đề còn tồn tại:** Chưa triển khai điều hướng hồ sơ toàn hệ thống (`PROFILE-07`) và hoàn thiện UI/UX tổng thể (`PROFILE-08`).
- **Trạng thái:** `PROFILE-06 – Completed – Awaiting Review`.


---

### TASK PROFILE-07 – UNIFY SOCIAL PROFILE NAVIGATION ACROSS SMARTSHOP

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Chuẩn hóa điều hướng tới Social Profile (`/users/{userId}`) cho mọi thực thể `USER` trên toàn hệ thống, giữ nguyên `/stores/{storeId}` cho `STORE`.
- **File chỉnh sửa:**
  - `frontend/src/features/social/components/SocialPostHeader.jsx`
  - `frontend/src/features/social/components/SocialPostCard.jsx`
  - `frontend/src/features/social/pages/SocialFeedPage.jsx`
  - `frontend/src/features/profile/components/ProfilePostsTab.jsx`
  - `frontend/src/features/social/components/SocialCommentNode.jsx`
  - `frontend/src/features/video/components/VideoPlayerStage.jsx`
  - `frontend/src/features/video/components/VideoCommentItem.jsx`
  - `frontend/src/features/chat/utils/participantDisplay.js`
  - `frontend/src/features/chat/components/ChatThread.jsx`
  - `frontend/src/features/auth/pages/AccountPage.jsx`
  - `docs/10-Progress-Log2.md` (append)
- **Hành vi điều hướng đã triển khai:**
  - **Social Feed (`SocialPostHeader.jsx`, `SocialPostCard.jsx`, `SocialFeedPage.jsx`, `ProfilePostsTab.jsx`):** Avatar và tên tác giả chuyển thành `<Link to="/users/{author.id}">` (không còn lọc tại chỗ khi click tác giả; vẫn giữ khả năng đọc `?authorUserId=` trên `SocialFeedPage` nếu truy cập trực tiếp).
  - **Social Comments (`SocialCommentNode.jsx`):** Avatar và tên người bình luận (cả bình luận gốc lẫn reply lồng nhau) bọc `<Link to="/users/{comment.author.id}">` khi có `author.id` hợp lệ.
  - **Video Reels (`VideoPlayerStage.jsx`):** Avatar và tên `video.publisher` bọc `<Link to="/users/{video.publisher.id}">` kèm `e.stopPropagation()` để không kích hoạt play/pause hay double-tap trên video surface.
  - **Video Comments (`VideoCommentItem.jsx`):** Cập nhật `CommentRow` bọc avatar và tên `comment.author` bằng `<Link to="/users/{comment.author.id}">` cho cả bình luận gốc và replies.
  - **Chat (`participantDisplay.js`, `ChatThread.jsx`):** Bổ sung `counterpartyUserId` từ `counterparty.userId` (khi `identityType === 'USER'`) hoặc `conversation.customerId` (khi legacy store-side view). Trong `ChatThread.jsx`, nếu đối phương là `STORE` giữ nguyên link `/stores/{storeId}`; nếu là `USER` (và có `counterpartyUserId` hợp lệ) bọc avatar & tên bằng `<Link to="/users/{counterpartyUserId}">`.
  - **AccountPage (`AccountPage.jsx`):** Thêm liên kết `"Xem trang cá nhân"` trỏ tới `/users/{user.id}` trong card thông tin tài khoản khi `user?.id` hợp lệ.
- **Kiểm tra đã chạy & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (pre-existing ngoài các file đã sửa).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
  - Browser test runtime trực quan trên trình duyệt live: chưa chạy.
- **Vấn đề còn tồn tại:** Chưa kiểm thử runtime trên trình duyệt live; hoàn thiện UI/UX & kiểm thử tổng thể thuộc `PROFILE-08`.
- **Trạng thái:** `PROFILE-07 – Completed – Awaiting Review`.


---

### TASK PROFILE-08.1 – SOCIAL PROFILE UI/UX VISUAL POLISH

- **Ngày thực hiện:** 2026-12-07
- **File chỉnh sửa:**
  - `frontend/src/features/profile/components/ProfileHeader.jsx`
  - `frontend/src/features/profile/pages/ProfilePage.jsx`
  - `frontend/src/features/profile/components/ProfileVideosTab.jsx`
  - `frontend/src/features/profile/components/FollowListDialog.jsx`
  - `frontend/src/features/profile/components/EditProfileDialog.jsx`
  - `docs/10-Progress-Log2.md` (append)
- **Những cải tiến UI/UX:**
  - **ProfileHeader:** Tinh chỉnh viền avatar (`border-2 border-white ring-2 ring-blue-100`), chiều cao nút `h-9` đồng bộ cho nút Chỉnh sửa / Theo dõi / Nhắn tin, thêm `break-words` cho bio và thông báo lỗi chống tràn ngang trên mobile `375px`, thu gọn spacing 4 chỉ số thống kê (`text-[10.5px] sm:text-xs`) để không rớt/mất chữ trên màn hình nhỏ.
  - **ProfilePage Tabs:** Nâng cấp thanh 2 tab (`Bài đăng` / `Video ngắn`) vào khung `rounded-2xl border border-slate-200/80 bg-white shadow-xs` với nền active nhẹ `bg-blue-50/40`, badge đếm nổi bật khi active (`bg-blue-100/80 text-blue-700`) và focus-visible ring.
  - **ProfileVideosTab:** Tinh chỉnh khoảng cách lưới `gap-2.5 sm:gap-3.5`, `min-w-0` + `break-words` trên caption để không phá vỡ card 2 cột trên mobile.
  - **FollowListDialog & EditProfileDialog:** Bổ sung `focus-visible:ring-2 focus-visible:ring-blue-500` cho nút đóng và tinh chỉnh `min-w-[100px] sm:min-w-[108px]` cho nút Follow trong danh sách để tên/username thoáng hơn trên `375px`.
- **Responsive & Browser:** Đã rà soát cấu trúc Tailwind responsive cho các breakpoint Mobile (`375px–430px`), Tablet (`768px`) và Desktop (`1024px–1440px`); chưa chạy kiểm thử trình duyệt live.
- **Kiểm tra đã chạy & kết quả:**
  - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (pre-existing ngoài `profile`).
  - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
- **Trạng thái:** `PROFILE-08.1 – Completed – Awaiting Review`.


---

### TASK VIDEO-PERF-01 – OPTIMIZE VIDEO PRELOADING & FIX MOBILE VIDEO PLAYER

- **Ngày thực hiện:** 2026-12-07
- **File chỉnh sửa & tạo mới:**
  - `frontend/src/features/video/hooks/useMobileCommentsBackHandler.js` (mới)
  - `frontend/src/features/video/components/VideoPlayerStage.jsx`
  - `frontend/src/features/video/pages/VideoFeedPage.jsx`
  - `frontend/src/features/video/pages/VideoDetailPage.jsx`
  - `docs/10-Progress-Log2.md` (append)
- **Nguyên nhân gốc & giải pháp từng hạng mục:**
  - **VIDEO-PERF-01A (Preloading):** Trước đây `VideoFeedPage.jsx` đặt `preload="auto"` cho cả video kế tiếp (`activeIndex + 1`). Đã chuẩn hóa: video đang active dùng `preload="auto"`, các video liền kề trước/sau (`Math.abs(index - safeActiveIndex) === 1`) dùng `preload="metadata"`, và các video ngoài phạm vi `±1` không render thẻ `<video>`. Video không active bị ép `pause()`, `muted = true` và reset `currentTime = 0`.
  - **VIDEO-PERF-01B (Fullscreen & xoay màn hình Mobile):**
    - Nguyên nhân 1: `VideoPlayerStage.jsx` tự gọi `window.screen.orientation.lock('landscape')` cho video ngang khi vào fullscreen, gây ép xoay màn hình ngoài ý muốn và dễ kẹt/kích hoạt lại `IntersectionObserver` trên mobile. Đã gỡ bỏ hoàn toàn `screen.orientation.lock` mặc định.
    - Nguyên nhân 2: Chưa lắng nghe `webkitbeginfullscreen` / `webkitendfullscreen` trên thẻ `<video>` cho iOS Safari khi dùng `webkitEnterFullscreen()`, và chưa có cleanup `pause()` / `muted = true` khi component unmount. Đã bổ sung listener `webkitbeginfullscreen` / `webkitendfullscreen`, tự động khôi phục phát video nếu hợp lệ sau khi thoát fullscreen, đồng thời dọn dẹp `pause()` + `muted = true` khi unmount hoặc đổi `mediaUrl`.
    - Nguyên nhân 3: `IntersectionObserver` trong `VideoFeedPage.jsx` vẫn chạy khi đang ở chế độ fullscreen, có thể làm đổi `activeIndex` khi xoay/resize viewport. Đã bỏ qua cập nhật `activeIndex` khi `document.fullscreenElement || document.webkitFullscreenElement` đang active.
  - **VIDEO-PERF-01C (Back navigation khi mở bình luận trên Mobile):**
    - Nguyên nhân: `mobileCommentsOpen` chỉ là local React state không đồng bộ với `window.history`, nên khi mở Bottom Sheet bình luận trên Mobile rồi nhấn nút Back của trình duyệt/thiết bị, trình duyệt pop luôn route `/videos` và quay về trang trước đó.
    - Giải pháp: Tạo hook `useMobileCommentsBackHandler` đẩy trạng thái `videoCommentsOpen: true` vào `window.history.pushState` khi mở Bottom Sheet trên Mobile, lắng nghe `popstate` để đóng Bottom Sheet mà vẫn giữ nguyên người dùng ở `/videos` (hoặc `/videos/:videoId`), và pop entry đồng bộ khi đóng qua nút `X` / backdrop / `Escape`.
- **Kiểm tra đã chạy & kết quả:**
  - `npm.cmd --prefix frontend run lint` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (cảnh báo có sẵn ngoài các file video).
  - `npm.cmd --prefix frontend run build` (`vite build`): exit code `0` (thành công trong `2.28s`).
- **Các trường hợp chưa thể kiểm thử:**
  - Chưa kiểm thử trực tiếp trên thiết bị di động thật (iOS Safari / Android Chrome) và trình duyệt desktop live (vào/thoát fullscreen, xoay ngang dọc hai chiều, nhấn nút Back vật lý khi mở bình luận, kiểm tra âm thanh khi vuốt nhanh liên tục).
- **Trạng thái:** `VIDEO-PERF-01 – Completed – Awaiting Review`.


---

### TASK PROFILE-09.1 – INTEGRATE PUBLIC STORE CARD INTO SOCIAL PROFILE

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Bổ sung **Store Profile Card** vào trang cá nhân `/users/:userId` ngay bên dưới `ProfileHeader` và phía trên hai tab `Bài đăng` / `Video ngắn`, hiển thị cửa hàng công khai `ACTIVE` thuộc về chủ trang cá nhân (nếu có).
- **Files đã tạo / chỉnh sửa:**
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/profile/dto/PublicUserStoreSummary.java`, `backend/src/test/java/com/smartshop/modules/profile/PublicProfileStoreIntegrationTest.java`, `frontend/src/features/profile/components/StoreProfileCard.jsx`.
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/profile/dto/PublicUserProfileResponse.java`, `backend/src/main/java/com/smartshop/modules/profile/service/ProfileService.java`, `frontend/src/features/profile/pages/ProfilePage.jsx`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Thiết kế API/DTO & Lý do:**
  - Tái sử dụng `StoreRepository.findByUserId(targetUserId)` (dựa trên quan hệ `@OneToOne` `Store.user` và unique index `uk_stores_user`) ngay trong `ProfileService.getPublicProfile(...)` để nhúng `PublicUserStoreSummary store` (`storeId`, `storeName`, `slug`, `description`, `logoUrl`, `status`) vào `PublicUserProfileResponse`.
  - Chỉ trả về khi `target` (`User`) đang `ACTIVE` + chưa soft-delete và `store.deletedAt == null && store.status == StoreStatus.ACTIVE`; tuyệt đối không lộ `contactEmail`, `contactPhone` hay `userId`, không sửa `PublicStoreResponse`, không phát sinh thêm HTTP round-trip hay layout shift ở Frontend.
- **Trạng thái UI đã xử lý:**
  - Có Store `ACTIVE`: hiển thị card giới thiệu (logo hoặc icon fallback, tên Shop, `StoreStatusBadge`, mô tả ngắn, CTA `Xem cửa hàng` / mũi tên), click toàn card dẫn tới `/stores/{storeId}`. Hỗ trợ truyền `store` hoặc mảng `stores` để dễ mở rộng nhiều Store sau này.
  - Không có Store hoặc Store `INACTIVE`/`SUSPENDED`/đã xóa mềm: ẩn card hoàn toàn (không placeholder, không CTA tạo Shop).
  - Lỗi tải / đang tải: gắn liền với `PublicUserProfileResponse` nên không gây giật bố cục hay làm sập tab khi không có dữ liệu Shop.
- **Test đã chạy & kết quả thực tế:**
  - Backend: `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=PublicProfileStoreIntegrationTest,PublicProfileIntegrationTest,UserFollowIntegrationTest,UserFollowListIntegrationTest,PublicStorefrontIntegrationTest"` → **`Tests run: 18, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - Frontend:
    - `npm.cmd --prefix frontend run lint`: exit code `0`, `0 errors`, `5 warnings` (pre-existing ngoài `profile`).
    - `npm.cmd --prefix frontend run build`: exit code `0` (`vite build` thành công).
  - `git diff --check`: không có lỗi whitespace.
- **Phần chưa kiểm thử / Vấn đề còn tồn tại:**
  - Chưa kiểm thử trực quan trên trình duyệt live tại các viewport `375px–1440px` và luồng click card điều hướng thực tế.
- **Trạng thái:** `PROFILE-09.1 – Completed – Awaiting Review`.


---

### TASK PROFILE-09.2 – SHOP OWNER IDENTITY ON PUBLIC STOREFRONT

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Bổ sung khu vực nhận diện chủ cửa hàng (`owner`) trên trang Shop công khai `/stores/:id` (Avatar, Tên hiển thị, `@username`, nhãn `"Chủ cửa hàng"`), cho phép bấm vào Avatar, Tên hiển thị hoặc `@username` để điều hướng tới trang cá nhân `/users/:userId`.
- **Files đã tạo / chỉnh sửa:**
  - Tạo mới: `backend/src/main/java/com/smartshop/modules/store/dto/PublicStoreOwnerSummary.java`.
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/store/dto/PublicStoreResponse.java`, `backend/src/test/java/com/smartshop/modules/store/PublicStorefrontIntegrationTest.java`, `frontend/src/features/store/pages/StoreDetailPage.jsx`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Thiết kế API/DTO & Bảo mật:**
  - Thêm DTO `PublicStoreOwnerSummary` với đúng 4 trường công khai: `userId`, `fullName`, `username`, `avatarUrl`; không trả về PII (`email`, `phone`, `passwordHash`, `tokenVersion`).
  - Nhúng `owner` vào `PublicStoreResponse` (`GET /api/v1/stores/{id}`) thông qua `PublicStoreOwnerSummary.from(store.getUser())`; `StoreService.getPublicStore(storeId)` giữ nguyên điều kiện chỉ trả Store khi cả `Store` và `Store.user` đều `ACTIVE` và chưa soft-delete (`deletedAt == null`).
  - Không thay đổi Seller Store API, `PublicUserProfileResponse`, hoặc tính năng Follow/Chat/Review/Product của Store.
- **UI/UX trên `StoreDetailPage.jsx`:**
  - Thêm `StoreOwnerAvatar` (fallback về icon `UserIcon` khi không có `avatarUrl` hoặc ảnh lỗi) và khối nhận diện chủ Shop ngay bên dưới `@{store.slug}` trong phần Store Header.
  - Gắn `<Link to={/users/${store.owner.userId}}>` riêng biệt cho Avatar, Tên hiển thị (`fullName`), và `@username` (chỉ render `@username` khi có giá trị), kèm nhãn `"Chủ cửa hàng"`.
- **Test đã chạy & kết quả thực tế:**
  - Backend: `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=PublicStorefrontIntegrationTest,StoreAndSellerIntegrationTest,PublicProfileStoreIntegrationTest"` → **`Tests run: 33, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - Frontend:
    - `npm.cmd --prefix frontend run lint` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (cảnh báo pre-existing ngoài `StoreDetailPage.jsx`).
    - `npm.cmd --prefix frontend run build` (`vite build`): exit code `0` (`dist/index.html` và bundle tạo thành công trong `2.32s`).
  - `git diff --check`: exit code `0`, không có lỗi whitespace.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live tại `/stores/:id` (kiểm tra hiển thị avatar fallback, responsive, và click điều hướng sang `/users/:userId`).
- **Trạng thái:** `PROFILE-09.2 – Completed – Awaiting Review`.


---

### TASK PROFILE-09.3 – REVIEW AUTHOR PROFILE NAVIGATION

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Triển khai điều hướng từ người đánh giá (avatar và tên người đánh giá) trên cả **Product Review** và **Store Review** tới Social Profile `/users/:userId`.
- **Files đã tạo / chỉnh sửa:**
  - Chỉnh sửa Backend: `backend/src/main/java/com/smartshop/modules/review/dto/ProductReviewResponse.java`, `backend/src/main/java/com/smartshop/modules/review/dto/StoreReviewResponse.java`, `backend/src/main/java/com/smartshop/modules/review/mapper/ReviewMapper.java`.
  - Chỉnh sửa Backend Test: `backend/src/test/java/com/smartshop/modules/review/ReviewDtoAndMapperTest.java`, `backend/src/test/java/com/smartshop/modules/review/PublicReviewControllerIntegrationTest.java`.
  - Chỉnh sửa Frontend: `frontend/src/features/review/components/ReviewCard.jsx`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Thay đổi DTO & Mapping:**
  - Bổ sung trường nullable `Long authorUserId` vào cả `ProductReviewResponse` và `StoreReviewResponse` (giữ nguyên toàn bộ trường cũ, không trả PII).
  - `ReviewMapper.toProductReviewResponse(...)` và `ReviewMapper.toStoreReviewResponse(...)` ánh xạ `authorUserId` từ `author.getId()` với xử lý null an toàn khi `author == null`.
- **Thay đổi Frontend & Hành vi điều hướng:**
  - Trong `ReviewCard.jsx` (dùng chung cho cả `PRODUCT` và `STORE` qua `ReviewSection.jsx` và `SellerReviewsPage.jsx`), kiểm tra `authorUserId` là số nguyên dương hợp lệ trước khi tạo đường dẫn `/users/${parsedAuthorUserId}` (tránh `/users/undefined` hoặc `/users/null`).
  - Avatar và tên người đánh giá dùng `<Link>` riêng biệt tới `/users/${parsedAuthorUserId}` (không bọc toàn bộ `ReviewCard`), có `aria-label` cho avatar và `focus-visible` ring; giữ nguyên `truncate` cho tên dài, nút Báo cáo, Xem thêm / Thu gọn, `StarRating`, `ReviewMediaGallery`, `SellerReplyCard`, và bổ sung `onError` fallback initials khi ảnh avatar lỗi.
- **Test đã chạy & kết quả thực tế:**
  - Backend: `backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test "-Dtest=ReviewDtoAndMapperTest,PublicReviewControllerIntegrationTest,ProductReviewServiceIntegrationTest,StoreReviewServiceIntegrationTest"` → **`Tests run: 18, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - Frontend:
    - `npm.cmd --prefix frontend run lint` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (cảnh báo pre-existing ngoài `ReviewCard.jsx`).
    - `npm.cmd --prefix frontend run build` (`vite build`): exit code `0` (`2.44s`).
  - `git diff --check`: exit code `0`, không có lỗi whitespace.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live cho Product Review và Store Review (click avatar/tên sang `/users/:userId`, ảnh avatar lỗi fallback initials, responsive mobile/desktop, tương tác Báo cáo / Xem thêm / Thu gọn / Media / SellerReplyCard).
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `PROFILE-09.3 – Completed – Awaiting Review`.


---

### TASK SHOP-PRODUCTS-UI-01 – ĐỒNG BỘ GIAO DIỆN TÌM KIẾM VÀ BỘ LỌC SẢN PHẨM TRONG SHOP

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Đồng bộ giao diện và trải nghiệm tìm kiếm, lọc khoảng giá, sắp xếp, danh mục và chip trạng thái bộ lọc tại tab Sản phẩm của Shop (`/stores/:id?tab=products`) với trang Khám phá sản phẩm (`ProductsPage.jsx`).
- **Files đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/catalog/components/ProductCatalogFilters.jsx`.
  - Chỉnh sửa: `frontend/src/features/catalog/pages/ProductsPage.jsx`, `frontend/src/features/store/components/StoreProductsTab.jsx`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Thiết kế component dùng chung (`ProductCatalogFilters.jsx`):**
  - Thanh tìm kiếm đồng bộ: icon `Search`, placeholder tùy ngữ cảnh, nút xóa từ khóa (`X`), nút `Tìm` trên Desktop, nút `Bộ lọc` kèm badge đếm bộ lọc trên Mobile; chỉ submit khi nhấn Enter hoặc bấm nút `Tìm` (không gọi API theo từng ký tự).
  - Bộ lọc khoảng giá thống nhất: Desktop dùng Popover (`Khoảng giá`), Mobile dùng Bottom Sheet (`max-h-[85vh] overflow-y-auto`); hỗ trợ nhập `min`/`max`, preset giá nhanh, kiểm tra lỗi giá âm / không hợp lệ / `min > max` (`validatePriceRange`), nút `Áp dụng` và `Đặt lại` / `Xóa lọc`. Đóng popover hoặc sheet mà chưa áp dụng sẽ giữ nguyên bộ lọc đang áp dụng.
  - Sắp xếp thống nhất: kiểm tra `ProductService.java` Backend xác nhận đã hỗ trợ cả 4 tùy chọn `newest`, `best_selling`, `price_asc`, `price_desc` cho cả truy vấn toàn sàn và truy vấn theo `storeId`, nên thống nhất cả 4 tùy chọn trên cả `ProductsPage` và `StoreProductsTab` (giữ nguyên `best_selling`).
  - Danh mục 1 hàng ngang cuộn ngang mượt trên mobile (`flex-nowrap overflow-x-auto`), nổi bật danh mục đang chọn, hỗ trợ loading skeleton và retry khi lỗi.
  - Chip trạng thái bộ lọc đang áp dụng (từ khóa, danh mục, khoảng giá, sắp xếp) cho phép gỡ từng bộ lọc hoặc `Xóa tất cả`, đồng thời đưa `page` về `0` khi đổi bất kỳ bộ lọc nào.
- **Thay đổi tại `ProductsPage.jsx` và `StoreProductsTab.jsx`:**
  - `ProductsPage.jsx`: loại bỏ JSX/state popover/sheet trùng lặp, dùng `ProductCatalogFilters`, giữ nguyên query toàn sàn (`size: 12`, không `storeId`), header đếm sản phẩm, lưới `ProductCard`, loading/error/empty state và phân trang.
  - `StoreProductsTab.jsx`: thay card bộ lọc 2 hàng cũ bằng `ProductCatalogFilters`, giữ nguyên `storeId` trong `queryKey` và `catalogApi.searchPublicProducts({ storeId, ... })`, giữ nguyên header `Tìm thấy X sản phẩm`, lưới `ProductCard` (`grid-cols-2 ... lg:grid-cols-4`), loading/error/empty state và phân trang.
- **Kết quả kiểm thử:**
  - `npm.cmd --prefix frontend run lint` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (chỉ còn 5 cảnh báo pre-existing ngoài các file đã chỉnh sửa).
  - `npm.cmd --prefix frontend run build` (`vite build`): exit code `0` (`2.44s`, 3399 modules).
  - `git diff --check`: exit code `0`, không có lỗi whitespace.
- **Những vấn đề còn tồn tại / Chưa kiểm thử:**
  - Chưa kiểm thử runtime trực quan trên trình duyệt live ở Desktop và Mobile cho cả `/products` và `/stores/:id?tab=products` (tìm theo tên/thương hiệu, danh mục, khoảng giá, sort, chuyển trang rồi đổi lọc, xác nhận network request `storeId` thực tế).
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-PRODUCTS-UI-01 – Completed – Awaiting Review`.


---

### TASK SHOP-ORDERS-UI-01 – REDESIGN CUSTOMER ORDER HISTORY: ONE CARD PER SHOP ORDER

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Thiết kế lại trang `/orders` (`OrdersPage.jsx`) theo trải nghiệm từng đơn Shop riêng biệt: mỗi `SellerOrder` (Shop Order) hiển thị thành một Card độc lập, vẫn giữ nguyên quan hệ tham chiếu về `Parent Order` (`Order`) và cấu trúc API/Backend hiện tại.
- **Files thay đổi:**
  - Chỉnh sửa: `frontend/src/features/order/pages/OrdersPage.jsx`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Cách render Shop Order độc lập:**
  - Tiếp tục sử dụng `GET /api/v1/orders/my?page={page}&size=10` (phân trang theo Parent Order, thứ tự Parent Order mới nhất trước và `sellerOrders` giữ nguyên thứ tự từ Backend).
  - Flatten `orders[].sellerOrders[]` thành danh sách `shopOrderEntries` với stable `key={sellerOrder.id}` và render mỗi phần tử qua `ShopOrderCard`.
  - Mỗi `ShopOrderCard` gồm 5 phần rõ ràng:
    1. Nhận diện: icon `Store`, tên cửa hàng (liên kết `/stores/{storeId}` khi hợp lệ), mã Shop Order (`sellerOrderCode`), ngày đặt, và `OrderStatusBadge` riêng của chính `sellerOrder.status`.
    2. Sản phẩm: ảnh (`OrderItemThumb` có fallback `Package` khi thiếu/lỗi ảnh), tên sản phẩm, phân loại (`variantDescription`), số lượng, đơn giá, thành tiền (`subtotal`), thu gọn còn 2 dòng đầu và có nút `Xem thêm / Thu gọn sản phẩm` khi có nhiều hơn 2 sản phẩm.
    3. Thanh toán & vận chuyển: `PaymentStatusBadge`, `ShipmentStatusBadge`, tên ĐVVC, `TrackingCodeBadge`, hoặc trạng thái phù hợp khi chưa có shipment (`Chưa bàn giao ĐVVC` / `Đã hủy trước khi bàn giao ĐVVC`).
    4. Tổng tiền: hiển thị `Tổng tiền shop ({totalItemQuantity} sản phẩm): {formatCurrency(sellerOrder.totalAmount)}` (không nhầm với `order.totalAmount`).
    5. Hành động: nút `Hủy đơn` chỉ hiển thị khi `sellerOrder.status === 'PENDING'` (mở `CancelOrderDialog` gọi `cancelSellerOrderByCustomer` và invalidate query hiện có); nút `Xem chi tiết` điều hướng tới `/orders/{parentOrder.id}`.
- **Cách giữ Parent Order reference:**
  - Hiển thị mã tham chiếu `Đơn đặt hàng: {parentOrder.orderCode}` có thể bấm để mở `/orders/{parentOrder.id}` trên từng Card.
  - Khi một Parent Order có nhiều hơn 1 Shop Order (`siblingCount > 1`), hiển thị nhãn `Cùng đơn đặt hàng ({siblingCount} shop)` để người mua nhận biết mối liên hệ, không lặp lại thông tin người nhận hay tổng tiền Parent Order trên từng Card.
  - Header hiển thị rõ `Tổng cộng {pageData.totalElements} lần đặt hàng` để không nhầm lẫn số Parent Order với số Shop Order.
- **Kiểm thử & Kết quả:**
  - `npm.cmd --prefix frontend run lint` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (chỉ còn 5 cảnh báo pre-existing ngoài `OrdersPage.jsx`).
  - `npm.cmd --prefix frontend run build` (`vite build`): exit code `0` (`2.69s`, 3399 modules).
  - `git diff --check`: exit code `0`, không có lỗi whitespace.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live tại `/orders` cho các kịch bản: Parent Order 1 Shop / 2+ Shop khác trạng thái, Shop Order nhiều sản phẩm (Xem thêm / Thu gọn), Shop Order đã hủy, chưa có Shipment / có Shipment + tracking code, hủy 1 Shop Order trong Parent Order nhiều Shop, bấm `Xem chi tiết` sang `/orders/:id`, và responsive Desktop/Mobile.
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-ORDERS-UI-01 – Completed – Awaiting Review`.


---

### TASK SHOP-ORDERS-UI-02 – CUSTOMER ORDER STATUS TABS

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Bổ sung thanh tab phân loại đơn hàng theo trạng thái (`Tất cả`, `Chờ xác nhận`, `Chờ lấy hàng`, `Đang giao`, `Đã giao`, `Đã hủy`) trên trang `/orders`, kèm API Backend phân trang & lọc trực tiếp trên `SellerOrder` và thống kê số lượng theo toàn bộ lịch sử người dùng.
- **API / DTO / Repository thay đổi (Backend):**
  - Tạo mới DTO:
    - `backend/src/main/java/com/smartshop/modules/order/dto/CustomerSellerOrderHistoryItemResponse.java`
    - `backend/src/main/java/com/smartshop/modules/order/dto/CustomerSellerOrderHistoryPageResponse.java`
  - Cập nhật `SellerOrderRepository.java`: bổ sung `findCustomerHistoryAll`, `findCustomerHistoryByStatuses` (cùng `@EntityGraph(attributePaths = {"store", "order"})` và `ORDER BY so.order.createdAt DESC, so.id ASC`), `countByStatusForUser` (aggregate theo `so.status` trên toàn bộ lịch sử user), và `countByOrderIdIn` (tính `siblingCount` theo batch).
  - Cập nhật `OrderService.java`: bổ sung `getMySellerOrders(userId, statusGroup, pageable)` ánh xạ `ALL`, `PENDING`, `AWAITING_PICKUP` (`CONFIRMED`, `PROCESSING`), `SHIPPED`, `DELIVERED`, `CANCELLED` (từ chối `statusGroup` không hợp lệ bằng `400 INVALID_STATUS_GROUP`), batch-load `items`, `payment`, `shipment` và `siblingCount` tránh N+1, luôn trả đủ 6 khóa `statusCounts` kể cả khi bằng `0`; giữ nguyên `getMyOrders(...)` (`/api/v1/orders/my`).
  - Cập nhật `OrderController.java`: thêm endpoint `GET /api/v1/orders/my/seller-orders?page=0&size=10&statusGroup=...`.
  - Cập nhật `OrderHistoryIntegrationTest.java`: thêm test `shouldReturnFilteredAndPaginatedSellerOrderHistoryWithStatusCountsForCurrentUserOnly`.
- **Frontend thay đổi:**
  - `frontend/src/features/order/api/orderApi.js`: thêm `getMySellerOrders({ page, size, statusGroup })` (giữ nguyên `getMyOrders`).
  - `frontend/src/features/order/pages/OrdersPage.jsx`: thêm thanh tab 6 trạng thái theo phong cách Shopee ngay dưới tiêu đề `Đơn mua của tôi` (cuộn ngang mượt trên mobile, viền dưới nhấn mạnh tab đang chọn), hiển thị badge số lượng từ `statusCounts`, `queryKey: ['orders', 'my', 'seller-orders', { page, statusGroup }]`, đổi tab reset `page = 0`, giữ nguyên `ShopOrderCard`, `CancelOrderDialog`, và invalidate `['orders', 'my']` sau khi hủy thành công.
- **Quyết định kỹ thuật:**
  - Dùng endpoint riêng `/api/v1/orders/my/seller-orders` thay vì thay đổi `/api/v1/orders/my` để không ảnh hưởng màn hình hoặc client khác đang dùng phân trang Parent Order.
  - Không dùng `keepPreviousData` trên React Query khi đổi tab để hiển thị skeleton rõ ràng, tránh hiển thị nhầm dữ liệu tab cũ trong lúc đang tải tab mới.
- **Test đã chạy & kết quả:**
  - Order Backend suite (`OrderHistoryIntegrationTest,OrderCancellationIntegrationTest,SellerOrderIntegrationTest`): **`Tests run: 8, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - Full Backend suite (`backend\mvnw.cmd -f backend/pom.xml -o "-Daether.syncContext.named.factory=noop" test`): **`Tests run: 410, Failures: 2, Errors: 0, Skipped: 1`** — toàn bộ các test thuộc `order` đều pass; 2 failure không liên quan ở `EmailChangeIntegrationTest.requestStatusConfirmAndJwtInvalidationWorkEndToEnd` (`JavaMailSender.send` gọi 3 lần thay vì 1) và `VoucherManagementIntegrationTest.customerPublicApiShouldReturnOnlyAvailableVouchersWithoutAdminFieldsAndAtomicCountersShouldWork` (`PUBLIC30K` không có trong trang đầu DB test).
  - Frontend lint (`npm.cmd --prefix frontend run lint`): exit code `0`, `0 errors`, `5 warnings` (cảnh báo pre-existing ngoài `OrdersPage.jsx` / `orderApi.js`).
  - Frontend build (`npm.cmd --prefix frontend run build`): exit code `0` (`3.23s`, 3399 modules).
  - `git diff --check`: exit code `0`.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live cho luồng chuyển qua lại 6 tab, phân trang từng tab, hủy 1 Shop Order cập nhật lại `statusCounts` và danh sách, cũng như responsive Desktop/Mobile thực tế.
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-ORDERS-UI-02 – Completed – Awaiting Review`.


---

### TASK SHOP-ORDERS-UI-03 – INTEGRATE CUSTOMER RETURN & REFUND TAB

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Tích hợp tab **Trả hàng/Hoàn tiền** làm tab thứ 7 trên thanh tab lịch sử đơn hàng (`/orders` ↔ `/returns`), tái sử dụng module Return hiện tại, không thay đổi Backend hay nghiệp vụ Return/Refund (ADR-026).
- **Files đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/order/components/OrderHistoryTabs.jsx`.
  - Chỉnh sửa: `frontend/src/features/order/pages/OrdersPage.jsx`, `frontend/src/features/returns/pages/CustomerReturnsPage.jsx`.
  - Cập nhật (append): `docs/10-Progress-Log2.md`.
- **Các thay đổi UI/UX:**
  - Tách thanh tab dùng chung `OrderHistoryTabs.jsx` gồm đúng 7 mục theo thứ tự: `Tất cả`, `Chờ xác nhận`, `Chờ lấy hàng`, `Đang giao`, `Đã giao`, `Đã hủy`, `Trả hàng/Hoàn tiền`.
  - Trên `/orders` (`OrdersPage.jsx`): 6 tab đầu lọc `SellerOrder` qua `/api/v1/orders/my/seller-orders` và đồng bộ `statusGroup` qua URL query param (`?statusGroup=...`); tab thứ 7 (`Trả hàng/Hoàn tiền`) dùng `<Link to="/returns">` (không truyền `statusGroup` giả, không tạo số lượng giả cho tab Return).
  - Trên `/returns` (`CustomerReturnsPage.jsx`): gắn `OrderHistoryTabs` với `activeTab="RETURNS"` nổi bật trạng thái đang chọn; 6 tab đơn hàng còn lại điều hướng về `/orders` (hoặc `/orders?statusGroup=...`); tinh chỉnh spacing, `overflow-hidden`, `min-w-0`, skeleton loading, error retry và responsive Desktop/Mobile cho danh sách Return Card.
  - Giữ nguyên toàn bộ: `CustomerReturnDetailPage.jsx`, `CreateReturnDialog.jsx`, `useMyReturnsQuery`, `useCreateReturnMutation`, `useCancelReturnMutation`, `useDisputeReturnMutation`, Backend Return API và phân quyền.
- **Kết quả kiểm thử:**
  - `npm.cmd --prefix frontend run lint` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (chỉ còn 5 cảnh báo pre-existing ngoài các file đã tạo/sửa).
  - `npm.cmd --prefix frontend run build` (`vite build`): exit code `0` (`2.93s`, 3400 modules).
  - `git diff --check`: exit code `0`.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live cho luồng chuyển qua lại giữa `/orders` và `/returns`, điều hướng từ 6 tab trên `/returns` về `/orders?statusGroup=...`, mở chi tiết `/returns/:id`, hủy/khiếu nại yêu cầu trả hàng, tạo ReturnRequest từ `OrderDetailPage`, và responsive Desktop/Mobile thực tế.
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-ORDERS-UI-03 – Completed – Awaiting Review`.


---

### TASK SHOP-RETURNS-DATA-02 – ADD PRODUCT DETAILS TO RETURN DETAIL API

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Bổ sung danh sách sản phẩm (`OrderItemResponse`) từ snapshot đơn hàng (`OrderItem` theo `sellerOrderId`) vào API chi tiết yêu cầu trả hàng `GET /api/v1/returns/{id}` để trang `/returns/:id` hiển thị đầy đủ ảnh, tên, phân loại, số lượng, đơn giá và thành tiền.
- **Files đã chỉnh sửa:**
  - Backend:
    - `backend/src/main/java/com/smartshop/modules/returns/service/ReturnService.java`
    - `backend/src/test/java/com/smartshop/modules/returns/ReturnServiceTest.java`
  - Tài liệu:
    - `docs/10-Progress-Log2.md`
- **Triển khai:**
  - Xác định nguyên nhân: `ReturnRequestResponse` đã có trường `List<OrderItemResponse> items`, nhưng `ReturnService.getMyReturnRequestDetail(...)` trước đây chỉ gọi `ReturnRequestResponse.from(r, true)` (mặc định `items = List.of()`).
  - Tách helper dùng chung `loadOrderItemsBySellerOrderIds(List<Long> sellerOrderIds)` trong `ReturnService.java` gọi `orderItemRepository.findBySellerOrderIdInOrderByIdAsc(...)` và map qua `OrderItemResponse::from`, tái sử dụng cho cả `getMyReturnRequests` và `getMyReturnRequestDetail` (chỉ 1 truy vấn, giữ đúng thứ tự `OrderByIdAsc`, không N+1 query).
  - Kiểm tra `frontend/src/features/returns/pages/CustomerReturnDetailPage.jsx`: đã có sẵn block render `item.items` (`productImage` với fallback icon `<Package />` khi null/lỗi, `productName`, `variantDescription`, `sku`, `quantity`, `unitPrice`, `subtotal`) nên không cần chỉnh sửa thêm.
  - Bổ sung 2 unit test trong `ReturnServiceTest.java`:
    - `getMyReturnRequestDetail_shouldReturnOrderItemSnapshots` (có sản phẩm, kiểm tra snapshot fields và số lần gọi query = 1).
    - `getMyReturnRequestDetail_shouldReturnEmptyItemsWhenNoOrderItemsFound` (trường hợp không có sản phẩm trả về `[]`).
- **Kết quả kiểm thử:**
  - `.\mvnw.cmd test -Dtest=ReturnServiceTest` (tại `backend`, chạy ngoài sandbox vì Maven cần ghi `.m2/.locks`): `Tests run: 4, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`).
  - `npm.cmd run lint` (tại `frontend`, `oxlint`): exit code `0`, `0 errors`, `5 warnings` (các warning có sẵn ở file ngoài phạm vi).
  - `npm.cmd run build` (tại `frontend`, `vite build`): exit code `0` (`2.02s`, 3400 modules).
- **Phần chưa kiểm thử:**
  - Chưa chạy integration test (`ReturnIntegrationTest`) với database thật và chưa kiểm thử trực quan trên trình duyệt live tại `/returns/:id`.
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-RETURNS-DATA-02 – Completed – Awaiting Review`.


---

### TASK SHOP-SELLER-ORDERS-UI-01 – REDESIGN SELLER ORDER LIST

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Thiết kế lại trang `/seller/orders` theo phong cách thống nhất với `/orders` của khách hàng (card 3 tầng gọn gàng, dễ quét thông tin, responsive Desktop/Mobile) và giữ nguyên toàn bộ logic, API, phân trang và thao tác đơn hàng hiện có.
- **Files đã chỉnh sửa:**
  - `frontend/src/features/order/pages/SellerOrdersPage.jsx`
  - `docs/10-Progress-Log2.md` (append ở cuối file)
- **Triển khai:**
  - Kiểm tra `SellerOrderController.java` và `SellerOrderManageResponse.java`: API `GET /api/v1/seller/orders` hiện chỉ nhận `Pageable` (`page`, `size`), chưa hỗ trợ tham số lọc trạng thái/tìm kiếm phía server hay `statusCounts`, nên giữ nguyên danh sách phân trang chính xác (không tạo tab thống kê hoặc bộ lọc giả). DTO `SellerOrderManageResponse` có sẵn `items` (`List<OrderItemResponse>`), thông tin người nhận, thanh toán và tổng tiền.
  - Chuẩn hóa bố cục `SellerOrdersPage.jsx` đồng bộ với `/orders` (`AppShell bleedMobile`, nền `bg-slate-100 md:bg-slate-50`, khung `max-w-[880px]`, card `rounded-xl border-slate-200/80 bg-white`, màu nhấn `blue-600`):
    - **Header:** Tiêu đề `Quản lý đơn hàng`, mô tả ngắn gọn và pill hiển thị `Tổng cộng {totalElements} đơn hàng` khi có `pageData`.
    - **Card 3 tầng:**
      - Tầng 1: `sellerOrderCode`, `OrderStatusBadge`, `PaymentStatusBadge` (nếu có `payment`), cùng dòng tham chiếu `orderCode`, `createdAt` và tổng số lượng sản phẩm.
      - Tầng 2: Hiển thị sản phẩm đầu tiên (`productImage` có fallback `<Package />` khi thiếu/lỗi ảnh, `productName`, `variantDescription`, `quantity`, `unitPrice`/`subtotal`), dòng `"Và X sản phẩm khác"` nếu `items.length > 1`, và khối thông tin người nhận (`recipientName`, `recipientPhone`, địa chỉ giao hàng).
      - Tầng 3: Tổng tiền (`totalAmount`, `tabular-nums`) và nhóm nút thao tác giữ nguyên điều kiện & luồng gọi API (`Xác nhận đơn`, `Chuẩn bị hàng`, `Hủy đơn` với `CancelOrderDialog`, `Xem chi tiết`).
    - Giữ nguyên skeleton loading, trạng thái lỗi kèm nút `Thử lại`, empty state và phân trang (`Trước` / `Sau`).
- **Kết quả kiểm thử:**
  - `npm.cmd run lint` tại `frontend` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (các cảnh báo có sẵn ngoài phạm vi).
  - `npm.cmd run build` tại `frontend` (`vite build`): exit code `0` (`2.15s`, 3400 modules).
  - `git diff --check`: exit code `0`.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live cho trang `/seller/orders` (loading, error, empty, pagination, các nút thao tác xác nhận/chuẩn bị/hủy đơn/xem chi tiết và responsive Desktop/Mobile).
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-SELLER-ORDERS-UI-01 – Completed – Awaiting Review`.


---

### TASK SHOP-SELLER-ORDERS-UI-01 – ALIGN SELLER ORDERS UI WITH CUSTOMER ORDERS

- **Ngày thực hiện:** 2026-12-07
- **Mục tiêu:** Căn chỉnh lại trang `/seller/orders` để đồng bộ tối đa về cấu trúc JSX, Tailwind classes, spacing, typography, màu sắc, thanh trạng thái, ô tìm kiếm và card đơn hàng 3 tầng với `frontend/src/features/order/pages/OrdersPage.jsx`, giữ nguyên toàn bộ nghiệp vụ và API Seller hiện có.
- **Files đã chỉnh sửa:**
  - `frontend/src/features/order/pages/SellerOrdersPage.jsx`
  - `docs/10-Progress-Log2.md` (append ở cuối file)
- **Triển khai:**
  - **Đầu trang & Thanh trạng thái:** Đồng bộ cấu trúc từ `OrdersPage.jsx` và `OrderHistoryTabs.jsx` (`AppShell bleedMobile`, `bg-slate-100 md:bg-slate-50`, `max-w-[880px]`, icon badge `bg-blue-50 text-blue-600`, tiêu đề `Quản lý đơn hàng`, tổng số đơn `pageData.totalElements`). Thanh trạng thái ngang sử dụng `SellerOrderStatus` thực tế (`Tất cả`, `Chờ xác nhận`, `Đã xác nhận`, `Đang chuẩn bị`, `Đang giao`, `Hoàn thành`, `Đã hủy`) với gạch chân `bg-blue-600`, không tạo số đếm thống kê giả.
  - **Ô tìm kiếm:** Cùng chiều cao `h-10`, bo góc `rounded-xl`, màu nền `bg-slate-100/80 md:bg-white`, icon kính lúp và nút `X` xóa nhanh, lọc trên trang hiện tại theo mã đơn shop, mã đơn tổng, tên/SĐT người nhận và tên sản phẩm.
  - **Card đơn hàng (`SellerOrderCard`):** Bám sát `ShopOrderCard` trong `OrdersPage.jsx` (`border-y border-slate-200/80 bg-white md:rounded-2xl md:border md:border-slate-200 md:shadow-xs`):
    - Header card có đường phân cách và nền nhẹ `bg-slate-50/60`, hiển thị `sellerOrderCode`, `orderCode`, `PaymentStatusBadge` và trạng thái màu.
    - Khu vực sản phẩm chỉ hiển thị sản phẩm đầu tiên (`SellerOrderItemThumb` với fallback `<Package />`, `productName`, `variantDescription`, `quantity`, `unitPrice`/`subtotal`) và dòng `"Và X sản phẩm khác"` khi `items.length > 1`.
    - Footer hiển thị thông tin người nhận (`recipientName`, `recipientPhone`, địa chỉ giao hàng), phương thức thanh toán, ngày đặt, tổng tiền (`tabular-nums`) và các nút thao tác (`Xác nhận đơn`, `Chuẩn bị hàng`, `Hủy đơn` với `CancelOrderDialog`, `Xem chi tiết`).
- **Kết quả kiểm thử:**
  - `npm.cmd run lint` tại `frontend` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (các cảnh báo có sẵn ngoài phạm vi).
  - `npm.cmd run build` tại `frontend` (`vite build`): exit code `0` (`2.11s`, 3400 modules).
  - `git diff --check`: exit code `0`.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live cho `/seller/orders` (loading, error, empty, pagination, tìm kiếm, chuyển tab trạng thái, các nút xác nhận/chuẩn bị/hủy đơn/xem chi tiết và responsive Desktop/Mobile).
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-SELLER-ORDERS-UI-01 – Completed – Awaiting Review`.


---

### TASK SHOP-ORDER-DETAIL-UI-01 – ADD ORDER STATUS PROGRESS STEPPER

- **Ngày thực hiện:** 2026-12-08
- **Mục tiêu:** Bổ sung thanh tiến trình 4 bước **"Trạng thái đơn hàng"** ở đầu trang chi tiết đơn mua `/orders/:id`, phản ánh đúng trạng thái tổng hợp của đơn hàng cha (`OrderStatus`) và hỗ trợ đơn hàng nhiều cửa hàng, đồng bộ phong cách SmartShop và giữ nguyên 100% logic hiện có.
- **Files đã tạo / chỉnh sửa:**
  - Tạo mới: `frontend/src/features/order/components/OrderStatusStepper.jsx`
  - Chỉnh sửa: `frontend/src/features/order/pages/OrderDetailPage.jsx`
  - Cập nhật (append): `docs/10-Progress-Log2.md`
- **Triển khai:**
  - Kiểm tra `OrderStatus.java` và `OrderService.recalculateParentOrderStatus` để ánh xạ chính xác các trạng thái thực tế:
    - `PENDING` → bước 1 (`Chờ xác nhận` – `ClipboardCheck`)
    - `CONFIRMED` / `PROCESSING` → bước 2 (`Chờ lấy hàng` – `PackageCheck`)
    - `PARTIALLY_SHIPPED` / `SHIPPED` → bước 3 (`Đang giao hàng` – `Truck`)
    - `DELIVERED` → bước 4 (`Đã giao` – `CheckCircle2`, hoàn thành toàn bộ 4 bước)
    - `CANCELLED` → hiển thị khối trạng thái riêng với icon `XCircle` màu đỏ (`"Đơn hàng đã được hủy"`), không ép vào stepper 4 bước.
  - Xử lý đơn hàng nhiều cửa hàng: dựa trên `order.orderStatus` đã được Backend tổng hợp từ các `SellerOrder` không bị hủy; khi `sellerOrders.length > 1`, hiển thị thêm dòng tóm tắt số lượng từng trạng thái con (`Tổng hợp từ X đơn cửa hàng: ...`) bên dưới mô tả tiến trình.
  - Giữ nguyên tiến trình và UI trả hàng/hoàn tiền, hủy đơn, VNPay và đánh giá hiện tại.
  - Responsive 4 cột (`grid-cols-4`) trên cả Desktop và Mobile, tôn trọng `prefers-reduced-motion` (`motion-reduce:hidden` / `motion-reduce:transition-none`).
- **Kết quả kiểm thử:**
  - `npm.cmd run lint` tại `frontend` (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (các cảnh báo có sẵn ngoài phạm vi).
  - `npm.cmd run build` tại `frontend` (`vite build`): exit code `0` (`2.22s`, 3402 modules).
  - `git diff --check`: exit code `0`.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live tại `/orders/:id` cho các trạng thái `PENDING`, `CONFIRMED`, `PROCESSING`, `SHIPPED`, `DELIVERED`, `CANCELLED`, đơn nhiều `SellerOrder` và responsive Desktop/Mobile.
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-ORDER-DETAIL-UI-01 – Completed – Awaiting Review`.


---

### TASK SHOP-VOUCHER-13.4-SHIPPING – INTEGRATE SHIPPING / FREESHIP VOUCHER INTO CHECKOUT

- **Ngày thực hiện:** 2026-12-08
- **Mục tiêu:** Tích hợp đầy đủ `SHIPPING` (Freeship) voucher vào luồng Checkout (Preview, Đặt hàng, lưu `VoucherUsage`, tăng/giải phóng `usedCount`, phân bổ giảm giá vận chuyển cho từng `SellerOrder`, và hiển thị/chọn mã trên Frontend).
- **Files đã chỉnh sửa:**
  - **Backend:**
    - `backend/src/main/java/com/smartshop/modules/order/dto/CheckoutPreviewRequest.java`
    - `backend/src/main/java/com/smartshop/modules/order/dto/CheckoutRequest.java`
    - `backend/src/main/java/com/smartshop/modules/order/dto/CheckoutPreviewResponse.java`
    - `backend/src/main/java/com/smartshop/modules/order/dto/CheckoutPreviewStoreResponse.java`
    - `backend/src/main/java/com/smartshop/modules/order/service/CheckoutService.java`
  - **Backend Tests:**
    - `backend/src/test/java/com/smartshop/modules/order/CheckoutVoucherIntegrationTest.java`
  - **Frontend:**
    - `frontend/src/features/voucher/components/VoucherPickerDialog.jsx`
    - `frontend/src/features/order/pages/CheckoutPage.jsx`
  - **Docs:**
    - `docs/10-Progress-Log2.md`
- **Cách tính & phân bổ `shippingDiscountAmount`:**
  - Kiểm tra `VoucherScopeType.SHIPPING`, trạng thái, thời hạn, usage limit, usage per user và `minOrderAmount` (so với tổng tiền hàng gốc `orderSubtotal` trước mọi khoản giảm giá) bằng `VoucherService.validateVoucherEligibility(...)`.
  - Tính `shippingDiscountAmount` trên tổng phí vận chuyển gốc `orderShippingFee` bằng `VoucherService.calculateDiscount(shippingVoucher, orderShippingFee)` (hỗ trợ `FIXED_AMOUNT` và `PERCENTAGE` + `maxDiscountAmount`, luôn chặn tối đa bằng `orderShippingFee` và không âm).
  - Tái sử dụng bộ phân bổ tỷ lệ có headroom & dồn phần dư làm tròn 2 chữ số thập phân (`allocateProportionalDiscount(...)`) để phân bổ `shippingDiscountAmount` theo `storeShippingFees` của từng `SellerOrder`, đảm bảo tổng phân bổ bằng chính xác `shippingDiscountAmount`, mỗi `SellerOrder.totalAmount >= 0`, `Order.totalAmount == sum(SellerOrder.totalAmount)`, giữ nguyên `shippingFee` gốc.
  - Lưu `VoucherUsage` của `SHIPPING` voucher ở cấp `Order` (`sellerOrder = null`), khóa & tăng `usedCount` trong `collectVouchersAscending()`, tự động giải phóng khi toàn bộ đơn bị hủy qua `OrderService`, và giữ snapshot trong `appliedVouchers`.
- **Frontend Checkout:**
  - `VoucherPickerDialog.jsx`: mở khóa scope `SHIPPING` với tiêu đề `"Chọn Freeship Voucher SmartShop"`, danh sách voucher `SHIPPING` khả dụng, nhập mã thủ công có chặn sai scope, và nút gỡ voucher.
  - `CheckoutPage.jsx`: thêm khu vực `"Voucher vận chuyển"` bên dưới `"Platform Voucher"`, truyền `shippingVoucherCode` vào `previewCheckout` (kèm `queryKey`) và `checkout`, hiển thị rõ `Phí vận chuyển gốc`, `Giảm giá Freeship`, `Tổng số tiền được giảm` và `Tổng thanh toán`.
- **Kết quả kiểm thử:**
  - Backend integration tests (`CheckoutVoucherIntegrationTest`, `CartAndCheckoutIntegrationTest`, `OrderCancellationIntegrationTest`): **`Tests run: 19, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - Frontend lint (`npm.cmd --prefix frontend run lint`): exit code `0`, `0 errors`, `5 warnings` (cảnh báo pre-existing ngoài phạm vi).
  - Frontend build (`npm.cmd --prefix frontend run build`): exit code `0` (`3.47s`, 3402 modules).
  - `git diff --check`: exit code `0`.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live tại `/checkout` (chọn/bỏ chọn/nhập mã Freeship thủ công, chặn sai scope trên UI, cập nhật preview, luồng thanh toán COD & VNPay kết hợp cả 3 loại voucher, responsive Desktop/Mobile).
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-VOUCHER-13.4-SHIPPING – Completed – Awaiting Review`.


---

### TASK SHOP-VOUCHER-13.5 – FIX PUBLIC VOUCHER LISTING

- **Ngày thực hiện:** 2026-12-08
- **Mục tiêu:** Khắc phục lỗi danh sách voucher công khai của khách hàng bị trống đối với `PLATFORM` và `SHIPPING` (trong khi nhập mã thủ công vẫn được và `STORE` voucher vẫn hiển thị bình thường).
- **Nguyên nhân gốc:**
  - Trong `VoucherRepository.findPublicAvailableVouchers(...)`, điều kiện JPQL `s.user.deletedAt IS NULL AND s.user.status = UserStatus.ACTIVE` tạo ra một **implicit `INNER JOIN users`** trên `s.user`.
  - Vì `PLATFORM` và `SHIPPING` voucher có `v.store` (`s`) là `NULL`, implicit `INNER JOIN` này loại bỏ toàn bộ các dòng có `store_id IS NULL` trước khi xét điều kiện `v.scopeType <> STORE`, khiến danh sách `PLATFORM` và `SHIPPING` luôn rỗng.
  - Ngược lại, `getPublicVoucherByCode` dùng `findWithStoreByCodeIgnoreCase` (không có implicit `s.user` join) nên nhập mã thủ công vẫn hoạt động bình thường.
- **Files đã thay đổi:**
  - `backend/src/main/java/com/smartshop/modules/voucher/repository/VoucherRepository.java`
  - `backend/src/test/java/com/smartshop/modules/voucher/VoucherManagementIntegrationTest.java`
  - `docs/10-Progress-Log2.md`
- **Cách sửa:**
  - Thay implicit join `s.user` bằng explicit `LEFT JOIN s.user su` trong cả `value` và `countQuery` của `VoucherRepository.findPublicAvailableVouchers(...)`, và tham chiếu `su.deletedAt IS NULL AND su.status = UserStatus.ACTIVE` trong nhánh `STORE`.
  - Giữ nguyên toàn bộ điều kiện nghiệp vụ (`ACTIVE`, thời hạn hiệu lực `startAt <= now <= endAt`, `usageLimit`, lọc `scopeType` / `storeId`, kiểm tra Store & chủ Store đang `ACTIVE` cho `STORE` voucher) và giữ nguyên Frontend (`VoucherPickerDialog.jsx`, `voucherApi.js`, `useVouchers.js`).
- **Test đã chạy & kết quả:**
  - Backend integration tests (`VoucherManagementIntegrationTest,CheckoutVoucherIntegrationTest`): **`Tests run: 14, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, bao gồm test mới `publicListingFiltersByScopeTypeStoreIdAndExcludesInvalidVouchers` và test `customerPublicApiShouldReturnOnlyAvailableVouchersWithoutAdminFieldsAndAtomicCountersShouldWork` trước đó bị fail do chính lỗi này).
  - Frontend lint (`npm.cmd --prefix frontend run lint`): exit code `0`, `0 errors`, `5 warnings` (cảnh báo pre-existing ngoài phạm vi).
  - Frontend build (`npm.cmd --prefix frontend run build`): exit code `0` (`2.55s`, 3402 modules).
  - `git diff --check`: exit code `0`.
- **Phần chưa kiểm thử:**
  - Chưa kiểm thử trực quan trên trình duyệt live trong hộp thoại chọn Platform Voucher và Freeship Voucher tại `/checkout`.
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-VOUCHER-13.5 – Completed – Awaiting Review`.


---

### TASK SHOP-AUTH-GOOGLE-01 – IMPLEMENT GOOGLE LOGIN

- **Ngày thực hiện:** 2026-12-08
- **Mục tiêu:** Triển khai chức năng **Đăng nhập bằng Google** (OAuth 2.0 Authorization Code Flow + OIDC) tại `/login`, cấp JWT đồng nhất với hệ thống SmartShop hiện tại.
- **Tài liệu chi tiết:** [GOOGLE-LOGIN.md](docs/logingoogle/GOOGLE-LOGIN.md)
- **Thay đổi chính:**
  - Migration `V23__add_google_sub_to_users.sql` thêm `google_sub` (nullable, unique `uk_users_google_sub`) trên `users`.
  - Backend: `GoogleOAuthProperties`, `GoogleOAuthClient`, `DefaultGoogleOAuthClient` (đổi `code` và xác minh RS256 `id_token` qua Google JWKS + `nonce` + `aud` + `iss`), `GoogleAuthService`, `AuthController` (`GET /api/v1/auth/google/url`, `POST /api/v1/auth/google/callback`), `JwtService` (OAuth `state` token), `SecurityConfig`.
  - Frontend: nút `"Đăng nhập bằng Google"` trên `LoginPage.jsx`, trang `GoogleCallbackPage.jsx` (`/auth/google/callback`), `authApi.js`, `AppRouter.jsx`.
- **Kết quả kiểm thử:**
  - Backend (`GoogleAuthIntegrationTest`, `AuthControllerIntegrationTest`, `PasswordResetIntegrationTest`): **`Tests run: 16, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, `@MockitoBean GoogleOAuthClient` cho Google OAuth).
  - Frontend lint (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (pre-existing).
  - Frontend build (`vite build`): exit code `0` (`2.58s`, 3403 modules).
  - `git diff --check`: exit code `0`.
- **Phần chưa kiểm thử:** Kiểm thử E2E trực tiếp với Google Cloud Console thật trên trình duyệt (cần cấu hình biến môi trường `GOOGLE_OAUTH_ENABLED`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI`).
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-AUTH-GOOGLE-01 – Completed – Awaiting Review`.


---

### TASK SHOP-AUTH-GOOGLE-02 – HARDEN GOOGLE ACCOUNT LINKING & ID TOKEN VALIDATION

- **Ngày thực hiện:** 2026-12-08
- **Mục tiêu:** Gia cố bảo mật cho liên kết tài khoản Google và xác minh Google ID Token (`RS256`, `azp`, `exp`, `iss`, `aud`, `nonce`, `sub`, `email`).
- **Tài liệu cập nhật:** [GOOGLE-LOGIN.md](docs/logingoogle/GOOGLE-LOGIN.md)
- **Files đã thêm / sửa:**
  - Chỉnh sửa: `backend/src/main/java/com/smartshop/modules/auth/service/GoogleAuthService.java`, `backend/src/main/java/com/smartshop/modules/auth/service/DefaultGoogleOAuthClient.java`, `backend/src/test/java/com/smartshop/modules/auth/GoogleAuthIntegrationTest.java`.
  - Tạo mới: `backend/src/test/java/com/smartshop/modules/auth/DefaultGoogleOAuthClientTest.java`.
  - Tài liệu: `docs/logingoogle/GOOGLE-LOGIN.md`, `docs/10-Progress-Log2.md`.
- **Kết quả kiểm thử:**
  - Backend (`DefaultGoogleOAuthClientTest`, `GoogleAuthIntegrationTest`, `AuthControllerIntegrationTest`, `PasswordResetIntegrationTest`): **`Tests run: 23, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`).
  - Frontend lint (`oxlint`): exit code `0`, `0 errors`, `5 warnings` (pre-existing).
  - Frontend build (`vite build`): exit code `0`.
  - `git diff --check`: exit code `0`.
- **Phần chưa kiểm thử:** Kiểm thử E2E live trên trình duyệt với Google Cloud Console thật.
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-AUTH-GOOGLE-02 – Completed – Awaiting Review`.


---

### TASK SHOP-AUTH-GOOGLE-03 – SYNC GOOGLE LOGIN DOCUMENTATION

- **Ngày thực hiện:** 2026-12-08
- **Mục tiêu:** Đồng bộ tài liệu `docs/logingoogle/GOOGLE-LOGIN.md` với implementation bảo mật mới nhất của `SHOP-AUTH-GOOGLE-02`.
- **Files thay đổi:**
  - `docs/logingoogle/GOOGLE-LOGIN.md`
  - `docs/10-Progress-Log2.md`
- **Nội dung đồng bộ:**
  - Thống nhất Sections 3 và 4 trong `GOOGLE-LOGIN.md`: chỉ tự động liên kết Google khi tài khoản SmartShop trùng email có `emailVerified == true` (từ chối `409 ACCOUNT_EMAIL_NOT_VERIFIED` nếu `emailVerified != true`, từ chối `409 GOOGLE_ACCOUNT_MISMATCH` nếu khác `sub`, không ghi đè dữ liệu tài khoản cũ).
  - Đồng bộ đầy đủ các kiểm tra OIDC (`RS256`, JWKS, `iss`, `aud`, `azp`, `exp`, `nonce`, `sub`, `email`, `email_verified == true`) và bổ sung `DefaultGoogleOAuthClientTest.java` vào danh sách file.
  - Giữ nguyên toàn bộ lịch sử triển khai trước đó, hướng dẫn Google Cloud Console / biến môi trường / Redirect URI, và không chứa thông tin nhạy cảm.
- **Kết quả kiểm tra:** `git diff --check` exit code `0`; không sửa code Backend/Frontend/Database.
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-AUTH-GOOGLE-03 – Completed – Awaiting Review`.


---

### TASK SHOP-AUTH-GOOGLE-04 – FINAL DOCUMENTATION CONSISTENCY

- **Ngày thực hiện:** 2026-12-08
- **Mục tiêu:** Rà soát và đồng bộ nhất quán lần cuối cho `docs/logingoogle/GOOGLE-LOGIN.md` (Section 8, 10, 11).
- **Files thay đổi:**
  - `docs/logingoogle/GOOGLE-LOGIN.md`
  - `docs/10-Progress-Log2.md`
- **Nội dung cập nhật:**
  - Section 8: ghi chú rõ kết quả `16 tests` là baseline của `SHOP-AUTH-GOOGLE-01` (kết quả mới nhất `23 tests` ở Section 11), đồng thời phân biệt rõ `403 GOOGLE_EMAIL_NOT_VERIFIED` (email Google chưa xác minh) và `409 ACCOUNT_EMAIL_NOT_VERIFIED` (tài khoản SmartShop chưa xác minh email).
  - Section 10: làm rõ phần code và tài liệu đã hoàn thành, còn live E2E với Google thật vẫn chưa được kiểm thử.
- **Kết quả kiểm tra:** `git diff --check` exit code `0`.
- **Xác nhận Git:** Không commit, không push.
- **Trạng thái:** `SHOP-AUTH-GOOGLE-04 – Completed – Awaiting Review`.


---

### TASK MEDIA-CLEANUP-00 – AUDIT STORAGE & DESIGN SAFE MEDIA CLEANUP

- **Ngày thực hiện:** 2026-12-08
- **Phạm vi kiểm toán:** Toàn bộ module `media` (Cloudflare R2 `S3Client`/`S3Presigner`, `V6__add_media_management.sql`, `MediaService`, `MediaLinkService`, `MediaCleanupService`, `MediaDeleteOutboxService`, `MediaBucketReconciliationService`, 3 scheduled jobs) và tất cả điểm upload/thay thế/xóa/snapshot media ở `user`, `store`, `catalog`, `order`, `returns`, `review`, `social`, `video`, `chat`, `admin` và `frontend/src`.
- **Tài liệu được tạo:** [MEDIA-CLEANUP-ARCHITECTURE.md](docs/media-cleanup/MEDIA-CLEANUP-ARCHITECTURE.md)
- **Phát hiện chính:** Hệ thống đã có nền tảng `media_files` + `media_links` + `media_delete_outbox` + 3 scheduled jobs, nhưng còn các lỗ hổng cần gia cố trước khi bật xóa diện rộng: `CheckoutService` chưa set `snapshot_protected = true` cho `order_items.product_image`, `SocialPostService.deletePost` chưa cascade detach `SOCIAL_COMMENT`, `AdminUserService.softDeleteUser` chưa xử lý `USER_AVATAR`, `StoreService.updateMyStore` chưa detach `STORE_LOGO` legacy, `MediaBucketReconciliationService` chưa đối chiếu `order_items.product_image`/URL legacy, và chưa có Admin Media Storage API/UI.
- **Giới hạn tuân thủ:** Không sửa Java/React source code, không tạo/sửa migration, không xóa R2 object, không sửa `.env`, không commit/push.
- **Trạng thái:** `MEDIA-CLEANUP-00 – Audit Completed – Awaiting Review`.


## 2026-12-20 – TASK ADMIN-PRODUCT-01 – BACKEND AUDIT & DESIGN

- **Trạng thái:** `AWAITING PO REVIEW`
- **Phạm vi:** Audit & Design only (không sửa Java, SQL, React, CSS, test; không tạo Flyway migration; không commit/push Git).
- **Công việc đã làm:**
  - Khảo sát trực tiếp source code trên `main`: `AdminProductController`, `Product`, `ProductVariant`, `ProductImage`, `ProductRepository`, `ProductService`, `AdminReviewModerationController`, `ReviewStatus`, `ReviewModerationAction`, `ReviewModerationLog`, `ReviewModerationService`, `ProductReviewRepository`, `StoreReviewRepository`, `MediaLinkService`, `MediaReferenceSafetyService`, `SecurityConfig`, và các migration `V1`, `V7`, `V8`, `V9`, `V14`, `V25`.
  - Tạo tài liệu thiết kế [ADMIN-PRODUCT-01-AUDIT-DESIGN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-PRODUCT-01-AUDIT-DESIGN.md) gồm: hiện trạng đã xác minh, khác biệt với Master Plan, thiết kế Admin Product APIs (list/detail/status/soft delete/Pin-Priority/logs), thiết kế Admin Review APIs (list/xóa `DELETED`/logs), dự kiến migration `V26`, Media Cleanup & Safety Gate, security/locking/idempotency, Test Matrix và các quyết định còn cần PO duyệt.


## 2026-12-20 – TASK ADMIN-PRODUCT-02A – BACKEND ADMIN PRODUCT & REVIEW MANAGEMENT

- **Trạng thái:** `AWAITING PO REVIEW`
- **Migration mới:** [V26__add_product_admin_pin_priority_and_review_delete.sql](file:///c:/Projects/SmartShop/backend/src/main/resources/db/migration/V26__add_product_admin_pin_priority_and_review_delete.sql) (mở rộng `products` với 5 cột Pin/Priority + index + CHECK + FK; tạo `product_moderation_logs`; thêm `DELETED` vào `reviews.status` & `store_reviews.status`; thêm `ADMIN_DELETE` vào `review_moderation_logs.action`).
- **Admin Product APIs (`/api/v1/admin/products`, `@PreAuthorize("hasRole('ADMIN')")`):**
  - `GET /api/v1/admin/products` (`status`, `storeId`, `categoryId`, `keyword` theo tên/brand/SKU/store, `includeDeleted`, `pinnedOnly`, `sort`: `newest`/`oldest`/`updated`/`priority`, `size <= 50`).
  - `GET /api/v1/admin/products/{id}` (kể cả đã xóa mềm, không lộ token/storageKey).
  - `PUT /api/v1/admin/products/{id}/status` (kèm `reason`, chặn `409 PRODUCT_ALREADY_DELETED`, ghi log `UPDATE_STATUS`).
  - `DELETE /api/v1/admin/products/{id}` (soft delete, reset Pin/Priority, detach `MediaLink(PRODUCT)` qua `detachAllMediaForCascadeCleanup`, giữ nguyên `ProductVariant.status` & legacy `product_images`, ghi log `ADMIN_DELETE_PRODUCT`).
  - `PUT /api/v1/admin/products/{id}/priority` & `POST /api/v1/admin/products/{id}/priority/reset` (chỉ cho `ACTIVE` chưa xóa mềm, chỉ tác động sort public `newest`).
  - `GET /api/v1/admin/products/moderation-logs`.
- **Admin Review APIs (`/api/v1/admin/reviews`, `@PreAuthorize("hasRole('ADMIN')")`):**
  - `GET /api/v1/admin/reviews` (`reviewType=PRODUCT|STORE`, phân trang độc lập tại DB, batch load media/reply/pendingReportCount).
  - `DELETE /api/v1/admin/reviews/{reviewType}/{reviewId}` (chuyển `DELETED`, đóng `ReviewReport` `PENDING` sang `RESOLVED_HIDDEN`, giữ `ReviewReply`, detach `MediaLink` vào Outbox, ghi log `ADMIN_DELETE`).
  - `GET /api/v1/admin/reviews/moderation-logs` (bổ sung `targetAuthorName`).
  - Chặn `HIDE`/`UNHIDE`/`RESOLVE_REPORT_HIDE` trên review `DELETED` (`409 REVIEW_ALREADY_DELETED`).
- **Kiểm thử thực tế:**
  - `AdminProductIntegrationTest,AdminReviewIntegrationTest,CatalogIntegrationTest,ProductMetricsIntegrationTest,SellerProductMediaIntegrationTest,AdminReviewModerationControllerIntegrationTest,ReviewModerationServiceIntegrationTest,PublicReviewQueryServiceIntegrationTest`: **36/36 pass** (`BUILD SUCCESS`).
  - Chưa chạy regression riêng cho module Checkout/Order/MediaWorker trong lần này.
  - Không sửa Frontend, không commit/push Git.


## 2026-12-20 – TASK ADMIN-PRODUCT-02B – FRONTEND ADMIN PRODUCT MANAGEMENT (`/admin/products`)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Công việc đã làm:**
  - Tạo [adminProductApi.js](file:///c:/Projects/SmartShop/frontend/src/features/catalog/api/adminProductApi.js) (có `unwrapApiResponse`), [adminProductFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/catalog/utils/adminProductFormatters.js), [useAdminProducts.js](file:///c:/Projects/SmartShop/frontend/src/features/catalog/hooks/useAdminProducts.js).
  - Xây dựng [AdminProductsPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/pages/AdminProductsPage.jsx) cùng các component: `AdminProductFilters`, `AdminProductDetailDialog`, `AdminProductStatusDialog`, `AdminProductPinPriorityDialog`, `AdminProductDeleteDialog`, `AdminProductModerationLogsSection`, `AdminProductPagination`.
  - Tích hợp route `/admin/products` (`ROLE_ADMIN`) trong [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx) và menu `Quản lý Sản phẩm` trong [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js).
  - Tạo [ADMIN-PRODUCT-02B-FRONTEND.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-PRODUCT-02B-FRONTEND.md) và cập nhật [ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-CONTENT-MANAGEMENT-MASTER-PLAN.md).
- **Kiểm thử:** `npm.cmd --prefix frontend run lint` (`oxlint`: 0 errors, 5 pre-existing warnings), `npm.cmd --prefix frontend run build` (`vite build`: `✓ built in 3.94s`), `git diff --check` (exit 0). Chưa chạy kiểm thử trình duyệt/E2E runtime.


## 2026-12-21 – FOLLOW-UP – ADMIN-PRODUCT-02B – FIX STATUS FILTER UX & SOFT-DELETED FILTER

- **Trạng thái:** `AWAITING PO REVIEW`
- **Công việc đã làm:**
  - Backend: bổ sung tham số `deletedOnly` (Boolean) vào `GET /api/v1/admin/products` ([AdminProductController.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/catalog/controller/AdminProductController.java), [AdminProductService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/catalog/service/AdminProductService.java), [ProductRepository.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/catalog/repository/ProductRepository.java)). Khi `deletedOnly=true` chỉ trả sản phẩm `deletedAt IS NOT NULL`; khi `deletedOnly=false` và `includeDeleted=false` luôn loại sản phẩm đã xóa mềm (kể cả khi lọc `status=INACTIVE`).
  - Frontend: bỏ checkbox "Hiển thị sản phẩm đã xóa mềm", chuyển thành option `Đã xóa mềm` (`DELETED` -> `deletedOnly=true`) trong dropdown Trạng thái (`Tất cả trạng thái`, `Đang bán`, `Ngừng bán`, `Đã xóa mềm`); tách `ADMIN_PRODUCT_EDITABLE_STATUS_OPTIONS` cho dialog đổi trạng thái ([adminProductApi.js](file:///c:/Projects/SmartShop/frontend/src/features/catalog/api/adminProductApi.js), [adminProductFormatters.js](file:///c:/Projects/SmartShop/frontend/src/features/catalog/utils/adminProductFormatters.js), [useAdminProducts.js](file:///c:/Projects/SmartShop/frontend/src/features/catalog/hooks/useAdminProducts.js), [AdminProductFilters.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/components/AdminProductFilters.jsx), [AdminProductsPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/pages/AdminProductsPage.jsx), [AdminProductStatusDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/catalog/components/AdminProductStatusDialog.jsx)).
  - Bổ sung assertions cho `deletedOnly=true`, `status=ACTIVE`, `status=INACTIVE`, default all và kết hợp `keyword` trong [AdminProductIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/catalog/AdminProductIntegrationTest.java).
  - Cập nhật [ADMIN-PRODUCT-02B-FRONTEND.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-PRODUCT-02B-FRONTEND.md).
- **Kiểm thử:** `AdminProductIntegrationTest` (4/4 pass, `BUILD SUCCESS`), `npm.cmd --prefix frontend run lint` (0 errors, 5 pre-existing warnings), `npm.cmd --prefix frontend run build` (`✓ built in 2.71s`). Không commit/push Git.


## 2026-12-21 – TASK ADMIN-SOCIAL-UI-REDESIGN – REDESIGN GIAO DIỆN QUẢN LÝ BÀI VIẾT (`/admin/social`)

- **Trạng thái:** `AWAITING PO REVIEW`
- **Công việc đã làm:**
  - Mở rộng layout [AdminSocialModerationPage.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/pages/AdminSocialModerationPage.jsx) lên `max-w-7xl` đồng bộ `/admin/products` và `/admin/videos`.
  - Bổ sung 4 KPI cards dùng dữ liệu thật từ API trong [AdminSocialPostsSection.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostsSection.jsx).
  - Sắp xếp lại [AdminSocialPostFilters.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostFilters.jsx) (đưa tabs trạng thái, số bản ghi/trang, Reset/Refresh lên hàng đầu).
  - Redesign [AdminSocialPostCard.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostCard.jsx) theo dạng horizontal Post Management Card 2 cột (cột trái: badges, tác giả, nội dung, chỉ báo media & thời hạn; cột phải: lưới thống kê 2×2 & nhóm thao tác).
  - Mở rộng [AdminSocialPostDetailDialog.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostDetailDialog.jsx) lên `max-w-5xl`.
  - Tạo [ADMIN-SOCIAL-UI-REDESIGN.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-UI-REDESIGN.md).
- **Kiểm thử:** `npm.cmd --prefix frontend run lint` (0 errors, 5 pre-existing warnings), `npm.cmd --prefix frontend run build` (`✓ built in 2.22s`), `git diff --check` (exit 0). Chưa kiểm thử trình duyệt/E2E runtime. Không sửa Backend, không commit/push Git.


## 2026-12-21 – TASK ADMIN-SOCIAL-MEDIA-PREVIEW – HIỂN THỊ ẢNH/VIDEO TRONG POST CARD

- **Trạng thái:** `AWAITING PO REVIEW`
- **Công việc đã làm:**
  - Backend: bổ sung `mediaPreviews` (tối đa 4 phần tử `SocialPostMediaItem`, sắp xếp `displayOrder ASC, id ASC`) vào [AdminSocialPostSummaryResponse.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/dto/AdminSocialPostSummaryResponse.java) và batch fetch 1 query duy nhất bằng `mediaLinkRepository.findEntityMediaLinksByEntityIds(...)` trong [AdminSocialQueryService.java](file:///c:/Projects/SmartShop/backend/src/main/java/com/smartshop/modules/social/service/AdminSocialQueryService.java) (giữ `mediaCount` thực tế, tránh N+1, không lộ token/storageKey).
  - Frontend: nâng cấp [AdminSocialPostCard.jsx](file:///c:/Projects/SmartShop/frontend/src/features/social/components/AdminSocialPostCard.jsx) hiển thị lưới thumbnail vuông (1/2/3/4 và `+N` khi > 4), ảnh `loading="lazy"`, video `preload="metadata"` không autoplay kèm nút Play & nhãn `VIDEO`, click mở dialog chi tiết, có fallback khi thiếu/lỗi media.
  - Bổ sung test `listPostsReturnsOrderedMediaPreviewsCappedAtFourWithTrueMediaCount` trong [AdminSocialQueryIntegrationTest.java](file:///c:/Projects/SmartShop/backend/src/test/java/com/smartshop/modules/social/AdminSocialQueryIntegrationTest.java).
  - Tạo [ADMIN-SOCIAL-MEDIA-PREVIEW.md](file:///c:/Projects/SmartShop/docs/admin-content-management/ADMIN-SOCIAL-MEDIA-PREVIEW.md).
- **Kiểm thử:** `AdminSocialQueryIntegrationTest` (8/8 pass, `BUILD SUCCESS`), `npm.cmd --prefix frontend run lint` (0 errors, 5 pre-existing warnings), `npm.cmd --prefix frontend run build` (`✓ built in 3.12s`). Chưa kiểm thử trình duyệt/E2E runtime. Không commit/push Git.

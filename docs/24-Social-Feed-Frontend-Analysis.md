# SmartShop – Frontend Social Feed Architecture Audit (`SOCIAL-FE-01`)

- **Phiên bản tài liệu:** 1.0 (05/12/2026)
- **Commit nền khảo sát:** `4f27f75f685478ba56e75491b9208e13181480f8` (`main`)
- **Phạm vi:** Khảo sát kiến trúc Frontend hiện tại và đối chiếu toàn bộ API Social Feed Backend (`SOCIAL-01` đến `SOCIAL-08`) trước khi triển khai UI.

---

## 1. Executive Summary

Frontend SmartShop (`frontend/`) đã được xây dựng hoàn chỉnh theo kiến trúc **Feature-based Modular React + Vite**, có sẵn toàn bộ stack mục tiêu (React 19, Vite 8, Tailwind CSS v4, shadcn/ui `radix-nova`, Lucide React, React Router v7, Axios, TanStack Query v5, React Hook Form + Zod). Các hạ tầng cốt lõi như `AppShell`, `navigationConfig.js`, `ProtectedRoute`, `apiClient` với JWT Bearer interceptor, `MediaUploader`/`useMediaUpload`, `VideoProductPicker`, `GuestLoginPromptDialog`, và luồng Admin Review Moderation đã vận hành ổn định.

**Mức độ sẵn sàng tích hợp Social Feed:** **Cao (gần như sẵn sàng ngay)**, nhưng cần xử lý **4 điểm tích hợp quan trọng** trước hoặc ngay trong giai đoạn đầu implementation:
1. `frontend/src/features/media/utils/mediaValidation.js` chưa có purpose `'SOCIAL_POST'` trong `MEDIA_PURPOSES` và `VIDEO_SUPPORTED_PURPOSES` (trong khi Backend `MediaPurpose.SOCIAL_POST` đã hỗ trợ ảnh ≤ 5MB và video ≤ 50MB).
2. `frontend/src/routes/AppRouter.jsx` cần khai báo route công khai `/feed` và `/feed/posts/:postId` (khớp `sharePath = "/feed/posts/{postId}"` của Backend) ngoài `<ProtectedRoute />` để Guest truy cập được; đồng thời lưu ý `/products/:id` hiện đang nằm trong `<ProtectedRoute />` (nếu Guest bấm vào product tag từ `/feed` sẽ bị redirect `/login` trừ khi mở public hoặc có xử lý phù hợp).
3. `frontend/src/components/ui/` hiện mới cài 7 primitives (`alert`, `badge`, `button`, `card`, `input`, `label`, `skeleton`); các modal/dialog đang dùng custom Tailwind modal (`GuestLoginPromptDialog`, `DeleteVideoDialog`, `AdminReviewModerationDialog`).
4. `MediaController` yêu cầu đăng nhập cho `POST /api/v1/media/upload` (khi `actorUserId == null` sẽ trả `401`) và cần kiểm tra giới hạn rule trong `SecurityConfig.java` nếu cần (hiện `anyRequest().authenticated()` đã yêu cầu xác thực).

---

## 2. Current Frontend Architecture

### 2.1. Tech Stack thực tế (từ `frontend/package.json` & cấu hình)

| Công nghệ mục tiêu | Trạng thái | Phiên bản thực tế (`package.json`) | Ghi chú |
|---|---|---|---|
| ReactJS | Đã có | `react` `^19.3.1`, `react-dom` `^19.3.1` | Entry: `src/main.jsx`, `src/App.jsx` |
| Vite | Đã có | `vite` `^8.4.0`, `@vitejs/plugin-react` `^6.3.0` | `vite.config.js` (alias `@` -> `./src`, proxy `/api` -> `http://localhost:8080`) |
| Tailwind CSS | Đã có | `tailwindcss` `^4.3.5`, `@tailwindcss/vite` `^4.3.5`, `tw-animate-css` `^1.4.0` | CSS-first config trong `src/index.css` |
| shadcn/ui | Đã có (một phần) | `shadcn` `^4.23.1`, `radix-ui` `^1.8.1`, `class-variance-authority` `^0.7.1`, `cn` `^0.5.2` | `components.json` (`style: radix-nova`, `tsx: false`, `rsc: false`). Mới cài 7 UI primitives |
| Lucide React | Đã có | `lucide-react` `^1.82.0` | Dùng nhất quán ở layout và các feature |
| React Router | Đã có | `react-router-dom` `^7.18.7` | `BrowserRouter`, `Routes`, `ProtectedRoute`, `PublicOnlyRoute` |
| Axios | Đã có | `axios` `^1.21.1` | `src/services/apiClient.js` (`baseURL: import.meta.env.VITE_API_BASE_URL \|\| '/api/v1'`) |
| TanStack Query | Đã có | `@tanstack/react-query` `^5.108.4` | `QueryClient` cấu hình trong `src/App.jsx` (`refetchOnWindowFocus: false`) |
| React Hook Form + Zod | Đã có | `react-hook-form` `^7.92.0`, `@hookform/resolvers` `^7.0.9`, `zod` `^4.6.7` | Đã cài sẵn, sẵn sàng dùng cho form Create/Edit Post & Report |
| Khác | Đã có | `framer-motion` `^14.14.0`, `react-markdown` `^10.1.0`, `remark-gfm` `^4.0.1`, `oxlint` `^1.94.0` | Lint bằng `npm run lint` (`oxlint`) |

### 2.2. Cấu trúc thư mục `frontend/src/`

```text
frontend/src/
├── App.jsx                         # QueryClientProvider, AuthProvider, MotionConfig, AppRouter
├── main.jsx
├── index.css                       # Tailwind v4 tokens & base styles
├── components/
│   ├── layout/                     # AppShell.jsx, AuthLayout.jsx, MobileNavDrawer.jsx, navigationConfig.js
│   └── ui/                         # alert, badge, button, card, input, label, skeleton
├── features/                       # 17 modules: address, admin, ai, auth, cart, catalog, chat,
│                                   # checkout, media, order, orders, payment, products, returns,
│                                   # review, seller, store, video, voucher
├── hooks/useAuth.js
├── lib/                            # tokenStorage.js, utils.js
├── routes/                         # AppRouter.jsx, ProtectedRoute.jsx, PublicOnlyRoute.jsx
├── services/apiClient.js           # Axios instance + interceptors + normalizeApiError
└── stores/                         # authContext.jsx, authContextObject.js
```

### 2.3. Authentication & Authorization (`authContext.jsx`, `tokenStorage.js`, `apiClient.js`, `ProtectedRoute.jsx`)

- **Lưu & gửi token:** `tokenStorage.js` lưu JWT tại `window.localStorage` với key `smartshop_access_token`. `apiClient` request interceptor tự động đính kèm header `Authorization: Bearer <token>` nếu có token. (Giữ nguyên cơ chế hiện có của SmartShop; không cần tự thay đổi cơ chế lưu token trong phạm vi Social Feed, nhưng cần lưu ý rủi ro XSS khi render nội dung user-generated — tuyệt đối không dùng `dangerouslySetInnerHTML`, chỉ render plain text).
- **Lấy user & xác định role:** `AuthProvider` gọi `GET /api/v1/users/me` (`['auth', 'me', token]`, `staleTime: 5 phút`). `user.roles` là mảng tên role (`'CUSTOMER'`, `'SELLER'`, `'ADMIN'`).
- **Xử lý 401 / 403:**
  - `apiClient` response interceptor chỉ xóa token và gọi `unauthorizedHandler()` (`clearSession`) khi `status === 401` kèm `hadAuthHeader === true` và `(errorCode === 'UNAUTHORIZED' || requestUrl.includes('/users/me'))`.
  - Lỗi được chuẩn hóa qua `normalizeApiError(error)` thành `{ status, errorCode, message, fieldErrors }`.
- **ProtectedRoute & Guest:**
  - `<ProtectedRoute allowedRoles={[...]} />` redirect `/login` nếu `!isAuthenticated`, redirect `/account` nếu thiếu role.
  - Guest xem các route công khai đặt ngoài `<ProtectedRoute />` (như `/videos`, `/videos/:videoId`). Khi Guest bấm hành động cần đăng nhập (như Like/Comment/Create Post/Report), pattern hiện tại của `video` hiển thị `GuestLoginPromptDialog` và điều hướng `/login` kèm `state: { from: location }`.

### 2.4. Server State & Pagination Conventions

- **Pattern từ `useVideos.js` & `AdminReviewModerationPage.jsx`:**
  - Query keys phân cấp theo module (`videoKeys`, `socialKeys`), dùng `keepPreviousData` cho pagination bảng/trang số hoặc `useInfiniteQuery` cho feed.
  - `ApiResponse<T>` từ Backend luôn bọc `{ success, message, errorCode, data, errors }`; API layer trả `res.data`, hook unwrap `res.data.data` (tức `Page<T>` gồm `content`, `totalElements`, `totalPages`, `number`, `size`, `first`, `last`).
  - Mutation cập nhật UI bằng `queryClient.setQueriesData` (optimistic/patch cache) hoặc `invalidateQueries`.

---

## 3. Existing Components Reuse Matrix

| Thành phần | Vị trí | Chức năng hiện tại | Khả năng tái sử dụng cho Social Feed |
|---|---|---|---|
| `AppShell` | `src/components/layout/AppShell.jsx` | Shell chính có sidebar + topbar + mobile drawer | **Tái sử dụng ngay** |
| `navigationConfig.js` | `src/components/layout/navigationConfig.js` | Sinh menu theo role (`Khám phá`, `Quản trị`, ...) | **Mở rộng** thêm link `/feed`, `/feed/me`, `/feed/create`, `/admin/social` |
| `ProtectedRoute` | `src/routes/ProtectedRoute.jsx` | Bảo vệ route theo `allowedRoles` | **Tái sử dụng ngay** cho `/feed/me`, `/feed/create`, `/admin/social` |
| `apiClient` & `normalizeApiError` | `src/services/apiClient.js` | Axios + JWT + chuẩn hóa lỗi `{ status, errorCode, message, fieldErrors }` | **Tái sử dụng ngay** |
| `useMediaUpload` & `MediaUploader` | `src/features/media/hooks/useMediaUpload.js`, `components/MediaUploader.jsx` | Upload multipart `/media/upload` kèm progress, abort, validation | **Mở rộng** `mediaValidation.js` thêm `SOCIAL_POST` (ảnh + video ≤ 50MB) |
| `VideoProductPicker` | `src/features/video/components/VideoProductPicker.jsx` | Tìm kiếm sản phẩm public (`/products/search`, debounce 300ms) | **Tái sử dụng pattern / Mở rộng** thành multi-select tối đa 5 sản phẩm cho Social |
| `GuestLoginPromptDialog` | `src/features/video/components/GuestLoginPromptDialog.jsx` | Modal nhắc Guest đăng nhập khi tương tác | **Tái sử dụng ngay** (hoặc chuyển sang `components/common/` nếu muốn dùng chung) |
| `DeleteVideoDialog` | `src/features/video/components/DeleteVideoDialog.jsx` | Dialog xác nhận xóa | **Tái sử dụng pattern** cho xác nhận xóa bài viết / comment |
| `AdminReviewReportCard` / `Dialog` / `ReviewPagination` | `src/features/review/components/` | UI kiểm duyệt report & phân trang Admin | **Tái sử dụng pattern** cho Admin Social Moderation |
| `ui/*` (`alert`, `badge`, `button`, `card`, `input`, `label`, `skeleton`) | `src/components/ui/` | Các primitives shadcn/ui cơ bản | **Tái sử dụng ngay**; tạo thêm `Textarea` / modal wrapper nhẹ khi cần |

---

## 4. Social API Inventory (Đã xác minh từ Backend)

Tất cả endpoint trả về `ApiResponse<T>` (`{ success, message, errorCode, data, errors }`). Mọi actor ID lấy từ JWT (`@AuthenticationPrincipal CustomUserDetails`).

| Nhóm | Method & Endpoint | Request Params / Body | Response `data` DTO | Quyền / Guest | Lỗi nghiệp vụ chính |
|---|---|---|---|---|---|
| **Feed** | `GET /api/v1/social/feed` | Query: `page` (def `0`, `>=0`), `size` (def `10`, `1..20`), `sort` (`RANKED` \| `LATEST`, def `RANKED`), `authorUserId` (opt) | `Page<SocialPostResponse>` | `permitAll` (Guest OK; Auth có thêm `myReaction`) | `400 INVALID_PAGE`, `INVALID_PAGE_SIZE`, `INVALID_FEED_SORT` |
| **Post Detail** | `GET /api/v1/social/posts/{postId}` | Path: `postId` | `SocialPostResponse` | `permitAll` (Guest OK) | `404 POST_NOT_FOUND` (nếu `HIDDEN`/`DELETED`) |
| **My Posts** | `GET /api/v1/social/posts/me` | Query: `page` (def `0`), `size` (def `10`, `1..20`) | `Page<SocialPostResponse>` (`PUBLISHED` + `HIDDEN`) | `CUSTOMER`, `SELLER`, `ADMIN` (Guest: 401) | `400 INVALID_PAGE`, `INVALID_PAGE_SIZE` |
| **Create Post** | `POST /api/v1/social/posts` | Body: `{ content, mediaIds?, productIds? }` (`mediaIds` ≤ 5, `productIds` ≤ 5) | `SocialPostResponse` (`201 Created`) | `CUSTOMER`, `SELLER`, `ADMIN` | `400 POST_EMPTY_CONTENT`, `POST_CONTENT_TOO_LONG`, `MEDIA_*`, `DUPLICATE_PRODUCT_TAG`, `PRODUCT_TAG_LIMIT_EXCEEDED`; `404 PRODUCT_NOT_FOUND` |
| **Update Post** | `PUT /api/v1/social/posts/{postId}` | Body: `{ content, mediaIds?, productIds? }` (`null` giữ nguyên, `[]` gỡ hết) | `SocialPostResponse` (`200 OK`) | Tác giả (`CUSTOMER`/`SELLER`/`ADMIN`) | `403 ACCESS_DENIED`, `404 POST_NOT_FOUND`, `PRODUCT_NOT_FOUND`, `400` validation |
| **Delete Post** | `DELETE /api/v1/social/posts/{postId}` | Path: `postId` | `null` (`200 OK`) | Tác giả | `403 ACCESS_DENIED`, `404 POST_NOT_FOUND` |
| **Media Upload** | `POST /api/v1/media/upload` | Multipart: `file`, `purpose=SOCIAL_POST` | `MediaUploadResponse` (`201 Created`: `mediaId`, `publicUrl`, `mediaType`, `status=PENDING_ATTACH`) | Authenticated (Guest: 401) | Ảnh ≤ 5MB (`jpg/png/webp`), Video ≤ 50MB (`mp4/webm`); Social Post tối đa 5 media (tối đa 5 ảnh, 1 video) |
| **Reaction** | `PUT /api/v1/social/posts/{postId}/reaction` | Body: `{ reactionType }` (`LIKE`\|`LOVE`\|`HAHA`\|`WOW`\|`SAD`\|`ANGRY`) | `SocialReactionSummaryResponse` (`postId`, `myReaction`, `reactionCount`, `reactionBreakdown`) | `CUSTOMER`, `SELLER`, `ADMIN` | `400 INVALID_REACTION_TYPE`, `404 POST_NOT_FOUND` |
| **Unreact** | `DELETE /api/v1/social/posts/{postId}/reaction` | Path: `postId` | `SocialReactionSummaryResponse` | `CUSTOMER`, `SELLER`, `ADMIN` | `404 POST_NOT_FOUND` |
| **Root Comments** | `GET /api/v1/social/posts/{postId}/comments` | Query: `page` (def `0`), `size` (def `10`, `1..20`), `replyLimit` (def `2`, `0..5`) | `Page<SocialCommentNodeResponse>` (`directReplyCount`, `hasMoreReplies`, `replies[]`) | `permitAll` (Guest OK) | `400 INVALID_PAGE`, `INVALID_PAGE_SIZE`, `INVALID_REPLY_LIMIT`; `404 POST_NOT_FOUND` |
| **Replies** | `GET /api/v1/social/comments/{commentId}/replies` | Query: `page` (def `0`), `size` (def `10`, `1..20`) | `Page<SocialCommentNodeResponse>` (`replies: []`) | `permitAll` (Guest OK) | `404 COMMENT_NOT_FOUND` |
| **Create Comment** | `POST /api/v1/social/posts/{postId}/comments` | Body: `{ content, parentCommentId? }` (max 2000) | `SocialCommentNodeResponse` (`201 Created`) | `CUSTOMER`, `SELLER`, `ADMIN` | `400 COMMENT_EMPTY`, `COMMENT_TOO_LONG`; `404 POST_NOT_FOUND`, `COMMENT_NOT_FOUND` |
| **Update Comment** | `PUT /api/v1/social/comments/{commentId}` | Body: `{ content }` | `SocialCommentNodeResponse` (`200 OK`) | Tác giả | `403 ACCESS_DENIED`, `404 COMMENT_NOT_FOUND`, `400 COMMENT_EMPTY`/`TOO_LONG` |
| **Delete Comment** | `DELETE /api/v1/social/comments/{commentId}` | Path: `commentId` | `null` (`200 OK`) | Tác giả | `403 ACCESS_DENIED`, `404 COMMENT_NOT_FOUND` |
| **Share** | `POST /api/v1/social/posts/{postId}/shares` | Body opt: `{ channel?: "INTERNAL_LINK" }` | `SocialShareResponse` (`postId`, `shareCount`, `sharePath`) | `CUSTOMER`, `SELLER`, `ADMIN` | `400 INVALID_SHARE_CHANNEL`, `404 POST_NOT_FOUND` |
| **Create Report** | `POST /api/v1/social/reports` | Body: `{ targetType: "POST"\|"COMMENT", targetId, reasonCode, reasonDetail? }` | `SocialReportResponse` (`201 Created`) | `CUSTOMER`, `SELLER`, `ADMIN` | `400 CANNOT_REPORT_OWN_CONTENT`, `REPORT_REASON_DETAIL_TOO_LONG`; `409 DUPLICATE_REPORT`; `404` target |
| **Admin Reports** | `GET /api/v1/admin/social/reports` | Query: `status?` (`PENDING`\|`RESOLVED_HIDDEN`\|`DISMISSED`), `page` (def `0`), `size` (def `20`, `1..50`) | `Page<AdminSocialReportResponse>` (có `targetPreview`) | `ADMIN` (Non-admin: 403) | `400 INVALID_PAGE`, `INVALID_PAGE_SIZE` |
| **Handle Report** | `POST /api/v1/admin/social/reports/{reportId}/handle` | Body: `{ action: "RESOLVE_HIDE"\|"DISMISS", note? }` | `SocialReportResponse` (`200 OK`) | `ADMIN` | `409 REPORT_ALREADY_HANDLED`, `POST_ALREADY_DELETED`, `COMMENT_ALREADY_DELETED`; `400 MODERATION_NOTE_TOO_LONG` |
| **Moderate Post** | `POST /api/v1/admin/social/posts/{postId}/moderate` | Body: `{ action: "HIDE"\|"RESTORE", reason? }` | `SocialModerationLogResponse` | `ADMIN` | `409 POST_ALREADY_DELETED`, `POST_ALREADY_HIDDEN`, `POST_NOT_HIDDEN` |
| **Moderate Comment** | `POST /api/v1/admin/social/comments/{commentId}/moderate` | Body: `{ action: "HIDE"\|"RESTORE", reason? }` | `SocialModerationLogResponse` | `ADMIN` | `409 COMMENT_ALREADY_DELETED`, `COMMENT_ALREADY_HIDDEN`, `COMMENT_NOT_HIDDEN`, `ANCESTOR_COMMENT_NOT_VISIBLE` |
| **Moderation Logs** | `GET /api/v1/admin/social/moderation-logs` | Query: `targetType?`, `targetId?`, `actorUserId?`, `page` (def `0`), `size` (def `20`, `1..50`) | `Page<SocialModerationLogResponse>` | `ADMIN` | `400 INVALID_PAGE`, `INVALID_PAGE_SIZE` |

---

## 5. Frontend Social Feed Requirements

1. **Social Feed & Post Detail (`/feed`, `/feed/posts/:postId`, `/feed/me`)**:
   - Chuyển đổi chế độ `RANKED` (mặc định) / `LATEST`, lọc theo `authorUserId` (khi bấm vào tên/avatar tác giả).
   - `SocialPostCard`: thông tin tác giả, badge trạng thái `HIDDEN` ở `/feed/me`, nội dung text, `MediaViewer` (grid ảnh + video player), `ReactionBar` (6 loại `LIKE/LOVE/HAHA/WOW/SAD/ANGRY`, breakdown count, optimistic/cache update), `ProductTagList` (hiển thị giá `minPrice`, ảnh, badge "Ngừng kinh doanh" khi `available = false`), `ShareButton` (gọi `POST /shares` + copy link `/feed/posts/{postId}`), nút `Report` (nếu không phải tác giả) & menu `Sửa`/`Xóa` (nếu là tác giả).
   - Pagination / Load More theo `Page<SocialPostResponse>` (dedup theo `post.id` khi nối trang `RANKED`).
2. **Create / Edit Post (`/feed/create`, `/feed/posts/:postId/edit` hoặc modal/page)**:
   - Form React Hook Form + Zod: `content` (≤ 5000 ký tự), upload tối đa 5 media (`purpose = SOCIAL_POST`, tối đa 5 ảnh, tối đa 1 video ≤ 50MB, hiển thị progress và preview), chọn tối đa 5 sản phẩm public qua `/products/search` (`GET /api/v1/products/search`).
   - Khi Edit: giữ nguyên thứ tự media & product tags hiện tại, gửi diff `mediaIds` và `productIds` khi lưu.
3. **Nested Comment & Reply (`SocialCommentsPanel` + đệ quy `CommentNode`)**:
   - Tải root comments (`replyLimit = 2`), hiển thị preview replies và nút "Xem thêm X phản hồi" gọi `GET /comments/{commentId}/replies` theo từng cấp (hỗ trợ độ sâu không giới hạn).
   - Tạo comment/reply (Guest bật `GuestLoginPromptDialog`), sửa comment chính chủ (hiển thị nhãn "Đã chỉnh sửa" khi `editedAt != null`), xóa comment (xác nhận trước khi xóa subtree), nút Report comment của người khác.
4. **Admin Social Moderation (`/admin/social`)**:
   - Tab **Báo cáo (`Reports`)**: lọc `PENDING` / `RESOLVED_HIDDEN` / `DISMISSED` / Tất cả, hiển thị `targetPreview` (`authorName`, `contentPreview`, `targetStatus`, `deleted`), nút `Xử lý & Ẩn` (`RESOLVE_HIDE`) / `Bác bỏ` (`DISMISS`), và thao tác `HIDE`/`RESTORE` trực tiếp trên `POST`/`COMMENT`.
   - Tab **Nhật ký kiểm duyệt (`Moderation Logs`)**: bảng/danh sách phân trang, lọc `targetType`, `targetId`, hiển thị `action`, `statusBefore -> statusAfter`, `reason`, `createdAt`.

---

## 6. API Integration Gap Analysis

| Hạng mục | Trạng thái | Chi tiết & Hướng xử lý |
|---|---|---|
| Social Backend APIs (`SOCIAL-01`..`08`) | **Sẵn sàng 100%** | Toàn bộ endpoint, DTO, validation, errorCode, pagination, `targetPreview` đã có |
| `mediaValidation.js` thiếu `SOCIAL_POST` | **Cần bổ sung FE** | Thêm `'SOCIAL_POST'` vào `MEDIA_PURPOSES` và `VIDEO_SUPPORTED_PURPOSES` trong `src/features/media/utils/mediaValidation.js` |
| Guest truy cập `/products/:id` từ Product Tag | **Cần làm rõ / chú ý** | Trong `AppRouter.jsx`, `/products/:id` hiện nằm trong `<ProtectedRoute />`. Nếu Guest xem `/feed` và bấm vào sản phẩm gắn thẻ sẽ bị chuyển sang `/login` (hoặc cần quyết định mở public `/products/:id` ở task riêng) |
| Xử lý `HIDDEN`/`DELETED` khi mở `/feed/posts/:postId` | **Sẵn sàng** | API detail trả `404 POST_NOT_FOUND`; FE cần màn hình empty/not-found thân thiện kèm link quay lại `/feed` |
| `POST /api/v1/social/posts` khi user là Guest | **Sẵn sàng** | FE chặn mở form qua `ProtectedRoute` + `GuestLoginPromptDialog` trên feed |

---

## 7. Proposed Frontend Architecture

Tạo feature module `frontend/src/features/social/` theo đúng convention của `video/` và `review/`:

```text
frontend/src/features/social/
├── api/
│   ├── socialApi.js                # Feed, Post CRUD, Reaction, Comment, Share, Report
│   └── adminSocialApi.js           # Admin reports, handle, direct moderate, moderation logs
├── hooks/
│   ├── useSocialFeed.js            # useInfiniteQuery/useQuery cho feed, detail, myPosts + mutations
│   ├── useSocialComments.js        # Root comments + paginated replies + create/update/delete
│   └── useAdminSocialModeration.js # Admin reports, handle, moderate post/comment, logs
├── components/
│   ├── SocialPostCard.jsx
│   ├── SocialPostMediaGrid.jsx
│   ├── SocialReactionBar.jsx
│   ├── SocialProductTags.jsx
│   ├── SocialCommentsSection.jsx
│   ├── SocialCommentNode.jsx       # Render đệ quy + lazy load replies phân trang
│   ├── SocialPostForm.jsx          # Dùng chung cho Create & Edit (RHF + Zod)
│   ├── SocialProductMultiPicker.jsx# Chọn tối đa 5 sản phẩm qua catalogApi.searchPublicProducts
│   ├── SocialReportDialog.jsx
│   └── AdminSocialReportCard.jsx
├── pages/
│   ├── SocialFeedPage.jsx          # /feed (Public)
│   ├── SocialPostDetailPage.jsx    # /feed/posts/:postId (Public)
│   ├── MySocialPostsPage.jsx       # /feed/me (CUSTOMER, SELLER, ADMIN)
│   ├── SocialPostFormPage.jsx      # /feed/create & /feed/posts/:postId/edit
│   └── AdminSocialModerationPage.jsx # /admin/social (ADMIN)
└── utils/
    └── socialFormatters.js         # Map errorCode -> tiếng Việt, format relative time, reaction icons
```

---

## 8. Implementation Roadmap

1. **SOCIAL-FE-02 — Foundation, API Client, Validation & Routing**:
   - Bổ sung `'SOCIAL_POST'` vào `mediaValidation.js`.
   - Tạo `socialApi.js`, `adminSocialApi.js`, `socialFormatters.js`.
   - Khai báo routes `/feed`, `/feed/posts/:postId`, `/feed/me`, `/feed/create`, `/feed/posts/:postId/edit`, `/admin/social` trong `AppRouter.jsx` và `navigationConfig.js`.
   - *Tiêu chí:* `npm run lint` & `npm run build` pass, điều hướng đúng quyền Guest/User/Admin.
2. **SOCIAL-FE-03 — Public Feed, Post Detail & My Posts**:
   - Triển khai `SocialFeedPage`, `SocialPostDetailPage`, `MySocialPostsPage`, `SocialPostCard`, `SocialPostMediaGrid`, `SocialReactionBar`, `SocialProductTags`, chuyển đổi `RANKED`/`LATEST`, lọc `authorUserId`, Share link `/feed/posts/{postId}`.
   - *Tiêu chí:* Guest xem được feed/detail; Auth thấy `myReaction`, react/unreact/share cập nhật đúng cache & counter.
3. **SOCIAL-FE-04 — Create & Edit Post (Media + Product Tagging)**:
   - Triển khai `SocialPostFormPage`, `SocialPostForm` (RHF + Zod), `SocialProductMultiPicker` (max 5), tích hợp `useMediaUpload` (`purpose = SOCIAL_POST`, max 5 media, max 1 video 50MB).
   - *Tiêu chí:* Tạo/sửa/xóa bài viết, giữ nguyên thứ tự media & productIds khi edit, hiển thị lỗi backend rõ ràng.
4. **SOCIAL-FE-05 — Nested Comments & Replies**:
   - Triển khai `SocialCommentsSection` & `SocialCommentNode` đệ quy, phân trang root & replies ở mọi độ sâu, tạo/sửa/xóa comment.
   - *Tiêu chí:* Xem replies nhiều tầng, đếm `directReplyCount`/`commentCount` khớp Backend.
5. **SOCIAL-FE-06 — User Report & Admin Moderation Dashboard**:
   - Triển khai `SocialReportDialog` (User report Post/Comment) và `AdminSocialModerationPage` (danh sách report có `targetPreview`, `RESOLVE_HIDE`/`DISMISS`, direct `HIDE`/`RESTORE` post/comment, tab Moderation Logs).
   - *Tiêu chí:* Đủ luồng report, ẩn/khôi phục batch comment, xem logs phân trang và lọc.

---

## 9. Risks and Recommendations

- **Offset Pagination trên `RANKED` Feed:** Điểm bài viết thay đổi liên tục có thể gây trùng item khi load trang tiếp theo; Frontend cần deduplicate theo `post.id` khi ghép các trang `useInfiniteQuery`.
- **Upload video 50MB:** `mediaApi.uploadMedia` đã đặt `timeout: 300000` (5 phút), nhưng form tạo bài viết phải khóa nút Submit trong lúc đang upload media để tránh gửi thiếu `mediaIds` hoặc gửi `PENDING_ATTACH` chưa hoàn tất.
- **Bảo mật nội dung UGC & Token:** Tiếp tục dùng cơ chế `tokenStorage` hiện tại, nhưng tuyệt đối chỉ render `post.content` và `comment.content` dạng plain text (không dùng `dangerouslySetInnerHTML` hoặc HTML parser).
- **Lỗi `ANCESTOR_COMMENT_NOT_VISIBLE`:** Trên UI Admin Moderation, khi `RESTORE` comment con thất bại với `409 ANCESTOR_COMMENT_NOT_VISIBLE`, cần hiển thị thông báo rõ ràng hướng dẫn Admin khôi phục comment cha trước.

---

## 10. Conclusion

Frontend SmartShop **đã sẵn sàng** để bắt đầu triển khai Social Feed theo lộ trình `SOCIAL-FE-02` đến `SOCIAL-FE-06`. Các thư viện lõi (React 19, TanStack Query, React Hook Form, Zod, Axios, Tailwind v4, shadcn/ui, Lucide) và hạ tầng upload/catalog/auth đều đã có sẵn. Chỉ cần bổ sung `'SOCIAL_POST'` vào `mediaValidation.js` và thống nhất một điểm nhỏ về hành vi khi Guest bấm vào Product Tag (`/products/:id` hiện đang đặt trong `<ProtectedRoute />`) là có thể triển khai mượt mà mà không cần thay đổi Backend.

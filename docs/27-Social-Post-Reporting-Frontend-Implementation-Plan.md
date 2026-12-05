# SOCIAL-FE-06.4 – Audit Post Reporting & Frontend Implementation Plan

- **Project:** SmartShop
- **Module:** Social Feed – Post Reporting UI (`SOCIAL-FE-06`)
- **Date:** 2026-12-05
- **Status:** Analysis completed – awaiting project owner review

---

## 1. Executive Summary

Comment reporting (`SOCIAL-FE-06.1`–`06.3`) established a reusable `SocialReportDialog` (`frontend/src/features/social/components/SocialReportDialog.jsx`) and `useCreateSocialReportMutation` (`frontend/src/features/social/hooks/useSocialComments.js`). This audit verifies that the backend `POST /api/v1/social/reports` endpoint fully supports `targetType: "POST"`, identifies `SocialPostHeader`'s existing `MoreHorizontal` (`Tùy chọn bài viết`) menu as the cleanest UI entry point for non-owner post reporting, and defines how to wire one page-level `SocialReportDialog` on `SocialFeedPage` and `SocialPostDetailPage` (while keeping `MySocialPostsPage` free of reporting).

---

## 2. Verified Backend API Contract (`targetType: "POST"`)

Verified directly against:
- `backend/src/main/java/com/smartshop/modules/social/controller/SocialInteractionController.java`
- `backend/src/main/java/com/smartshop/modules/social/service/SocialModerationService.java` (lines 77–146)
- `backend/src/main/java/com/smartshop/modules/social/dto/CreateSocialReportRequest.java`
- `backend/src/main/java/com/smartshop/modules/social/dto/SocialReportResponse.java`
- `backend/src/main/java/com/smartshop/modules/social/entity/SocialReportReasonCode.java`
- `backend/src/main/java/com/smartshop/modules/social/entity/SocialReport.java`
- `backend/src/main/java/com/smartshop/security/SecurityConfig.java` (line 86)
- `backend/src/test/java/com/smartshop/modules/social/SocialModerationIntegrationTest.java` (lines 189–305, 713–747)

### 2.1. Endpoint, Auth & Payload
- **Endpoint:** `POST /api/v1/social/reports` (`201 Created`, `ApiResponse<SocialReportResponse>`).
- **Authorization:** `hasAnyRole("CUSTOMER", "SELLER", "ADMIN")` (unauthenticated → `401 UNAUTHORIZED`).
- **Payload:**
  ```json
  {
    "targetType": "POST",
    "targetId": 42,
    "reasonCode": "SCAM",
    "reasonDetail": "Optional trimmed detail <= 1000 chars"
  }
  ```
- **Reason Codes:** `SPAM`, `FALSE_ADVERTISING`, `SCAM`, `OFFENSIVE`, `IP_VIOLATION`, `OTHER` (`reasonDetail` optional for all, including `OTHER`).

### 2.2. Exact `POST` vs `COMMENT` Behavior & Error Codes
- **Target lookup & locking:**
  - For `targetType == POST`, `SocialModerationService.createReport()` locks `social_posts FOR UPDATE` directly and requires `p.getStatus() == SocialPostStatus.PUBLISHED && p.getDeletedAt() == null`.
  - Missing, `HIDDEN`, or `DELETED` posts throw `404 Not Found` with **`POST_NOT_FOUND`** (whereas comment reporting throws `COMMENT_NOT_FOUND`).
- **Self-report prevention:** `targetAuthorUserId.equals(actorUserId)` → `400 Bad Request` (`CANNOT_REPORT_OWN_CONTENT`).
- **Duplicate report prevention:** Unique constraint `uk_social_report_unique_reporter (target_type, target_id, reporter_user_id)` + `lockExistingReportId` → `409 Conflict` (`DUPLICATE_REPORT`).
- **Detail validation:** Trimmed `reasonDetail.length() > 1000` → `400 Bad Request` (`REPORT_REASON_DETAIL_TOO_LONG`).

---

## 3. Current Frontend Architecture & Integration Points

1. **`SocialReportDialog.jsx` (Reusable without modification):**
   - Already checks `targetType === 'POST' ? 'Báo cáo bài viết' : 'Báo cáo bình luận'`, handles `target = { targetType: 'POST', targetId, authorName, contentPreview }`, enforces reason selection, optional 1,000-char detail, pending lock, focus trap/restore, and `mapSocialErrorMessage`.
   - **Important detail for media-only posts:** A SmartShop Social post may have `content: null` or `""` when it only has media. `SocialReportDialog` already conditionally renders `contentPreview` only when truthy (`{contentPreview && ...}`). Passing `post.content || ''` works cleanly; optionally we can pass `'Bài viết đính kèm ảnh/video'` or `''` when `post.content` is empty.
2. **`useCreateSocialReportMutation()` & `socialApi.createReport()`:**
   - Both already accept `targetType` and require zero changes.
3. **`socialFormatters.js`:**
   - Already maps `POST_NOT_FOUND`, `CANNOT_REPORT_OWN_CONTENT`, `DUPLICATE_REPORT`, `REPORT_REASON_DETAIL_TOO_LONG`, `UNAUTHORIZED`, and `ACCESS_DENIED`.
4. **`SocialPostHeader.jsx` & `SocialPostCard.jsx`:**
   - `SocialPostHeader` currently renders the `MoreHorizontal` (`Tùy chọn bài viết`) dropdown only when `{isOwner && (...)}` (showing `"Chỉnh sửa bài viết"`).
   - `SocialPostCard` computes `isOwner = Boolean(currentUserId) && Boolean(post?.author?.id) && String(currentUserId) === String(post.author.id)` and already receives `isAuthenticated`.
5. **Page Scope:**
   - **`SocialFeedPage.jsx`:** Public feed with multiple `SocialPostCard` items → **expose post reporting** via one page-level `reportTarget` state and one `<SocialReportDialog />`.
   - **`SocialPostDetailPage.jsx`:** Single `SocialPostCard` + `SocialCommentsSection` → **reuse the exact same page-level `reportTarget` state and single `<SocialReportDialog />`** for both `onReportPost` and `onReportComment`!
   - **`MySocialPostsPage.jsx`:** Shows only the current user's own posts → **do not pass `onReportPost`** (no reporting exposed).

---

## 4. Proposed UX & Component Flow

1. **Menu Visibility (`SocialPostHeader.jsx`):**
   - Compute `canReport = Boolean(isAuthenticated && !isOwner && onReportPost)`.
   - Render the `MoreHorizontal` options button whenever `isOwner || canReport`.
   - Inside the popover menu:
     - When `isOwner`: render `"Chỉnh sửa bài viết"` (`Link` to `/feed/posts/${post.id}/edit`).
     - When `canReport`: render `"Báo cáo bài viết"` (`button` with `Flag` icon) that closes the menu (`setMenuOpen(false)`) and calls `onReportPost(post)`.
   - Guests (`!isAuthenticated`) never see the options menu; owners never see `"Báo cáo bài viết"` on their own posts.
2. **Prop Threading (`SocialPostCard.jsx`):**
   - Add optional `onReportPost` prop to `SocialPostCard` and pass `isAuthenticated={isAuthenticated}` and `onReportPost={onReportPost}` to `SocialPostHeader`.
3. **Page-Level Dialog (`SocialFeedPage.jsx` & `SocialPostDetailPage.jsx`):**
   - **Feed page:** Add `const [reportTarget, setReportTarget] = useState(null)` and `handleReportPost(post)` setting `{ targetType: 'POST', targetId: post.id, authorName: post.author?.fullName || 'Người dùng SmartShop', contentPreview: post.content || '' }`, render one `<SocialReportDialog />` at the bottom of `SocialFeedPage`.
   - **Detail page:** Reuse the existing `reportTarget` state and single `<SocialReportDialog />` already wired in `SocialPostDetailPage.jsx` by adding `handleReportPost(post)` alongside `handleReportComment(comment)`.

---

## 5. Accessibility, Responsive & State Concerns

- **Keyboard & Backdrop:** `SocialPostHeader`'s existing dropdown uses a fixed backdrop overlay (`onClick={() => setMenuOpen(false)}`). Adding `aria-haspopup="menu"` and closing on `Escape` improves keyboard usability.
- **No per-card dialogs:** Rendering one `SocialReportDialog` per page avoids mounting N hidden modal listeners on infinite-scrolled feeds.
- **No optimistic hiding:** Reporting a post does not remove it from `/feed` or `/feed/posts/:postId`; backend moderation handles visibility.

---

## 6. Files to Modify (Next Task)

- `frontend/src/features/social/components/SocialPostHeader.jsx`
- `frontend/src/features/social/components/SocialPostCard.jsx`
- `frontend/src/features/social/pages/SocialFeedPage.jsx`
- `frontend/src/features/social/pages/SocialPostDetailPage.jsx`
- **No changes needed to:** `SocialReportDialog.jsx`, `useSocialComments.js`, `socialApi.js`, `socialFormatters.js`, `MySocialPostsPage.jsx`, Backend, or Database.

---

## 7. Static Checks & Manual Test Scenarios

- **Static checks:** `npm.cmd --prefix frontend run lint`, `npm.cmd --prefix frontend run build`, `git diff --check`.
- **Manual scenarios:**
  1. Guest on `/feed` and `/feed/posts/:postId` → no options menu / no `"Báo cáo bài viết"` button.
  2. Logged-in owner on `/feed`, `/feed/posts/:postId`, `/feed/me` → sees `"Chỉnh sửa bài viết"` only, never `"Báo cáo bài viết"`.
  3. Logged-in non-owner on `/feed` and `/feed/posts/:postId` → clicks `...` → `"Báo cáo bài viết"` → `SocialReportDialog` opens with author name and content preview (or clean header for media-only post).
  4. Submit valid report → `201 Created`, confirmation alert shown.
  5. Submit duplicate post report → `409 DUPLICATE_REPORT` error displayed cleanly.
  6. Report a post that was hidden/deleted → `404 POST_NOT_FOUND` error displayed cleanly.
  7. Detail page can report both the post and comments through the single page-level `SocialReportDialog`.

---

## 8. Implementation Breakdown

1. **`SOCIAL-FE-06.5` – Implement Post Reporting Integration:**
   - Update `SocialPostHeader.jsx` and `SocialPostCard.jsx` to expose non-owner `"Báo cáo bài viết"` menu action.
   - Wire `onReportPost` + page-level `SocialReportDialog` in `SocialFeedPage.jsx` and `SocialPostDetailPage.jsx`.
   - Run `lint`, `build`, `git diff --check`, and update `docs/10-Progress-Log2.md`.

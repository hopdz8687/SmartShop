# SOCIAL-FE-05.1 – Audit Comment API & Frontend Implementation Plan

- **Project:** SmartShop
- **Module:** Social Feed – Nested Comments & Replies (`SOCIAL-FE-05`)
- **Date:** 2026-12-05
- **Status:** Analysis completed – awaiting project owner review

---

## 1. Executive Summary

Backend module **SOCIAL-04 (Comment & Reply)** is already implemented and exposes five REST endpoints under `/api/v1/social` supporting unlimited-depth nested comments, independent per-level pagination, `VISIBLE`-only public visibility, `editedAt` tracking, and atomic subtree deletion with `commentCount` synchronization.

On the frontend, `frontend/src/features/social/api/socialApi.js` already implements all five required API methods (`getRootComments`, `getCommentReplies`, `createComment`, `updateComment`, `deleteComment`), and `frontend/src/features/social/utils/socialFormatters.js` already maps all comment-related backend error codes. `SocialPostDetailPage.jsx` currently renders a `#social-comments-placeholder` section awaiting replacement by `SocialCommentsSection`.

This document records the verified backend and frontend contracts, identifies integration subtleties (such as preview-vs-page-0 reply deduplication, `updateComment` returning empty `replies[]`, and subtree deletion `commentCount` invalidation), and defines the component architecture, TanStack Query strategy, UX rules, and task breakdown for **SOCIAL-FE-05**.

---

## 2. Verified Backend API Contract

Verified directly against:
- `backend/src/main/java/com/smartshop/modules/social/controller/SocialInteractionController.java`
- `backend/src/main/java/com/smartshop/modules/social/service/SocialCommentService.java`
- `backend/src/main/java/com/smartshop/modules/social/repository/SocialCommentRepository.java`
- `backend/src/main/java/com/smartshop/security/SecurityConfig.java`

### 2.1. Endpoints Overview

| Action | Method & Exact URL | Auth / Guest | Params / Body | Response (`ApiResponse<T>`) |
|---|---|---|---|---|
| Get Root Comments | `GET /api/v1/social/posts/{postId}/comments` | `permitAll` (Guest OK) | Query: `page` (default `0`, `>= 0`), `size` (default `10`, `1..20`), `replyLimit` (default `2`, `0..5`) | `200 OK` – `Page<SocialCommentNodeResponse>` |
| Get Nested Replies | `GET /api/v1/social/comments/{commentId}/replies` | `permitAll` (Guest OK) | Query: `page` (default `0`, `>= 0`), `size` (default `10`, `1..20`) | `200 OK` – `Page<SocialCommentNodeResponse>` |
| Create Comment / Reply | `POST /api/v1/social/posts/{postId}/comments` | `CUSTOMER`, `SELLER`, `ADMIN` (Guest → `401`) | Body: `{ content, parentCommentId? }` | `201 Created` – `SocialCommentNodeResponse` |
| Update Comment | `PUT /api/v1/social/comments/{commentId}` | Authenticated author only | Body: `{ content }` | `200 OK` – `SocialCommentNodeResponse` |
| Delete Comment | `DELETE /api/v1/social/comments/{commentId}` | Authenticated author only | Path: `commentId` | `200 OK` – `data: null` |

### 2.2. Validation & Business Rules Verified in `SocialCommentService`

- **Content normalization & limits (`validateAndNormalizeContent`):**
  - Trimmed with `.trim()`.
  - Blank/null → `400 Bad Request` (`COMMENT_EMPTY`).
  - Length `> 2000` characters → `400 Bad Request` (`COMMENT_TOO_LONG`).
- **Pagination & Reply Limit (`resolvePage`, `resolveBoundedSize`, `resolveBoundedReplyLimit`):**
  - `page < 0` → `400` (`INVALID_PAGE`).
  - `size <= 0 || size > 20` → `400` (`INVALID_PAGE_SIZE`), default `10`.
  - `replyLimit < 0 || replyLimit > 5` → `400` (`INVALID_REPLY_LIMIT`), default `2`.
  - Ordering at every level: `createdAt ASC, id ASC` (chronological oldest-first).
- **Visibility & Status Filtering:**
  - `SocialCommentNodeResponse` does **not** expose a `status` field.
  - `getRootComments` requires `post.status == PUBLISHED` (else `404 POST_NOT_FOUND`) and queries only `status == VISIBLE`.
  - `getReplies` requires parent `comment.status == VISIBLE` and `post.status == PUBLISHED` & `post.deletedAt == null` (else `404 COMMENT_NOT_FOUND`), and queries only `status == VISIBLE` direct children.
  - `HIDDEN` and `DELETED` comments never appear in public comment/reply responses.
- **Unlimited Nesting:**
  - When `parentCommentId` is omitted/null: `rootCommentId = null`, `depth = 0`.
  - When `parentCommentId` is provided: parent must belong to the same `postId` and have `status == VISIBLE` (else `404 COMMENT_NOT_FOUND`). `rootCommentId = parent.rootCommentId != null ? parent.rootCommentId : parent.id`, `depth = parent.depth + 1`. No maximum depth cap exists.
  - `getRootComments` returns `depth = 0` roots with up to `replyLimit` preview direct replies (`depth = 1`, each with `replies: []` and its own `directReplyCount` / `hasMoreReplies`).
  - `getReplies` returns only direct children of `commentId` with `replies: []` and `directReplyCount` / `hasMoreReplies`, enabling independent lazy-loaded pagination at every depth.
- **Update Behavior:**
  - Only `VISIBLE` comments can be edited (else `404 COMMENT_NOT_FOUND`).
  - Only `comment.authorUser.id == actorUserId` is allowed (else `403 ACCESS_DENIED`).
  - Sets `editedAt = LocalDateTime.now(Asia/Ho_Chi_Minh)`.
  - Returns `SocialCommentNodeResponse` with `directReplyCount` populated and **`replies: []`**.
- **Delete Behavior (Subtree Deletion):**
  - Only non-`DELETED` comments owned by `actorUserId` can be deleted (`404 COMMENT_NOT_FOUND` or `403 ACCESS_DENIED`).
  - `collectSubtreeForDelete(target)` performs a BFS across `rootCommentId` and transitions `target` and all non-deleted descendants to `status = DELETED`, `deletedAt = now`, `hiddenByLogId = null`.
  - Counts `visibleDeletedCount` (all `VISIBLE` nodes in the deleted subtree) and decrements `post.commentCount = Math.max(0, post.commentCount - visibleDeletedCount)`.
- **Derived vs Returned Counts:**
  - `directReplyCount` and `hasMoreReplies` (`directReplyCount > replies.size()`) are returned on every `SocialCommentNodeResponse`.
  - Post `commentCount` is returned on `SocialPostResponse` (e.g. `GET /api/v1/social/posts/{postId}`), **not** on comment mutation responses.

### 2.3. Error Codes Summary

| HTTP Status | Error Code | Trigger |
|---|---|---|
| `400` | `COMMENT_EMPTY` | Blank/empty trimmed comment content |
| `400` | `COMMENT_TOO_LONG` | Content exceeds 2,000 characters |
| `400` | `INVALID_PAGE` | `page < 0` |
| `400` | `INVALID_PAGE_SIZE` | `size < 1` or `size > 20` |
| `400` | `INVALID_REPLY_LIMIT` | `replyLimit < 0` or `replyLimit > 5` |
| `401` | `UNAUTHORIZED` | Unauthenticated call to `POST`/`PUT`/`DELETE` |
| `403` | `ACCESS_DENIED` | Editing or deleting another user's comment |
| `404` | `POST_NOT_FOUND` | Post missing, `HIDDEN`, or `DELETED` |
| `404` | `COMMENT_NOT_FOUND` | Comment missing, `HIDDEN`, `DELETED`, or parent belongs to another post |

---

## 3. Actual DTO & Response Examples (Based on Source Code)

### 3.1. `CreateSocialCommentRequest` & `UpdateSocialCommentRequest`
```json
// POST /api/v1/social/posts/42/comments (root comment)
{
  "content": "Sản phẩm này dùng rất ổn!"
}

// POST /api/v1/social/posts/42/comments (reply at any depth)
{
  "content": "Mình cũng thấy vậy!",
  "parentCommentId": 101
}

// PUT /api/v1/social/comments/101
{
  "content": "Sản phẩm này dùng rất ổn, giao hàng nhanh!"
}
```

### 3.2. `SocialCommentNodeResponse` (wrapped in `ApiResponse<Page<SocialCommentNodeResponse>>`)
```json
{
  "success": true,
  "message": "Comments retrieved",
  "data": {
    "content": [
      {
        "id": 101,
        "postId": 42,
        "rootCommentId": null,
        "parentCommentId": null,
        "depth": 0,
        "content": "Sản phẩm này dùng rất ổn!",
        "author": {
          "id": 7,
          "fullName": "Nguyễn Văn A",
          "avatarUrl": "https://..."
        },
        "directReplyCount": 3,
        "hasMoreReplies": true,
        "editedAt": null,
        "createdAt": "2026-12-05T03:00:00",
        "replies": [
          {
            "id": 102,
            "postId": 42,
            "rootCommentId": 101,
            "parentCommentId": 101,
            "depth": 1,
            "content": "Mình cũng thấy vậy!",
            "author": {
              "id": 9,
              "fullName": "Trần Thị B",
              "avatarUrl": null
            },
            "directReplyCount": 1,
            "hasMoreReplies": true,
            "editedAt": "2026-12-05T03:05:00",
            "createdAt": "2026-12-05T03:01:00",
            "replies": []
          }
        ]
      }
    ],
    "number": 0,
    "size": 10,
    "totalElements": 1,
    "totalPages": 1,
    "last": true
  }
}
```

---

## 4. Current Frontend Architecture & Reusable Components

### 4.1. Existing API Client (`frontend/src/features/social/api/socialApi.js`)
All 5 comment API methods **already exist** and match the backend contract:
- `getRootComments(postId, { page = 0, size = 10, replyLimit = 2 } = {})`
- `getCommentReplies(commentId, { page = 0, size = 10 } = {})`
- `createComment(postId, { content, parentCommentId } = {})`
- `updateComment(commentId, { content })`
- `deleteComment(commentId)`

**Conclusion:** Reuse `socialApi` unchanged; do not add duplicate API methods.

### 4.2. Reusable Modules & Conventions
- **Auth & Guest Flow:**
  - `useAuth()` (`frontend/src/hooks/useAuth.js`) provides `{ isAuthenticated, user }` where user ID is `user?.id` (matches `comment.author?.id`).
  - `GuestLoginPromptDialog` (`frontend/src/features/video/components/GuestLoginPromptDialog.jsx`) is already used by `SocialPostDetailPage.jsx` for guest action prompts.
- **Formatting & Error Mapping:**
  - `frontend/src/features/social/utils/socialFormatters.js` already provides `mapSocialErrorMessage(error, fallback)` with all comment error codes (`COMMENT_EMPTY`, `COMMENT_TOO_LONG`, `COMMENT_NOT_FOUND`, etc.) and `formatSocialRelativeTime` / `formatSocialCount`.
- **UI Primitives:**
  - `frontend/src/components/ui/` has `alert`, `badge`, `button`, `card`, `input`, `label`, `skeleton`. (Note: no `textarea.jsx` or `dialog.jsx` shadcn wrapper exists; `SocialPostFormPage` uses styled `<textarea>` and custom modal dialogs follow `GuestLoginPromptDialog` / `DeleteVideoDialog` conventions.)
- **Post Detail Integration Point:**
  - `SocialPostDetailPage.jsx` currently renders `<section id="social-comments-placeholder">` and scrolls to it when the post's Comment button is clicked.

---

## 5. Identified Integration Gaps & Discrepancies

1. **Preview vs. `/replies` Page 0 Overlap:**
   - `getRootComments(..., { replyLimit: 2 })` returns the first 2 replies in `root.replies[]` (`ORDER BY created_at ASC, id ASC`).
   - Fetching `GET /api/v1/social/comments/{rootId}/replies?page=0&size=10` starts from index 0, so page 0 overlaps with the preview replies.
   - **Required handling:** Deduplicate merged replies by `comment.id` (preferring freshly fetched `/replies` pages when expanded, or merging preview + paginated replies by unique `id` in chronological order).
2. **`updateComment` Returns `replies: []`:**
   - `SocialCommentService.updateComment` returns `replies: List.of()`. Patching cache naively with the response object would wipe out visible `replies` under a root comment.
   - **Required handling:** On update success, patch only `content`, `editedAt`, and `directReplyCount` (or invalidate carefully) without discarding expanded replies.
3. **Subtree Deletion & `post.commentCount`:**
   - `DELETE /api/v1/social/comments/{commentId}` returns `data: null` and decrements `post.commentCount` by `visibleDeletedCount` (which includes collapsed/unloaded descendants).
   - **Required handling:** Do not guess `visibleDeletedCount` client-side when descendants may be unloaded; invalidate `socialKeys.detail(postId)`, `socialKeys.feeds()`, `socialKeys.myPostsList()`, and the relevant comment/reply queries.
4. **Discrepancy with `docs/24-Social-Feed-Frontend-Analysis.md`:**
   - `docs/24` lists `useSocialComments.js`, `SocialCommentsSection.jsx`, and `SocialCommentNode.jsx` in its target tree, which are not implemented yet (deferred to `SOCIAL-FE-05`).
   - `docs/24` also lists `SocialPostForm.jsx` whereas `SOCIAL-FE-04` implemented `SocialPostFormPage.jsx` + `SocialPostMediaField.jsx` + `SocialPostPreview.jsx`.

---

## 6. Proposed Component Tree & Responsibilities

```text
SocialPostDetailPage
└── SocialCommentsSection (postId, commentCount, isAuthenticated, currentUserId, onRequireAuth, onReportComment?)
    ├── SocialCommentComposer (root composer; guest click/focus triggers onRequireAuth)
    ├── Root comments list (owns root infinite pagination via useRootCommentsInfiniteQuery)
    │   └── SocialCommentNode (recursive; renders a single comment + actions + nested replies)
    │       ├── Author avatar/initials, name, relative timestamp, "Đã chỉnh sửa" badge if editedAt != null
    │       ├── Plain-text content (whitespace-pre-wrap, no dangerouslySetInnerHTML)
    │       ├── Action bar: Trả lời | Sửa (owner) | Xóa (owner) | Báo cáo (non-owner, optional hook)
    │       ├── Inline SocialCommentComposer (reply mode, toggled per node)
    │       ├── Inline SocialCommentEditForm (edit mode, toggled per node)
    │       ├── Nested replies container (capped visual indentation on mobile/deep levels)
    │       │   ├── Preview replies (from root.replies[]) + Paginated replies (from useCommentRepliesInfiniteQuery)
    │       │   └── Recursive <SocialCommentNode /> for each child
    │       └── Load/Expand/Collapse replies button ("Xem X phản hồi" / "Xem thêm phản hồi" / "Thu gọn")
    └── SocialDeleteCommentDialog (reusable confirmation modal warning about subtree deletion)
```

- **Root pagination ownership:** `SocialCommentsSection` owns `useRootCommentsInfiniteQuery(postId)` and the `"Xem thêm bình luận"` button.
- **Per-node reply pagination ownership:** Each `SocialCommentNode` owns its local `isExpanded` / `repliesLoaded` UI state and conditionally enables `useCommentRepliesInfiniteQuery(comment.id, { enabled: repliesLoaded })` only when the user expands/loads replies.
- **Unlimited nesting without eager loading:** Depth 0 loads with `replyLimit = 2` preview replies; deeper levels (`depth >= 1`) load with `replies = []` and only fetch `/comments/{id}/replies` on demand when the user clicks to view replies.
- **Preserving state on expand/collapse:** Collapsing hides the replies list via local `isExpanded = false` while keeping `repliesLoaded = true` and the TanStack Query cache intact—re-expanding restores already-loaded pages with zero duplicate network requests.
- **Capped indentation on deep nesting:** Indent visually up to e.g. `depth <= 3` (or `4`) on desktop and `depth <= 2` on mobile (`pl-3 sm:pl-4 border-l border-border/70`), then keep deeper replies aligned with a subtle `"Trả lời @Author"` context label so narrow mobile screens never crush text width.

---

## 7. TanStack Query Keys & Data-Fetching Strategy

Define `socialCommentKeys` in `frontend/src/features/social/hooks/useSocialComments.js`:

```js
export const socialCommentKeys = {
  all: ['social', 'comments'],
  rootsList: (postId) => ['social', 'comments', 'roots', String(postId)],
  roots: (postId, { size = 10, replyLimit = 2 } = {}) => [
    'social',
    'comments',
    'roots',
    String(postId),
    size,
    replyLimit,
  ],
  repliesList: (commentId) => ['social', 'comments', 'replies', String(commentId)],
  replies: (commentId, { size = 10 } = {}) => [
    'social',
    'comments',
    'replies',
    String(commentId),
    size,
  ],
}
```

- **Merging & Deduplicating Pages:**
  - `flattenCommentPages(data)` iterates `data.pages` and deduplicates by `String(comment.id)` using a `Set`.
  - Inside `SocialCommentNode`, when `repliesLoaded` is `false`, display `comment.replies` (preview replies for roots). Once `repliesLoaded` is `true` and `/replies` has data, merge/replace using `flattenCommentPages(repliesQuery.data)` deduplicated by `id` (avoiding duplicate preview items).
- **Preventing Duplicate Requests:**
  - `enabled: Boolean(postId)` for root comments; `enabled: Boolean(comment.id && repliesLoaded)` for nested replies.
  - Guard pagination button with `disabled={isFetchingNextPage}`.

---

## 8. Mutation & Cache Invalidation Strategy

Use **server-confirmed invalidation + targeted cache sync** rather than fragile optimistic tree mutations:

1. **Create Root Comment (`parentCommentId == null`):**
   - `POST /api/v1/social/posts/{postId}/comments`.
   - On success: invalidate `socialCommentKeys.rootsList(postId)`, `socialKeys.detail(postId)`, `socialKeys.feeds()`, and `socialKeys.myPostsList()`. Clear composer input.
2. **Create Reply (`parentCommentId != null`):**
   - `POST /api/v1/social/posts/{postId}/comments`.
   - On success: automatically expand the parent node (`isExpanded = true`, `repliesLoaded = true`), invalidate `socialCommentKeys.repliesList(parentCommentId)`, `socialCommentKeys.rootsList(postId)` (so `directReplyCount` / `replies` preview stay fresh if parent is a root), and `socialKeys.detail(postId)` + feed caches for `commentCount`.
3. **Update Comment (`PUT /api/v1/social/comments/{commentId}`):**
   - On success: patch `content`, `editedAt`, and `directReplyCount` in cached root/reply pages (preserving `replies` array) and invalidate `socialCommentKeys.rootsList(postId)` and `socialCommentKeys.repliesList(parentCommentId)` if applicable.
4. **Delete Comment (`DELETE /api/v1/social/comments/{commentId}`):**
   - On success: invalidate `socialCommentKeys.rootsList(postId)`, `socialCommentKeys.repliesList(parentCommentId)` (or `socialCommentKeys.all`), `socialKeys.detail(postId)`, `socialKeys.feeds()`, and `socialKeys.myPostsList()` so both the deleted subtree and `post.commentCount` stay 100% consistent with backend state.

---

## 9. Permission & Guest Behavior

- **Guest (`!isAuthenticated`):**
  - Can read root comments and expand/paginate nested replies (`GET` endpoints are `permitAll`).
  - Attempting to submit/focus comment composer or click `"Trả lời"` triggers `onRequireAuth('bình luận bài viết')` → opens `GuestLoginPromptDialog`.
  - Edit and Delete buttons are never shown to guests.
- **Authenticated User (`isAuthenticated`):**
  - Can create root comments and reply to any `VISIBLE` comment at any depth.
  - Edit (`Sửa`) and Delete (`Xóa`) buttons are shown **only** when `String(comment.author?.id) === String(currentUserId)`.
  - Report button (`Báo cáo`) hook is reserved only for comments where `String(comment.author?.id) !== String(currentUserId)` (UI wired in `SOCIAL-FE-06`).
  - Backend remains authoritative (`401`/`403`/`404` handled gracefully via `mapSocialErrorMessage`).

---

## 10. Loading, Empty, Error & Responsive UX Behavior

- **Loading:** Skeleton rows while loading initial root comments; inline spinner on `"Xem thêm bình luận"` and `"Xem thêm phản hồi"`.
- **Empty:** Friendly empty state when `totalElements === 0` (`"Chưa có bình luận nào. Hãy là người đầu tiên chia sẻ cảm nhận!"`).
- **Error & Retry:** Inline `Alert` with `mapSocialErrorMessage` and a `"Thử lại"` button for root fetch, reply fetch, and mutation errors (preserving composer/edit draft text on failure).
- **Content Safety:** Render `comment.content` strictly as plain text (`whitespace-pre-wrap break-words`); never use `dangerouslySetInnerHTML`.
- **Edited Indicator:** When `comment.editedAt != null`, display `"Đã chỉnh sửa"` badge/label next to relative timestamp with full timestamp tooltip (`title`).
- **Confirmation Dialog:** `SocialDeleteCommentDialog` clearly warns that deleting a comment will also delete all replies beneath it (`"Xóa bình luận này cũng sẽ xóa toàn bộ phản hồi bên dưới."`).
- **Responsive Layout:** Full-width composer and compact action buttons (`min-h-8`) on mobile, capped nesting indentation on small viewports, and smooth `prefers-reduced-motion` transitions.

---

## 11. Implementation Breakdown (Next Tasks)

1. **`SOCIAL-FE-05.2` – Hooks & Comment State (`useSocialComments.js`):**
   - Implement `socialCommentKeys`, `flattenCommentPages`, `useRootCommentsInfiniteQuery`, `useCommentRepliesInfiniteQuery`, and create/update/delete mutations with cache invalidation.
2. **`SOCIAL-FE-05.3` – Comment Components:**
   - Implement `SocialCommentComposer`, `SocialCommentNode` (recursive with inline reply/edit), `SocialDeleteCommentDialog`, and `SocialCommentsSection`.
3. **`SOCIAL-FE-05.4` – Integration & Verification:**
   - Replace `#social-comments-placeholder` in `SocialPostDetailPage.jsx` with `SocialCommentsSection`, verify `onCommentClick` scroll/focus, run `lint`, `build`, and manual/browser end-to-end verification.

---

## 12. Acceptance Criteria & Manual Test Scenarios

1. **Guest read & prompt:** Guest views post detail, reads root comments, expands nested replies; clicking composer or Reply opens `GuestLoginPromptDialog`.
2. **Create root comment:** Authenticated user posts a comment (1..2000 chars); blank or >2000 chars is blocked client-side; new comment appears and post `commentCount` increments.
3. **Nested reply (depth 1, 2, 3+):** User replies to a root comment and to a nested reply; reply appears under its parent without reloading the whole page; `commentCount` increments.
4. **Pagination & deduplication:** Root post with >10 comments paginates via `"Xem thêm bình luận"`; root comment with >2 replies expands via `"Xem thêm phản hồi"` without duplicating the 2 preview replies.
5. **Expand / collapse preservation:** Collapsing and re-expanding a thread preserves loaded replies without duplicate network requests.
6. **Edit own comment:** Author edits comment → content updates, `"Đã chỉnh sửa"` appears, and child replies remain intact.
7. **Delete parent comment (subtree):** Author confirms deletion in dialog → parent and all descendants disappear, and `post.commentCount` decreases by the exact backend subtree count.
8. **Authorization:** Edit/Delete controls are hidden on other users' comments; backend `403`/`404` errors render clean Vietnamese messages.
9. **XSS safety:** Comment containing `<script>alert(1)</script>` renders literally as plain text.

---

## 13. Risks & Unresolved Questions

1. **Comment `commentCount` on Feed cards:** When a user navigates to `/feed/posts/:postId`, adds/deletes comments, and returns to `/feed`, invalidating `socialKeys.feeds()` ensures `/feed` refreshes `commentCount` on revisit without manual sync bugs.
2. **Real-time updates:** MVP uses REST + React Query invalidation (no WebSocket); comments posted by other users appear on refetch/invalidation.
3. **Comment Reporting UI (`SOCIAL-FE-06`):** `SocialCommentNode` should accept an optional `onReportComment(comment)` prop so `SOCIAL-FE-06` can plug in the report modal without refactoring the comment tree.
4. **Resolved UX Decision (Feed → Post Detail Comment Navigation):** Clicking Comment on a feed card navigates to `/feed/posts/{postId}` and automatically scrolls to the comments section after post data finishes loading; if authenticated, focus the comment composer; if Guest, allow reading comments normally without auto-opening the login dialog (only open when Guest explicitly interacts with the composer or Reply button). This navigation/scroll behavior will be implemented in `SOCIAL-FE-05.4`.

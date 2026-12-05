# SOCIAL-FE-07.1 – Audit Admin Social Moderation APIs & Frontend Implementation Plan

- **Project:** SmartShop
- **Module:** Admin Social Moderation (`SOCIAL-FE-07`)
- **Date:** 2026-12-05
- **Status:** Analysis completed – awaiting project owner review

---

## 1. Executive Summary

Backend **Admin Social Moderation** (`SOCIAL-07`) is fully implemented and protected by `@PreAuthorize("hasRole('ADMIN')")` and `SecurityConfig`. On the frontend, `adminSocialApi.js` and `socialFormatters.js` already implement all five Admin API calls, status/action labels, and Vietnamese error code mappings, while `/admin/social` is wired in `AppRouter.jsx` and `navigationConfig.js` to the `AdminSocialModerationPage` placeholder in `SocialRoutePlaceholders.jsx`.

This audit documents the verified backend contracts (including subtree comment hiding, `hiddenByLogId` batch restoration, ancestor visibility enforcement, `post.commentCount` synchronization, `targetPreview`, and `DISMISS` behavior), evaluates reusable UI patterns from `features/review`, and defines the implementation plan and task breakdown for **SOCIAL-FE-07.2** through **SOCIAL-FE-07.7**.

---

## 2. Current State – Backend & Frontend

### 2.1. Backend (Verified in Source Code & Integration Tests)
- **Controller:** `AdminSocialModerationController.java` (`@RequestMapping("/api/v1/admin/social")`, `@PreAuthorize("hasRole('ADMIN')")`)
- **Service:** `SocialModerationService.java`
- **Repositories:** `SocialReportRepository.java`, `SocialModerationLogRepository.java`, `SocialPostRepository.java`, `SocialCommentRepository.java`
- **Integration Tests (`SocialModerationIntegrationTest.java`):**
  - `createReportAndAdminListValidation`: tests `GET /reports`, status filtering, pagination bounds, non-admin `403`, and `targetPreview`.
  - `handleReportsResolveHideDismissAndDeletedTargetConflict`: tests `RESOLVE_HIDE` on `POST`/`COMMENT`, `DISMISS`, `409 REPORT_ALREADY_HANDLED`, and `409 POST_ALREADY_DELETED`/`COMMENT_ALREADY_DELETED`.
  - `directPostAndFourLevelCommentModerationAndBatchRestore`: tests `POST /posts/{id}/moderate`, `POST /comments/{id}/moderate` across 4 nesting levels, `hiddenByLogId` batch restore, `409 ANCESTOR_COMMENT_NOT_VISIBLE`, `commentCount` adjustments, and `GET /moderation-logs` filtering.
  - `concurrentModerationAndCommentLifecycleRemainConsistent` & `concurrentReportCreationAndAdminTargetPreview`: tests concurrent moderation/report locking and `targetPreview`.

### 2.2. Frontend (Verified in Source Code)
- **Already implemented (reuse unchanged):**
  - `frontend/src/features/social/api/adminSocialApi.js`: `getReports`, `handleReport`, `moderatePost`, `moderateComment`, `getModerationLogs`.
  - `frontend/src/features/social/utils/socialFormatters.js`: `SOCIAL_REPORT_STATUS_LABELS`, `SOCIAL_MODERATION_ACTION_LABELS`, `SOCIAL_REPORT_REASON_LABELS`, `SOCIAL_POST_STATUS_LABELS`, `SOCIAL_COMMENT_STATUS_LABELS`, and all moderation error codes in `mapSocialErrorMessage`.
  - `frontend/src/routes/AppRouter.jsx`: `<Route path="/admin/social" element={<AdminSocialModerationPage />} />` inside `<ProtectedRoute allowedRoles={['ADMIN']} />`.
  - `frontend/src/components/layout/navigationConfig.js`: Admin sidebar link `/admin/social` (`Kiểm duyệt Social`).
- **Placeholder to replace:**
  - `frontend/src/features/social/pages/SocialRoutePlaceholders.jsx` (`AdminSocialModerationPage`).
- **Reusable UI patterns (from `features/review/` — UI pattern only, no shared business logic/API/DTO):**
  - Status filter pills, `ReviewPagination` style page controls, confirmation modal pattern (`AdminReviewReportDialog`, `AdminReviewModerationDialog`), loading skeletons, error alert with retry, and feedback banner.

---

## 3. Verified Backend API Contract

All endpoints require `ROLE_ADMIN` (`401` if unauthenticated, `403` if non-admin) and return `ApiResponse<T>`.

| Endpoint | Method | Query / Body | Response (`data`) | Key Business Errors |
|---|---|---|---|---|
| `/api/v1/admin/social/reports` | `GET` | Query: `status?` (`PENDING\|RESOLVED_HIDDEN\|DISMISSED`), `page` (def `0`, `>=0`), `size` (def `20`, `1..50`) | `Page<AdminSocialReportResponse>` sorted `createdAt DESC, id DESC` | `400 INVALID_PAGE`, `INVALID_PAGE_SIZE` |
| `/api/v1/admin/social/reports/{reportId}/handle` | `POST` | Body: `{ action: "RESOLVE_HIDE"\|"DISMISS", note? }` (`note` optional, trimmed `<= 1000`) | `SocialReportResponse` (`200 OK`) | `400 INVALID_REQUEST`, `MODERATION_NOTE_TOO_LONG`; `404 REPORT_NOT_FOUND`, `POST_NOT_FOUND`, `COMMENT_NOT_FOUND`; `409 REPORT_ALREADY_HANDLED`, `POST_ALREADY_DELETED`, `COMMENT_ALREADY_DELETED` |
| `/api/v1/admin/social/posts/{postId}/moderate` | `POST` | Body: `{ action: "HIDE"\|"RESTORE", reason? }` (`reason` optional, trimmed `<= 1000`) | `SocialModerationLogResponse` (`200 OK`) | `400 INVALID_REQUEST`, `MODERATION_NOTE_TOO_LONG`; `404 POST_NOT_FOUND`; `409 POST_ALREADY_DELETED`, `POST_ALREADY_HIDDEN`, `POST_NOT_HIDDEN` |
| `/api/v1/admin/social/comments/{commentId}/moderate` | `POST` | Body: `{ action: "HIDE"\|"RESTORE", reason? }` (`reason` optional, trimmed `<= 1000`) | `SocialModerationLogResponse` (`200 OK`) | `400 INVALID_REQUEST`, `MODERATION_NOTE_TOO_LONG`; `404 COMMENT_NOT_FOUND`, `POST_NOT_FOUND`; `409 POST_ALREADY_DELETED`, `COMMENT_ALREADY_DELETED`, `COMMENT_ALREADY_HIDDEN`, `COMMENT_NOT_HIDDEN`, `ANCESTOR_COMMENT_NOT_VISIBLE`, `COMMENT_RESTORE_BATCH_MISSING` |
| `/api/v1/admin/social/moderation-logs` | `GET` | Query: `targetType?` (`POST\|COMMENT`), `targetId?`, `actorUserId?`, `page` (def `0`, `>=0`), `size` (def `20`, `1..50`) | `Page<SocialModerationLogResponse>` sorted `createdAt DESC, id DESC` | `400 INVALID_PAGE`, `INVALID_PAGE_SIZE` |

### `targetPreview` Structure (`SocialReportTargetPreview`)
- Present on each `AdminSocialReportResponse` (nullable if target row no longer exists in DB):
  - `authorUserId` (`Long`)
  - `authorName` (`String`)
  - `contentPreview` (`String`, truncated to 200 chars; `null` for media-only posts)
  - `targetStatus` (`"PUBLISHED" | "HIDDEN" | "DELETED"` for `POST`; `"VISIBLE" | "HIDDEN" | "DELETED"` for `COMMENT`)
  - `deleted` (`boolean`)

---

## 4. Verified Business Rules

1. **Handling Reports (`POST /reports/{reportId}/handle`):**
   - Only `PENDING` reports can be handled (else `409 REPORT_ALREADY_HANDLED`).
   - **`DISMISS`:** Marks report `DISMISSED`, leaves target `POST`/`COMMENT` status untouched, and writes a `DISMISS_REPORT` log (`statusBefore == statusAfter`).
   - **`RESOLVE_HIDE` on `POST`:** Transitions `PUBLISHED -> HIDDEN` (if already `HIDDEN`, keeps `HIDDEN`), marks report `RESOLVED_HIDDEN`, writes `RESOLVE_REPORT_HIDE` log. Rejects `DELETED` posts (`409 POST_ALREADY_DELETED`).
   - **`RESOLVE_HIDE` on `COMMENT`:** Locks parent post + entire root comment tree. If target is `VISIBLE`, collects all `VISIBLE` descendants in its subtree, sets `status = HIDDEN` and `hiddenByLogId = log.id` on all of them, and decrements `post.commentCount` by `visibleSubtree.size()`. If target was already `HIDDEN`, preserves existing `hiddenByLogId` and does not double-decrement `commentCount`.
2. **Direct Post Moderation (`POST /posts/{postId}/moderate`):**
   - `HIDE` requires `PUBLISHED`; `RESTORE` requires `HIDDEN`; `DELETED` posts cannot be moderated (`409 POST_ALREADY_DELETED`).
3. **Direct Comment Moderation (`POST /comments/{commentId}/moderate`):**
   - **`HIDE`:** Collects `VISIBLE` subtree under target, sets `status = HIDDEN` and `hiddenByLogId = log.id`, decrements `post.commentCount` by `visibleSubtree.size()`, writes `HIDE` log.
   - **`RESTORE`:** Requires `target.status == HIDDEN`, verifies **all ancestors** in the root tree are `VISIBLE` (`assertAllAncestorsVisible`, else `409 ANCESTOR_COMMENT_NOT_VISIBLE`), requires `hiddenByLogId != null` (`409 COMMENT_RESTORE_BATCH_MISSING`), restores **only the batch** of `HIDDEN` descendants sharing the same `hiddenByLogId`, clears `hiddenByLogId = null`, and increments `post.commentCount` by `batchNodes.size()`.
4. **Moderation Logs (`GET /moderation-logs`):**
   - Supports optional filtering by `targetType`, `targetId`, `actorUserId` (all nullable), paginated descending by `createdAt DESC, id DESC`.
   - `SocialModerationAction` values: `HIDE`, `RESTORE`, `RESOLVE_REPORT_HIDE`, `DISMISS_REPORT`.

---

## 5. Frontend Architecture

Isolate Admin Social state under `frontend/src/features/social/`:
- **API:** Reuse `frontend/src/features/social/api/adminSocialApi.js` (unchanged).
- **Hooks:** Create `frontend/src/features/social/hooks/useAdminSocialModeration.js`:
  - `adminSocialKeys` (strictly separate from `socialKeys` and `socialCommentKeys`).
  - `useAdminSocialReportsQuery({ status, page, size })`
  - `useAdminSocialModerationLogsQuery({ targetType, targetId, actorUserId, page, size })`
  - `useHandleSocialReportMutation()`
  - `useModerateSocialPostMutation()`
  - `useModerateSocialCommentMutation()`
- **Components (`frontend/src/features/social/components/`):**
  - `AdminSocialReportCard.jsx`: Displays report metadata, `targetType` badge (`Bài viết` / `Bình luận`), `targetPreview` (handles `null` preview, media-only `contentPreview == null`, and `deleted == true`), status badges, and action buttons (`Xử lý & Ẩn`, `Bác bỏ` for `PENDING`; `Ẩn` / `Khôi phục` direct moderation when target is not deleted).
  - `AdminSocialHandleReportDialog.jsx`: Confirmation modal for `RESOLVE_HIDE` / `DISMISS` with optional `note` (`<= 1000` chars), warning about subtree hiding for `COMMENT`, pending lock, and focus management.
  - `AdminSocialDirectModerationDialog.jsx`: Confirmation modal for direct `HIDE` / `RESTORE` on `POST` or `COMMENT` with optional `reason` (`<= 1000` chars), explaining subtree hide / batch restore rules for comments.
  - `AdminSocialModerationLogsSection.jsx`: Filter bar (`targetType`, `targetId`, `actorUserId` numeric validation) + responsive log list/table + pagination.
  - `AdminSocialPagination.jsx` (or reuse `ReviewPagination` style lightweight pagination component in `social/components/`).
- **Page & Routing:**
  - Create `frontend/src/features/social/pages/AdminSocialModerationPage.jsx` with 2 tabs: **Báo cáo (`Reports`)** and **Nhật ký kiểm duyệt (`Moderation Logs`)**.
  - Update `SocialRoutePlaceholders.jsx` and `AppRouter.jsx` to point `/admin/social` to the real `AdminSocialModerationPage`.

---

## 6. UI/UX Flow

1. Admin opens `/admin/social` → defaults to **Báo cáo** tab filtered by `PENDING` (or `Tất cả` with `PENDING` easy-filter pill; defaulting to `PENDING` or `ALL` with clear counts/badges).
2. Each `AdminSocialReportCard` shows:
   - Report status (`PENDING` / `RESOLVED_HIDDEN` / `DISMISSED`), target type (`POST` / `COMMENT`), `targetId`, reason label (`SOCIAL_REPORT_REASON_LABELS`), optional `reasonDetail`, reporter name, created timestamp.
   - `targetPreview`: author name, plain-text `contentPreview` (or fallback `"Bài viết chỉ có media / không có nội dung văn bản"` or `"Nội dung không còn tồn tại"` when `targetPreview == null`), and `targetStatus` badge (`PUBLISHED`/`VISIBLE`/`HIDDEN`/`DELETED`).
   - If `status === 'PENDING'`: `Xử lý & Ẩn` and `Bác bỏ` buttons (disable `Xử lý & Ẩn` or warn clearly when `targetPreview?.deleted` is true, while still allowing `Bác bỏ`).
   - Direct moderation button (`Ẩn` if `PUBLISHED`/`VISIBLE`, `Khôi phục` if `HIDDEN`, disabled/hidden if `DELETED`).
   - For `POST` targets not `DELETED`/`HIDDEN`, link to `/feed/posts/{targetId}` in new tab/same tab for full context if needed.
3. Admin confirms action in dialog → mutation executes → inline feedback banner updates and queries invalidate.
4. Admin switches to **Nhật ký kiểm duyệt** tab → inspects chronological audit trail, filters by `targetType` (`Tất cả` / `POST` / `COMMENT`), `targetId`, or `actorUserId`, and paginates.

---

## 7. Query Keys & Cache Invalidation Strategy

```js
export const adminSocialKeys = {
  all: ['admin', 'social'],
  reportsGroup: () => ['admin', 'social', 'reports'],
  reports: ({ status = '', page = 0, size = 20 } = {}) => [
    'admin',
    'social',
    'reports',
    status || 'ALL',
    page,
    size,
  ],
  logsGroup: () => ['admin', 'social', 'moderation-logs'],
  logs: ({ targetType = '', targetId = '', actorUserId = '', page = 0, size = 20 } = {}) => [
    'admin',
    'social',
    'moderation-logs',
    targetType || 'ALL',
    targetId || '',
    actorUserId || '',
    page,
    size,
  ],
}
```

- **After `handleReport`, `moderatePost`, or `moderateComment` succeeds:**
  - Invalidate `adminSocialKeys.reportsGroup()` and `adminSocialKeys.logsGroup()`.
  - Also invalidate public social caches (`socialKeys.feeds()`, `socialKeys.detail(postId)` when `POST`, `socialCommentKeys.all` when `COMMENT`) so if the Admin navigates back to `/feed`, public views reflect the updated visibility immediately without mixing Admin state into user hooks.

---

## 8. Error Handling, Accessibility & Responsive Design

- **Error Handling:** Map all errors through `mapSocialErrorMessage`; handle concurrent state conflicts (`REPORT_ALREADY_HANDLED`, `POST_ALREADY_DELETED`, `COMMENT_ALREADY_DELETED`, `ANCESTOR_COMMENT_NOT_VISIBLE`, `COMMENT_RESTORE_BATCH_MISSING`) inside the dialog/page alert and refresh reports list on `409` conflict so stale status updates immediately.
- **Security:** Render all user-generated text (`contentPreview`, `reasonDetail`, `resolutionNote`, `reason`) as plain text; never use `dangerouslySetInnerHTML`.
- **Accessibility:** `role="dialog"`, `aria-modal="true"`, `Escape` key & focus trap/restore on dialogs, `aria-pressed` / `role="tablist"` on filters and tabs, keyboard-accessible pagination.
- **Responsive:** Stacked card layout on mobile, responsive filter controls (`flex-wrap`), scrollable/card-based log view on small screens.

---

## 9. Implementation Breakdown

1. **`SOCIAL-FE-07.2` – Admin Social Hooks (`useAdminSocialModeration.js`):**
   - Implement `adminSocialKeys`, report/log queries, and handle/moderate mutations with cache invalidation.
2. **`SOCIAL-FE-07.3` – Report List, Filters, Pagination & Cards:**
   - Implement `AdminSocialReportCard.jsx` and `AdminSocialPagination.jsx` + `AdminSocialModerationPage.jsx` skeleton/reports tab.
3. **`SOCIAL-FE-07.4` – Handle Report Dialog & Integration:**
   - Implement `AdminSocialHandleReportDialog.jsx` (`RESOLVE_HIDE` / `DISMISS`) and wire into `AdminSocialModerationPage.jsx`.
4. **`SOCIAL-FE-07.5` – Direct Moderation (`HIDE` / `RESTORE`) for `POST` & `COMMENT`:**
   - Implement `AdminSocialDirectModerationDialog.jsx` and wire direct moderation actions from report cards (and/or target lookup) with clear subtree/ancestor error handling.
5. **`SOCIAL-FE-07.6` – Moderation Logs Tab, Filters & Pagination:**
   - Implement `AdminSocialModerationLogsSection.jsx` with `targetType`, `targetId`, `actorUserId` filters and pagination.
6. **`SOCIAL-FE-07.7` – Routing Integration, Static Checks & Verification:**
   - Replace `AdminSocialModerationPage` placeholder in `AppRouter.jsx` / `SocialRoutePlaceholders.jsx`, run `lint`, `build`, `git diff --check`, and verify end-to-end flows.

---

## 10. Static Checks & Manual Test Scenarios

- **Static checks:** `npm.cmd --prefix frontend run lint`, `npm.cmd --prefix frontend run build`, `git diff --check`.
- **Manual scenarios:**
  1. Non-admin accesses `/admin/social` → blocked by `ProtectedRoute`.
  2. Filter reports by `Tất cả`, `PENDING`, `RESOLVED_HIDDEN`, `DISMISSED` and paginate.
  3. `RESOLVE_HIDE` on `POST` → post becomes `HIDDEN`, report becomes `RESOLVED_HIDDEN`, log created.
  4. `RESOLVE_HIDE` on `COMMENT` with replies → comment + subtree hidden, `commentCount` updated.
  5. `DISMISS` on `PENDING` report → target status unchanged, report becomes `DISMISSED`.
  6. Direct `HIDE` / `RESTORE` on `POST` and `COMMENT` (including `ANCESTOR_COMMENT_NOT_VISIBLE` when parent comment is still hidden).
  7. Moderation logs tab filtering by `targetType`, `targetId`, `actorUserId`, and pagination.

---

## 11. Risks, Limitations & Points to Verify

1. **Direct Moderation Entry Point:** Currently, `AdminSocialModerationController` does not expose a dedicated "list all posts/comments for admin" endpoint—only `GET /reports` (with `targetPreview` + `targetId`) and `GET /moderation-logs`. Therefore, direct `HIDE`/`RESTORE` actions in UI naturally attach to items surfaced in Reports/Logs (or an optional quick-action by `targetType` + `targetId`), without inventing non-existent backend list endpoints.
2. **`AdminSocialReportResponse` & `SocialModerationLogResponse` author/actor names:** `SocialModerationLogResponse` returns `actorUserId` and `targetAuthorUserId` (numeric IDs, not names), so the logs UI should display `Admin #ID` / `Tác giả #ID` cleanly without fabricating user names.

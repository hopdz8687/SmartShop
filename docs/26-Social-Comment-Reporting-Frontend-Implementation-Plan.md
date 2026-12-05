# SOCIAL-FE-06.1 – Audit Comment Reporting API & Frontend Implementation Plan

- **Project:** SmartShop
- **Module:** Social Feed – Comment Reporting UI (`SOCIAL-FE-06`)
- **Date:** 2026-12-05
- **Status:** Analysis completed – awaiting project owner review

---

## 1. Executive Summary

Backend moderation and reporting (`SOCIAL-07`) is already implemented, exposing `POST /api/v1/social/reports` for reporting both `POST` and `COMMENT` targets. On the frontend, `socialApi.createReport()`, `SOCIAL_REPORT_REASON_LABELS`, and Vietnamese error mappings in `socialFormatters.js` already exist, and `SocialCommentNode.jsx` already renders an authenticated non-owner **Báo cáo** button wired to an optional `onReportComment(comment)` callback.

This document records the verified backend contract for `POST /api/v1/social/reports` (specifically for `targetType: "COMMENT"`), audits the current frontend integration points (`SocialPostDetailPage.jsx`, `SocialCommentsSection.jsx`, `SocialCommentNode.jsx`, `socialApi.js`, `socialFormatters.js`), and proposes a clean, reusable `SocialReportDialog` + `useCreateSocialReportMutation` implementation plan for `SOCIAL-FE-06.2` onward.

---

## 2. Verified Backend API Contract

Verified directly against:
- `backend/src/main/java/com/smartshop/modules/social/controller/SocialInteractionController.java`
- `backend/src/main/java/com/smartshop/modules/social/service/SocialModerationService.java`
- `backend/src/main/java/com/smartshop/modules/social/dto/CreateSocialReportRequest.java`
- `backend/src/main/java/com/smartshop/modules/social/dto/SocialReportResponse.java`
- `backend/src/main/java/com/smartshop/modules/social/entity/SocialReportReasonCode.java`
- `backend/src/main/java/com/smartshop/modules/social/entity/SocialReport.java`
- `backend/src/main/java/com/smartshop/security/SecurityConfig.java`
- `backend/src/test/java/com/smartshop/modules/social/SocialModerationIntegrationTest.java`

### 2.1. Endpoint & Authorization
- **Method & URL:** `POST /api/v1/social/reports`
- **Authentication & Roles (`SecurityConfig.java` line 86):**
  `hasAnyRole("CUSTOMER", "SELLER", "ADMIN")` (unauthenticated → `401 UNAUTHORIZED`).
- **Response HTTP Status:** `201 Created`, wrapped in `ApiResponse<SocialReportResponse>` (`message: "Report submitted"`).

### 2.2. Request Payload (`CreateSocialReportRequest`)
| Field | Type | Constraints | Notes |
|---|---|---|---|
| `targetType` | `SocialTargetType` (`"POST" \| "COMMENT"`) | `@NotNull` | Use `"COMMENT"` for comment reporting |
| `targetId` | `Long` | `@NotNull`, `@Positive` | Comment ID (`comment.id`) |
| `reasonCode` | `SocialReportReasonCode` | `@NotNull` | One of the 6 enum values below |
| `reasonDetail` | `String` | Optional (`null` or trimmed string `<= 1000` chars) | Blank/whitespace is normalized to `null` by `normalizeOptionalText` |

### 2.3. Six Valid `SocialReportReasonCode` Values
1. `SPAM` — Spam / Quảng cáo lặp lại
2. `FALSE_ADVERTISING` — Quảng cáo sai sự thật
3. `SCAM` — Lừa đảo
4. `OFFENSIVE` — Nội dung phản cảm / Xúc phạm
5. `IP_VIOLATION` — Vi phạm sở hữu trí tuệ
6. `OTHER` — Lý do khác

> **Backend check on `OTHER`:** `SocialModerationService.createReport()` does **not** require `reasonDetail` when `reasonCode == OTHER`; `reasonDetail` is always optional (`normalizeOptionalText` allows `null` or blank).

### 2.4. Response DTO (`SocialReportResponse`)
```json
{
  "success": true,
  "message": "Report submitted",
  "data": {
    "id": 15,
    "targetType": "COMMENT",
    "targetId": 101,
    "reporterUserId": 7,
    "reporterName": "Nguyễn Văn A",
    "reasonCode": "OFFENSIVE",
    "reasonDetail": "Ngôn từ xúc phạm người khác",
    "status": "PENDING",
    "handledByUserId": null,
    "resolutionNote": null,
    "handledAt": null,
    "createdAt": "2026-12-05T09:30:00"
  }
}
```

### 2.5. Business Rules & Error Cases
1. **Self-report (`CANNOT_REPORT_OWN_CONTENT`):** If `targetAuthorUserId.equals(actorUserId)` → `400 Bad Request` (`errorCode: "CANNOT_REPORT_OWN_CONTENT"`).
2. **Duplicate report (`DUPLICATE_REPORT`):** DB unique constraint `uk_social_report_unique_reporter (target_type, target_id, reporter_user_id)` + pessimistic lock `lockExistingReportId` → `409 Conflict` (`errorCode: "DUPLICATE_REPORT"`).
3. **Hidden / Deleted / Missing Comment or Non-published Post (`COMMENT_NOT_FOUND`):**
   - For `targetType == COMMENT`, backend looks up `findTargetInfoById(targetId)`, locks parent post (`status == PUBLISHED && deletedAt == null`), and locks comment (`status == VISIBLE`).
   - If the comment does not exist, is `HIDDEN`, is `DELETED`, or its parent post is `HIDDEN`/`DELETED`, backend throws `404 Not Found` (`errorCode: "COMMENT_NOT_FOUND"`).
4. **Detail length (`REPORT_REASON_DETAIL_TOO_LONG`):** Trimmed `reasonDetail.length() > 1000` → `400 Bad Request` (`errorCode: "REPORT_REASON_DETAIL_TOO_LONG"`).
5. **Validation / Auth errors:**
   - Missing required `@Valid` fields (`targetType`, `targetId`, `reasonCode`) → `400 Bad Request`.
   - Inactive/deleted reporter user → `404 USER_NOT_FOUND`.
   - Missing/invalid JWT → `401 UNAUTHORIZED`.

---

## 3. Current Frontend Architecture

Audited files:
- `frontend/src/features/social/api/socialApi.js`
- `frontend/src/features/social/utils/socialFormatters.js`
- `frontend/src/features/social/components/SocialCommentNode.jsx`
- `frontend/src/features/social/components/SocialCommentsSection.jsx`
- `frontend/src/features/social/pages/SocialPostDetailPage.jsx`
- `frontend/src/features/social/hooks/useSocialComments.js`
- `frontend/src/features/review/components/ReviewReportDialog.jsx`
- `frontend/src/features/social/components/SocialDeleteCommentDialog.jsx`

### Findings
1. **`socialApi.createReport` already matches Backend:**
   `socialApi.createReport({ targetType, targetId, reasonCode, reasonDetail })` sends `POST /social/reports` with `{ targetType, targetId, reasonCode, reasonDetail? }` and returns `res.data`. No changes or duplicates needed.
2. **`socialFormatters.js` already has labels & error messages:**
   `SOCIAL_REPORT_REASON_LABELS` maps all 6 enum values in Vietnamese, and `SOCIAL_ERROR_MESSAGES` already maps `CANNOT_REPORT_OWN_CONTENT`, `DUPLICATE_REPORT`, `REPORT_REASON_DETAIL_TOO_LONG`, `COMMENT_NOT_FOUND`, `UNAUTHORIZED`, and `ACCESS_DENIED`.
3. **`SocialCommentNode.jsx` already enforces Guest & Owner visibility:**
   Line 343 renders the **Báo cáo** button only when `isAuthenticated && !isOwner && onReportComment`, and recursively passes `onReportComment` down to child `SocialCommentNode` instances at every nesting depth.
4. **Dialog UI primitives:**
   `frontend/src/components/ui/` has `alert`, `badge`, `button`, `card`, `input`, `label`, `skeleton` (no `dialog.jsx` or `select.jsx`). Existing modals (`SocialDeleteCommentDialog`, `GuestLoginPromptDialog`, `ReviewReportDialog`) use a fixed full-screen backdrop (`role="dialog"`, `aria-modal="true"`, `Escape` handler, backdrop click guard while pending).
5. **Mutation hook:**
   `useSocialComments.js` does not yet export `useCreateSocialReportMutation()`. Adding a dedicated hook (either in `useSocialComments.js` or `useSocialFeed.js` — `useSocialComments.js` or a shared social mutation is clean; since `createReport` applies to `POST` and `COMMENT`, placing `useCreateSocialReportMutation` in `useSocialFeed.js` or `useSocialComments.js` works cleanly; `useSocialFeed.js` is the core social hook file, or `useSocialComments.js` if scoped to comment reporting).

---

## 4. Proposed UX Flow

1. **Trigger:** Authenticated user clicks **Báo cáo** on another user's comment (at any nesting depth).
2. **Target Confirmation:** `SocialReportDialog` opens showing the reported author's name and a plain-text preview/snippet of the comment content (`line-clamp-3`, no `dangerouslySetInnerHTML`) so the user confirms they are reporting the intended comment.
3. **Reason Selection:** User selects one of the 6 reason codes (radio cards or accessible radio group using `SOCIAL_REPORT_REASON_LABELS`, defaulting to `SPAM` or requiring explicit selection — defaulting to `SPAM` or `OFFENSIVE` / requiring selection? Requiring explicit selection or defaulting to `SPAM` as in `ReviewReportDialog` prevents accidental empty submit; let's default to `SPAM` or `null` with clear validation).
4. **Optional Detail (`reasonDetail`):** Controlled `<textarea>` up to 1,000 characters with live character counter (`0/1.000`). Allowed to be empty even when `OTHER` is chosen (matching backend contract; optional helper text `"Mô tả thêm chi tiết (không bắt buộc)"`).
5. **Submitting:** Submit button disables (`disabled={isPending}`) and shows spinner `"Đang gửi báo cáo..."`; backdrop click, `Escape`, and Close/Cancel buttons are disabled while pending to prevent accidental dismissal or duplicate submits.
6. **Success:** Show inline success confirmation inside the dialog (`"Đã tiếp nhận báo cáo. Quản trị viên sẽ xem xét nội dung này."`) with a `"Đóng"` button (or auto-close/manual close — keeping a brief confirmation banner with `"Đóng"` button matches `ReviewReportDialog` and gives clear feedback without toast dependency!).
7. **Duplicate (`409 DUPLICATE_REPORT`):** Display `"Bạn đã báo cáo nội dung này trước đó."` via `mapSocialErrorMessage` inside the dialog alert, preserving form state or letting the user close.
8. **Hidden/Deleted Comment (`404 COMMENT_NOT_FOUND`):** Display `"Bình luận không tồn tại hoặc đã bị ẩn/xóa."` inside the dialog alert so the user knows why it could not be reported.
9. **Network / Server Error:** Display error alert via `mapSocialErrorMessage`, preserve `reasonCode` and `reasonDetail` draft so the user can retry immediately.

---

## 5. Component Tree & Responsibilities

```text
SocialPostDetailPage
├── GuestLoginPromptDialog
├── SocialReportDialog (target={ type: 'COMMENT', id, authorName, contentPreview }, open, onClose)
└── SocialCommentsSection (..., onReportComment={(comment) => setReportTarget(...)})
    └── SocialCommentNode (recursive; passes onReportComment down; shows Báo cáo for authenticated non-owner)
```

- **`SocialPostDetailPage.jsx`:**
  - Holds `reportTarget` state (`null` or `{ targetType: 'COMMENT', targetId: comment.id, authorName, contentPreview }`).
  - Passes `onReportComment` callback to `SocialCommentsSection`.
  - Renders `<SocialReportDialog />` once at page level (not per comment node!).
- **`SocialCommentsSection.jsx` & `SocialCommentNode.jsx`:**
  - Already pass `onReportComment` down recursively; no structural changes needed!
- **`SocialReportDialog.jsx` (new, reusable for both `COMMENT` and future `POST` reporting):**
  - Renders modal shell (`role="dialog"`, `aria-modal="true"`, `Escape` handler, `useReducedMotion`).
  - Inner form component keyed by `target?.targetId` so state initializes cleanly on open without `useEffect` `setState` warnings.
  - Uses `useCreateSocialReportMutation()` calling `socialApi.createReport(...)`.

---

## 6. State Management & Mutation Strategy

- **Hook (`useCreateSocialReportMutation`):**
  - Calls `socialApi.createReport({ targetType, targetId, reasonCode, reasonDetail })`.
  - Does **not** perform optimistic updates on comments or posts (reporting a comment does not hide it immediately; admin moderation handles `HIDE`).
  - Does **not** persist report drafts in `localStorage`/`sessionStorage`.
  - Optionally tracks reported comment IDs in component/session memory if desired, while always letting backend enforce `DUPLICATE_REPORT` authoritatively.

---

## 7. Error Handling

All API errors map through `mapSocialErrorMessage(error, 'Không thể gửi báo cáo. Vui lòng thử lại.')`:
- `401 UNAUTHORIZED` → `"Vui lòng đăng nhập để thực hiện thao tác này."`
- `400 CANNOT_REPORT_OWN_CONTENT` → `"Bạn không thể báo cáo nội dung của chính mình."`
- `400 REPORT_REASON_DETAIL_TOO_LONG` → `"Mô tả chi tiết báo cáo không được vượt quá 1.000 ký tự."`
- `404 COMMENT_NOT_FOUND` → `"Bình luận không tồn tại hoặc đã bị ẩn/xóa."`
- `409 DUPLICATE_REPORT` → `"Bạn đã báo cáo nội dung này trước đó."`
- Network / 5xx → preserves form inputs and allows immediate retry.

---

## 8. Accessibility & Responsive Behavior

- `role="dialog"`, `aria-modal="true"`, `aria-labelledby`, `Escape` key closes when not pending.
- Radio group / `<fieldset>` + `<legend>` for reason selection with clear focus rings (`focus-visible:ring-ring`).
- Plain-text preview of reported comment (`whitespace-pre-wrap break-words line-clamp-3`), never `dangerouslySetInnerHTML`.
- Responsive `max-w-lg w-full` dialog with `max-h-[90vh] overflow-y-auto` on small mobile screens.
- Respect `prefers-reduced-motion` (`useReducedMotion()`).

---

## 9. Planned Files to Create / Modify

- **Create:** `frontend/src/features/social/components/SocialReportDialog.jsx`
- **Modify:** `frontend/src/features/social/hooks/useSocialFeed.js` (or `useSocialComments.js`) to add `useCreateSocialReportMutation()`
- **Modify:** `frontend/src/features/social/pages/SocialPostDetailPage.jsx` to hold `reportTarget` state, pass `onReportComment`, and render `SocialReportDialog`
- **No changes needed to:** `socialApi.js`, `socialFormatters.js`, `SocialCommentsSection.jsx`, `SocialCommentNode.jsx`, Backend, or Database.

---

## 10. Test Plan

- **Static checks:** `npm.cmd --prefix frontend run lint`, `npm.cmd --prefix frontend run build`, `git diff --check`.
- **Manual / Browser Scenarios:**
  1. Guest views comments → no **Báo cáo** button visible.
  2. Authenticated user views own comment → no **Báo cáo** button visible.
  3. Authenticated user clicks **Báo cáo** on another user's comment (root and nested depth ≥ 1) → dialog opens with correct author & comment preview.
  4. Select reason, leave `reasonDetail` empty (including `OTHER`) → submits `201 Created`, shows confirmation.
  5. Enter > 1,000 chars in `reasonDetail` → blocked client-side with character counter warning.
  6. Submit duplicate report on same comment → `409 DUPLICATE_REPORT` displays Vietnamese error without crashing.
  7. Report a comment that was just hidden/deleted → `404 COMMENT_NOT_FOUND` displays clear message.
  8. Network failure during submit → error alert displays, inputs preserved, retry succeeds.
  9. Closing/clicking backdrop/pressing `Escape` while pending → blocked until request finishes.

---

## 11. Risks, Assumptions & Decisions for Project Owner

1. **Decision 1 (`reasonDetail` with `OTHER`):** Backend allows `reasonDetail` to be empty even for `OTHER`. Proposed plan keeps `reasonDetail` optional for all reasons (showing `"Không bắt buộc"`). Confirm if you prefer requiring `reasonDetail` on `OTHER` in UI only.
2. **Decision 2 (Post-submit dialog behavior):** Proposed plan shows an inline success confirmation inside `SocialReportDialog` with a `"Đóng"` button (matching `ReviewReportDialog.jsx`), rather than closing silently without feedback.
3. **Scope note:** Post reporting (`targetType: "POST"` on `SocialPostHeader` / `SocialPostCard`) is not part of `SOCIAL-FE-06` comment reporting, though designing `SocialReportDialog` to accept `targetType` makes future post reporting trivial.

---

## 12. Implementation Breakdown

1. **`SOCIAL-FE-06.2` – Implement `useCreateSocialReportMutation` & `SocialReportDialog`:**
   - Add mutation hook reusing `socialApi.createReport`.
   - Build `SocialReportDialog.jsx` with reason selector (`SOCIAL_REPORT_REASON_LABELS`), 1,000-char textarea, pending lock, success state, and `mapSocialErrorMessage` error handling.
2. **`SOCIAL-FE-06.3` – Integrate Comment Reporting into `SocialPostDetailPage` & Verify:**
   - Wire `onReportComment` in `SocialPostDetailPage.jsx` to open `SocialReportDialog` for any comment in the tree.
   - Run `lint`, `build`, `git diff --check`, and manual/browser verification.

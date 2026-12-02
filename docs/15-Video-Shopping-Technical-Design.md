# SmartShop — Video Shopping Detailed Design

> **Document:** `docs/15-Video-Shopping-Technical-Design.md`  
> **Module:** `video`  
> **Version:** 1.3 — VD-01 Approved Technical Design  
> **Status:** Approved by owner on 02/12/2026  
> **Date:** 02/12/2026  
> **Baseline:** Java 21, Spring Boot, React, MySQL/MariaDB, existing SmartShop Media module  
> **Related:** `AGENTS.md`, `docs/14-Video-Shopping-Design.md`, Media architecture and Review conventions

---

## 1. Purpose and scope

This document turns the approved product direction and VD-00 technical audit into an implementable MVP design.

Video Shopping is a lightweight short-video feature:
- `CUSTOMER` and `SELLER` can publish videos.
- A video may have no product, or optionally attach one SmartShop product.
- A seller may attach a product belonging to another seller/store. Do not enforce same-store ownership for product tagging.
- Guests can browse the public feed and watch visible videos.
- Authentication is required to publish, like, or comment.
- Videos are independent of Product Review and Order Review eligibility.

This is a design proposal. It does not authorize code, schema, migration, API, dependency, or existing-module changes until explicitly approved.

## 2. Confirmed decisions

| ID | Decision | Status |
|---|---|---|
| VD-D01 | Both `CUSTOMER` and `SELLER` may publish videos. | Confirmed |
| VD-D02 | Product attachment is optional. | Confirmed |
| VD-D03 | Video is independent of purchase/review eligibility. | Confirmed |
| VD-D04 | MVP is intentionally simpler than TikTok. | Confirmed |
| VD-D05 | Guest may view public Video Feed and public video detail. | Confirmed |
| VD-D06 | A Seller may attach a product from any Store; no same-store ownership restriction. | Confirmed |
| VD-D07 | Do not overcomplicate product tagging; apply only basic product availability/visibility validation. | Confirmed |
| VD-D08 | Defer video reports and Admin hide/restore moderation to a later phase. | Confirmed |
| VD-D09 | Do not support editing caption/product after publication in MVP. | Confirmed |
| VD-D10 | Publisher may delete their own video; deletion must safely detach Media and preserve shared assets. | Confirmed |
| VD-D11 | Comments cannot be edited in MVP; author may delete their own comment. | Confirmed |
| VD-D12 | No hard video-duration limit in MVP; revisit in a later phase. | Confirmed |

### 2.1 Product tagging rule

When `productId` is supplied:
1. The product must exist.
2. The product must be in a state that SmartShop currently permits to be publicly viewed/displayed.
3. The product must not be deleted/soft-deleted or otherwise unavailable under the existing Product rules.
4. Do not require the publisher to own the product.
5. Do not require the publisher's Store to match the product's Store.
6. Do not require the video publisher to have purchased/reviewed the product.

If the product later becomes unavailable, the video remains valid. The API/feed should omit the product card or return an explicit unavailable state according to the existing Product Detail/UI convention. Never copy price or stock into the Video row; use current Product data.

## 3. Proposed MVP business rules

The rules below are the recommended implementation baseline. Items marked “approval required” must be accepted before VD-02.

| ID | Rule | Recommendation |
|---|---|---|
| VD-BR01 | Publisher roles | Authenticated `CUSTOMER` and `SELLER` only |
| VD-BR02 | Guest feed | Public read access; no login required |
| VD-BR03 | Guest interactions | Login required for Like, Comment, Publish, and owner management |
| VD-BR04 | Product attachment | Nullable; at most one product per video in MVP |
| VD-BR05 | Product eligibility | Existing public/displayable Product only; cross-store tagging allowed |
| VD-BR06 | Video ownership | Publisher may delete only their own video; editing is excluded from MVP |
| VD-BR07 | Edit scope | Video editing (caption, product, or binary replacement) is excluded from MVP |
| VD-BR08 | Delete | Publisher can permanently hard-delete own Video record; related Video-owned rows must be safely removed, and shared Media assets must be preserved unless proven unreferenced and deletion is supported by the existing Media lifecycle |
| VD-BR09 | Like | One active like per `(video_id, user_id)`; repeated like is idempotent |
| VD-BR10 | Unlike | Remove the current user's like; repeated unlike is idempotent |
| VD-BR11 | Comment | Authenticated users can create plain-text comments on visible videos |
| VD-BR12 | Comment deletion | Author may delete own comment; Admin moderation is excluded from MVP |
| VD-BR13 | Comment editing | Excluded from MVP; comments are immutable after creation |
| VD-BR14 | Replies | Nested replies excluded |
| VD-BR15 | Feed order | Newest first, stable tie-break by ID |
| VD-BR16 | Duration | No hard duration limit in MVP; revisit in a later phase |
| VD-BR17 | View count | Excluded from MVP |
| VD-BR18 | Multiple product tags | Excluded; one optional product per video |

### 3.1 Video visibility and moderation

MVP visibility is intentionally simple:
- A successfully published video is public/visible.
- The publisher can delete their own video.
- A hard-deleted video no longer exists in the Video table and is no longer returned by public feed/detail/comment APIs. Its R2 object is physically deleted promptly only if the Media asset has no remaining references.
- Video reports and Admin hide/restore controls are explicitly deferred to a later phase.
- Do not create `video_reports`, `video_moderation_logs`, report statuses, moderation APIs, or Admin moderation UI in MVP.
- Do not introduce a complex moderation lifecycle solely for this feature. Use the existing Media-link conventions, but implement Video deletion as hard delete as explicitly approved.


## 4. Actors and authorization matrix

| Action | Guest | CUSTOMER | SELLER | ADMIN |
|---|---:|---:|---:|---:|
| View public feed | Yes | Yes | Yes | Yes |
| View public video detail | Yes | Yes | Yes | Yes |
| View public comments | Yes | Yes | Yes | Yes |
| Publish video | No | Yes | Yes | Not required |
| Edit own video | No | No | No | No |
| Delete own video | No | Yes | Yes | No |
| Like/unlike | No | Yes | Yes | If using normal account interaction |
| Create comment | No | Yes | Yes | If using normal account interaction |
| Delete own comment | No | Yes | Yes | No |
| Report video | No | No | No | Not in MVP |
| Hide/restore video | No | No | No | Not in MVP |

Backend authorization is authoritative. Frontend visibility of controls is only a UX convenience.

## 5. Media integration and upload lifecycle

### 5.1 Existing capability identified by VD-00

The audit reported that the current Media module already has:
- MP4 and WebM video support.
- A current video upload size limit of 50 MB.
- R2-backed storage configuration.
- Public/private visibility handling.
- `PENDING_ATTACH` → `ATTACHED` lifecycle.
- Existing Media linking/deletion/cleanup mechanisms, including outbox/reconciliation behavior.

These are audit findings, not permission to change Media internals. VD-02 must re-check actual contracts before implementation.

### 5.2 Recommended upload flow

1. Authenticated publisher selects a video.
2. Frontend requests upload using the existing Media API.
3. Media validates file type, size, ownership context, and existing upload rules.
4. Media stores the object using the configured StorageProvider and creates Media metadata in its existing pending state.
5. Frontend receives the Media identifier.
6. Publisher enters optional caption and optionally selects a Product.
7. Frontend submits `POST /api/v1/videos` with `mediaId`, optional `caption`, and optional `productId`.
8. Video service validates:
   - publisher is authenticated and role is `CUSTOMER` or `SELLER`;
   - Media exists, is a video asset, is owned/uploaded by the current user, and is attachable;
   - Product exists and is publicly displayable if a product ID was supplied;
   - no store ownership relationship is required.
9. In a transaction, create Video metadata and link/attach Media using the existing Media service contract.
10. Return the created Video representation.

### 5.3 Failure and cleanup requirements

- If Video creation fails after Media upload, the Media asset must remain eligible for the existing abandoned/pending-upload cleanup process.
- Do not create a second upload subsystem.
- Do not write video binary data to MySQL.
- Do not store a duplicate permanent URL if Media owns the storage key/delivery URL.
- On Video deletion, detach the Media link using the existing Media contract.
- Never physically delete a Media object if another business entity still references it.
- Preserve existing Media outbox/reconciliation behavior.
- Do not invent Media entity types, purposes, visibility values, or linking methods. VD-02 must inspect and use the actual supported contract.

## 6. Proposed data model

Conceptual schema only. Exact column types, naming, constraints, audit fields, and FK conventions must be reconciled with existing DDL v2.1 and current database conventions before migration.

### 6.1 `videos`

| Field | Proposed meaning | Notes |
|---|---|---|
| `id` | Primary key | Match project ID convention |
| `user_id` | Publisher user ID | Required; FK to users |
| `product_id` | Attached product | Nullable; FK to products |
| `media_id` or Media link | Video asset | Choose the existing Media relationship pattern; avoid duplicate linkage |
| `caption` | Optional caption | Length limit to align with project conventions |
| `status` | Visibility/lifecycle | Only if required by existing status conventions |
| `created_at` | Created timestamp | Standard audit field |
| `updated_at` | Updated timestamp | Standard audit field |

Indexes:
- Feed index on `(status, created_at, id)` or the equivalent based on actual status/deletion columns.
- Index on `(user_id, created_at, id)` for publisher's own video list.
- Index on `product_id` if product-linked video lookup is needed.

### 6.2 `video_likes`

| Field | Proposed meaning |
|---|---|
| `id` | Primary key, if consistent with project tables |
| `video_id` | Target video |
| `user_id` | User who liked |
| `created_at` | Like timestamp |

Required invariant: unique `(video_id, user_id)`. Add indexes to support count/list queries according to query plans. Prefer DB uniqueness as the final defense against concurrent duplicate likes.

### 6.3 `video_comments`

| Field | Proposed meaning |
|---|---|
| `id` | Primary key |
| `video_id` | Target video |
| `user_id` | Comment author |
| `content` | Plain-text content |
| `status` | Only if existing moderation pattern requires it |
| `created_at` | Created timestamp |
| `updated_at` | Updated timestamp, if standard |

Recommended MVP: plain-text comments only, no HTML, no nested replies, no editing. Enforce a server-side maximum length. The exact limit should match existing validation conventions; proposal is 1,000 characters.

### 6.4 Relationships

No Video-specific report or moderation tables are included in the MVP. Reconsider them only in a separately approved later phase.


### 6.5 Relationships

```mermaid
erDiagram
    USERS ||--o{ VIDEOS : publishes
    PRODUCTS o|--o{ VIDEOS : tagged_in
    VIDEOS ||--o{ VIDEO_LIKES : receives
    USERS ||--o{ VIDEO_LIKES : creates
    VIDEOS ||--o{ VIDEO_COMMENTS : receives
    USERS ||--o{ VIDEO_COMMENTS : writes
    VIDEOS ||--o{ VIDEO_REPORTS : may_receive
```

Media relationship is intentionally abstract until the exact MediaLink model is confirmed.

## 7. Proposed API contracts

All endpoints below are proposed names. VD-02 must align URL versioning, envelope, validation errors, security annotations, and pagination response with existing SmartShop API conventions.

### 7.1 Public read APIs

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| GET | `/api/v1/videos/feed` | Guest + authenticated | Paginated public feed |
| GET | `/api/v1/videos/{videoId}` | Guest + authenticated | Public video detail |
| GET | `/api/v1/videos/{videoId}/comments` | Guest + authenticated | Paginated comments |

Feed query parameters:
- `cursor`: opaque cursor from previous response; optional on first page.
- `size`: requested page size; server applies a safe default and maximum.
- Avoid adding filters until there is a clear product requirement.

Recommended feed ordering: `created_at DESC, id DESC`. Cursor must encode both values (or use the project's existing cursor abstraction) so rows with equal timestamps are not skipped or duplicated.

### 7.2 Publisher APIs

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| POST | `/api/v1/videos` | CUSTOMER, SELLER | Publish Video metadata |
| DELETE | `/api/v1/videos/{videoId}` | Owner | Delete own video |
| GET | `/api/v1/users/me/videos` or existing account route convention | Owner | List own videos |

Draft create request:

```json
{
  "mediaId": 123,
  "caption": "A quick product demonstration",
  "productId": 456
}
```

`caption` and `productId` are optional. `productId` may be omitted or null according to the project's JSON conventions.

### 7.3 Like APIs

| Method | Endpoint | Access |
|---|---|---|
| POST | `/api/v1/videos/{videoId}/likes` | Authenticated |
| DELETE | `/api/v1/videos/{videoId}/likes` | Authenticated |

Both operations should be idempotent. Response should return resulting `likedByMe` and `likeCount` (or the project's equivalent response shape). Do not trust client-supplied counts.

### 7.4 Comment APIs

| Method | Endpoint | Access |
|---|---|---|
| POST | `/api/v1/videos/{videoId}/comments` | Authenticated |
| DELETE | `/api/v1/videos/{videoId}/comments/{commentId}` | Comment author |
| GET | `/api/v1/videos/{videoId}/comments` | Guest + authenticated |

Draft create request:

```json
{
  "content": "This looks useful."
}
```

Comments should be paginated with deterministic ordering, recommended oldest-first within a comment panel for conversational readability, or match the existing Review comment convention if consistency is preferred.

### 7.5 Deferred APIs

The following are explicitly out of MVP and must not be implemented in VD-02 through VD-04:
- Video report endpoint.
- Admin video report queue.
- Admin hide/restore endpoints.
- Moderation log APIs.

These may be reconsidered in a later phase with a separate approval.


## 8. Response model proposal

Feed item should include only data needed to render a card/player:
- video ID
- caption
- created timestamp
- publisher summary (public-safe ID/display name/avatar as permitted by existing profile rules)
- Media playback/delivery information from the Media module
- optional Product summary (ID, name, current price, current display image, availability)
- like count
- comment count
- `likedByMe` for authenticated users; false for Guest
- moderation/visibility state should not be exposed unless already part of public contracts

Do not expose:
- storage secrets or private R2 credentials
- private Media storage keys
- publisher email, phone, or private account fields
- internal moderation notes
- another user's private data

Product price, stock, and availability must be current values from Product services/data, not snapshots stored in `videos`.

## 9. Feed and query strategy

### 9.1 Pagination

Use cursor pagination if it fits current project patterns. Stable order:
1. `created_at DESC`
2. `id DESC` as tie-breaker

Return `nextCursor` only when another page exists. Enforce a maximum page size on the server.

### 9.2 Avoid N+1

Feed query/service should fetch publisher summary, optional Product summary, Media information, like count, comment count, and current user's liked state efficiently. Use a bounded number of queries or a projection/batch approach consistent with the codebase.

Do not issue one extra query per feed item.

### 9.3 Video playback

- Frontend should load metadata/poster first where supported.
- Do not download all videos in the feed at once.
- Only the active/near-visible item should play.
- Pause videos that leave the active viewport.
- Avoid multiple simultaneous playback sessions.
- Respect browser autoplay policy: prioritize unmuted autoplay (`isMuted = false`) while maintaining a global mute state across the feed; if the browser blocks unmuted autoplay, gracefully fall back to muted autoplay and show a clear unmute control.
- Support double-tap/double-click on the video surface to Like (one-way Like only, never unlike) with a heart burst animation at the tap position, without triggering single-tap Play/Pause.
- Provide manual play/pause and mute controls.
- Use `IntersectionObserver` if compatible with the existing React structure; no new player dependency is expected for MVP.
- Keep the Feed player frame at a consistent `9:16` portrait aspect ratio (`aspect-ratio: 9 / 16`), while rendering the `<video>` element with `object-fit: contain` on a black background so portrait (`9:16`), square (`1:1`), and landscape (`16:9`) videos display in full without cropping or stretching.
- Provide a Fullscreen toggle using the browser Fullscreen API (with Safari `webkitEnterFullscreen` fallback). For landscape videos (`videoWidth > videoHeight`), attempt `screen.orientation.lock('landscape')` on a best-effort basis and unlock on exit; never fail playback or fullscreen exit if the Orientation API is unsupported or denied.

## 10. Frontend UX design

### 10.1 Feed page

- Mobile-first vertical feed with a portrait video container.
- Desktop uses a centered, constrained portrait player rather than stretching video full width.
- Display publisher identity, caption, Like, Comment, and optional product card.
- Product card opens the existing Product Detail route.
- If no product is attached, do not render an empty product panel.
- If attached Product becomes unavailable, gracefully hide/disable the card or show an unavailable state consistent with current Product UI.
- Include loading, empty, retry/error, and end-of-feed states.

### 10.2 Guest state

Guests can browse and play public videos. When a Guest taps Like or Comment:
- prompt login using existing authentication modal/redirect pattern;
- preserve the user's intended action only if the current auth flow safely supports return navigation;
- do not create anonymous likes/comments.

### 10.3 Comments panel

- Mobile: bottom sheet/drawer.
- Desktop: side panel/dialog consistent with current design system.
- Paginated comments.
- Plain-text input and submit state.
- Show author and timestamp.
- Allow author deletion.
- Include empty/loading/error states.
- No nested replies or editing in MVP.

### 10.4 Publish/manage page

- File selection and local preview.
- Upload progress and retry/error feedback.
- Optional caption.
- Optional product search/selection across all eligible products, including other Stores' products.
- No “my Store only” filter.
- Show product name/image/current price in selection result.
- Prevent duplicate submit while upload/publish is in progress.
- Own-video list with delete action only. Do not show edit caption/product controls in MVP.

## 11. Validation and security

Backend must validate all inputs and ownership relationships.

### 11.1 Publishing

- Only authenticated `CUSTOMER` and `SELLER`.
- Media belongs to current publisher and is a valid attachable video asset.
- Media must satisfy existing Media limits and state rules.
- Product is optional.
- If Product supplied, validate existence and public/displayable status only.
- Do not compare Product Store ID with publisher Store ID.
- Do not apply Order/Review eligibility checks.

### 11.2 Hard-deleting a Video

- Verify the Video exists and the current user is its publisher.
- Hard-delete the Video row; do not implement `deleted_at`, soft-delete status, trash, or restore for Video in MVP.
- Remove Video-owned likes, comments, and any Video-specific association rows consistently. Prefer database foreign keys with `ON DELETE CASCADE` only where this matches the approved database conventions; otherwise perform explicit transactional cleanup.
- Detach the Video-to-Media relationship through the existing Media service contract.
- Never delete the physical R2 object or Media row if the Media asset is referenced by another entity.
- If the Media asset becomes unreferenced, enqueue prompt physical deletion of its R2 object through the existing approved Media cleanup/outbox lifecycle. Do not bypass that lifecycle. Retry transient failures until the cleanup result is reconciled.
- Keep the database changes atomic where supported. If Media detach/cleanup crosses transaction boundaries, document the consistency/retry behavior and use the existing outbox/reconciliation mechanism.
- No Admin override and no Video update endpoint are included in MVP.


### 11.3 Likes/comments

- Require authentication.
- Verify target Video is publicly visible.
- Enforce like uniqueness in the database.
- Validate comment content, trim whitespace, reject empty content, enforce max length.
- Escape/render comment text safely; never render arbitrary comment HTML.
- Enforce comment deletion ownership.

### 11.4 Public endpoints

- Guest can access only public/visible videos and comments.
- Hidden/deleted videos must not leak through feed, detail, comment, or product-linked video queries.
- Avoid leaking private user or Media metadata.

## 12. Error handling

Use existing SmartShop error envelope and exception conventions. Expected cases include:
- unauthenticated interaction/publish
- role not allowed to publish
- Video not found or not publicly visible
- Media not found, wrong owner, wrong type, or not attachable
- Product not found or unavailable
- publisher is not owner when editing/deleting
- invalid/empty/too-long comment
- duplicate/concurrent like handled idempotently
- upload completed but Video creation failed (cleanup handled by Media lifecycle)

Do not invent new error response formats.

## 13. Test plan

### Backend unit/integration tests

**Access and publishing**
- Guest can read public feed/detail.
- Guest cannot publish, like, or comment.
- CUSTOMER can publish.
- SELLER can publish.
- Other roles cannot publish.
- Video can publish with no Product.
- Video can publish with an eligible Product.
- Seller can tag a Product owned by a different Store.
- Unavailable/deleted Product is rejected when attaching.
- Publisher cannot attach another user's Media.
- Non-video or non-attachable Media is rejected.

**Ownership and lifecycle**
- Publisher can permanently hard-delete own Video.
- No Video update endpoint or edit UI is exposed in MVP.
- Another user cannot update/delete it.
- Hard-deleted Video does not appear in public feed/detail.
- Media detach follows existing lifecycle and does not delete shared Media.

**Likes**
- Authenticated user can like/unlike.
- Repeated like does not create duplicates.
- Repeated unlike is safe.
- Concurrent duplicate like attempts preserve unique constraint.
- Like count and `likedByMe` remain correct.

**Comments**
- Guest can read comments on public Video.
- Authenticated user can create a valid comment.
- Empty/whitespace/over-limit comment is rejected.
- User can delete own comment.
- User cannot delete another user's comment.
- Comment editing is not available.
- Comments belonging to a hard-deleted Video must be removed consistently and are no longer publicly exposed.

**Query/performance**
- Feed cursor does not duplicate/skip records with equal timestamps.
- Page size is bounded.
- Feed avoids N+1 query behavior in the chosen query path.

### Frontend checks

- Guest feed loads and plays public videos.
- Guest Like/Comment prompts login.
- No report or Admin hide/restore controls are present in MVP.
- Active video plays according to browser policy; offscreen videos pause.
- Customer and Seller can publish.
- Publisher can permanently hard-delete own Video but cannot edit caption/product after publication.
- Product search includes other Stores' eligible products.
- Product tag is optional.
- Like/unlike and comments update correctly.
- Empty/loading/error states render correctly.
- Mobile and desktop layouts are usable.
- Frontend lint/build pass.

## 14. Implementation phases after approval

| Phase | Scope | Gate |
|---|---|---|
| VD-00 | Read-only technical audit | Completed; audit says ready for design |
| VD-01 | Business + technical design | Approved by owner on 02/12/2026; scope decisions recorded in Section 15 |
| VD-02 | Backend schema/API/service/tests | May begin after the read-only implementation-readiness check and final alignment with actual repository contracts |
| VD-03 | Public feed/player/likes/comments | After Backend contracts are stable |
| VD-04 | Publisher upload/product tag/own-video management | After Media integration is verified |
| VD-05 | End-to-end, security/performance regression; deferred moderation is outside this MVP | Final hardening |

Recommended implementation order inside VD-02:
1. Finalize the actual Media link contract; if a new entity type/purpose is required, report it for explicit approval before changing Media.
2. Approve schema and Flyway migration.
3. Implement entities/repositories.
4. Implement Video service and transactional Media attachment.
5. Implement feed/detail/own-video APIs.
6. Implement likes and comments.
7. Add integration tests for ownership, guest access, cross-store tagging, Media cleanup, and concurrency.

## 15. Owner approval record

Owner approval received on **02/12/2026** for the following MVP scope:

| Decision | Approved scope |
|---|---|
| Guest access | Guest can view public Video Feed, video detail, and public comments. Login is required for publishing, liking, and commenting. |
| Product tagging | Product attachment is optional. CUSTOMER and SELLER may attach any eligible, publicly displayable product, including a product belonging to another Store. No publisher-Store ownership check. |
| Reports and Admin moderation | Deferred to a later phase. No report, hide/restore, moderation queue, or moderation-log feature in MVP. |
| Editing a published video | Deferred. No caption/product edit and no video-binary replacement after publication in MVP. |
| Video deletion | Publisher may permanently hard-delete their own Video record. Related Video-owned likes/comments/association rows must be cleaned up consistently. Detach the Media relationship. If the Media asset has no remaining references anywhere in SmartShop, promptly enqueue physical deletion of its Cloudflare R2 object through the existing Media cleanup/outbox lifecycle. If any reference remains, preserve the Media record and R2 object. |
| Comment editing | Not supported. A comment cannot be edited after creation. Its author may delete it. |
| Duration limit | No hard duration limit in MVP. Revisit later if a reliable server-side enforcement mechanism is adopted. |

Other agreed MVP boundaries retained from the design:
- No view-count feature.
- At most one optional Product per Video.
- Feed is newest-first with a stable ID tie-breaker.
- Comment maximum length and caption maximum length must follow existing project validation conventions; do not treat the proposed values as final until checked against repository conventions.

### 15.1 Implementation guardrails

- Do not implement any deferred feature just because an earlier proposal or audit report mentioned it.
- Do not create moderation/report tables or endpoints in MVP.
- Do not create a Video `PUT`/`PATCH` endpoint.
- Do not create a comment update endpoint.
- Keep the MVP limited to publish, public feed/detail, optional product attachment, like/unlike, create/delete-own-comment, list own videos if required by the existing account UX, and hard-delete-own-video.
- Re-check actual Media, Product, authentication, database, API, and frontend contracts before coding. This document does not authorize inventing unsupported Media entity types or bypassing existing invariants.
- If the repository's existing contracts conflict with this document, stop and report the exact conflict rather than silently changing shared modules or business rules.

### 15.2 Cloudflare R2 physical deletion decision

Owner confirmed on **02/12/2026**:
- When a Video is hard-deleted, detach its Media relationship.
- If the Media asset has **zero remaining references** across SmartShop, enqueue prompt physical deletion of the corresponding Cloudflare R2 object using the existing Media cleanup/outbox mechanism.
- If the Media asset is still referenced by any other entity/feature, do not delete its Media record or R2 object.
- Do not add an arbitrary retention delay for an unreferenced Video asset in this MVP.
- Physical deletion must be retryable and reconciled. A transient R2/API failure must not silently mark cleanup as successful.
- The Video database deletion and Media cleanup may cross transaction boundaries; use the repository's existing outbox/reconciliation pattern rather than pretending the database and R2 participate in one transaction.
- Agent must verify the actual Media reference-count/detach and outbox contracts before implementation. If existing Media cleanup does not support prompt safe deletion, report the exact gap; do not bypass or rewrite the shared Media module without approval.


## 16. Agent instructions for VD-02

Before implementation:
1. Re-read `AGENTS.md`, this document, `docs/14-Video-Shopping-Design.md`, current DDL v2.1, and relevant Media/Product/User/Review docs.
2. Re-inspect the actual Media implementation and confirm the audit findings against current code.
3. Present the exact proposed schema (columns, types, FKs, indexes, constraints) and API contracts for approval if they differ from this document.
4. Confirm how the Media module authorizes/links a Media asset to a Video target. Do not invent entity types or purposes.
5. Confirm the project's soft-delete/status conventions for existing entities, but implement Video deletion as hard delete as explicitly approved; do not add a Video soft-delete field.
6. Make no unrelated changes to Review, Product, Order, Checkout, or Media behavior.
7. Do not add dependencies without approval.
8. Implement incrementally; run tests/build and report exact commands/results.
9. Do not commit or push unless explicitly requested.
10. Update progress log only for work actually completed and accepted.

## 17. Change log

| Version | Date | Description |
|---|---|---|
| 1.0 | 02/12/2026 | Initial VD-01 detailed design proposal. |
| 1.1 | 02/12/2026 | Recorded owner approval; deferred moderation, video editing, comment editing, and duration cap. |
| 1.2 | 02/12/2026 | Owner selected hard deletion for Video records; clarified dependent-row cleanup and safe Media detach/preservation. |
| 1.3 | 02/12/2026 | Owner confirmed prompt physical deletion of unreferenced Cloudflare R2 objects via existing Media cleanup/outbox; preserve shared assets. |

---

**Current status:** VD-01 scope approved by owner on 02/12/2026; Slice 1 approved for implementation.  
**Next action:** Complete VD-02 Slice 1 and submit Slice 2 schema/entity design for approval.


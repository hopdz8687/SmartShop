# SmartShop -- Video Shopping Design

> **Document:** `docs/14-Video-Shopping-Design.md`\
> **Module:** Video Shopping (`video`)\
> **Version:** 0.1 -- Initial Draft\
> **Status:** Draft -- business rules and technical design are not yet
> approved\
> **Last updated:** 02/12/2026\
> **Technology baseline:** Java 21, Spring Boot, React, MySQL/MariaDB,
> existing SmartShop Media module

------------------------------------------------------------------------

## 1. Purpose

Video Shopping adds a short-video experience to SmartShop. Users can
discover content, interact with videos, and open a product attached to a
video when one is available.

This is **not** an attempt to rebuild TikTok. The MVP focuses on:

1.  Uploading and publishing short videos.
2.  Browsing a video feed.
3.  Liking videos.
4.  Commenting on videos.
5.  Optionally attaching one SmartShop product to a video.
6.  Opening the attached product's existing detail page.

The feature should be implemented as an independent `video` module and
reuse existing SmartShop capabilities wherever appropriate.

## 2. Confirmed product direction

The following decisions have been explicitly confirmed:

  -----------------------------------------------------------------------
  ID                      Decision                Status
  ----------------------- ----------------------- -----------------------
  VD-D01                  Both `CUSTOMER` and     Confirmed
                          `SELLER` may publish    
                          videos.                 

  VD-D02                  A video may be          Confirmed
                          published without an    
                          attached product.       

  VD-D03                  A video may optionally  Confirmed direction;
                          have a product          detailed eligibility
                          attached.               rules pending

  VD-D04                  Video Shopping is a     Confirmed
                          simpler short-video     
                          feature, not a full     
                          TikTok clone.           
  -----------------------------------------------------------------------

### 2.1 Important distinction

A Video is not a Product Review.

-   Publishing a Video does not require a completed purchase.
-   A user may publish multiple videos about the same product.
-   Review eligibility rules must not be reused for Video publishing.
-   A video can exist independently of any Product.

## 3. Goals and non-goals

### 3.1 MVP goals

-   Provide a vertically oriented video feed.
-   Support video publishing by Customers and Sellers.
-   Support optional product tagging.
-   Support like/unlike.
-   Support text comments.
-   Let users manage their own videos.
-   Enforce authorization and ownership on the Backend.
-   Reuse the existing Media upload and storage architecture.
-   Paginate feed and comment queries.
-   Provide a minimal Admin moderation path, subject to approval in the
    business rules.

### 3.2 Explicit non-goals for MVP

Unless separately approved, do not implement:

-   Livestreaming.
-   Duet, stitch, remix, or collaborative video.
-   Music library, audio editing, filters, or video editing tools.
-   Direct messaging or sharing workflows.
-   Nested comment/reply threads.
-   Complex recommendation or ranking algorithms.
-   AI moderation.
-   Creator monetization.
-   Multiple products attached to one video.
-   View-count analytics or watch-time analytics.
-   Transcoding pipelines or adaptive bitrate streaming unless required
    by the existing Media infrastructure.

## 4. Actors and permissions

### 4.1 Viewer

Both authenticated Customers and Sellers can:

-   View public videos.
-   Like and unlike a video.
-   View comments.
-   Create comments.
-   Delete their own comments, subject to the final moderation policy.
-   Open an attached product if the product remains available.

Guest access to the public feed is **not yet decided**. Do not assume it
is allowed.

### 4.2 Publisher

Both `CUSTOMER` and `SELLER` can:

-   Upload and publish a video.
-   Provide an optional caption.
-   Optionally attach a product, subject to product eligibility rules.
-   View their own video list.
-   Edit caption and attached product, subject to final rules.
-   Delete their own video.

The exact publishing requirements, account status checks, and
edit/delete restrictions remain to be approved.

### 4.3 Admin

A minimal moderation capability is proposed:

-   View reported videos.
-   Hide videos that violate policy.
-   Restore videos where appropriate.
-   Review report details.

This is a proposed MVP scope, not a confirmed requirement. The Admin
API, report lifecycle, moderation log, and permissions must be designed
and approved before implementation.

## 5. Proposed user journeys

### 5.1 Browse videos

1.  User opens the Video area.
2.  Frontend requests a page of feed items.
3.  The feed displays one video at a time in a vertical layout.
4.  The active video plays automatically when permitted by
    browser/device policy.
5.  Videos outside the active viewport are paused.
6.  User can like, open comments, or open an attached product.
7.  User scrolls to load the next page.

### 5.2 Publish a video

1.  Authenticated Customer or Seller opens the upload flow.
2.  User selects a video from their device.
3.  Frontend validates basic file constraints for user feedback.
4.  Frontend uploads the file using the existing Media API.
5.  Media API returns a `mediaId`.
6.  User enters an optional caption.
7.  User optionally selects a product, if eligible.
8.  Frontend submits the video metadata and `mediaId` to the Video API.
9.  Backend validates the publisher, Media ownership/type/visibility,
    and optional product eligibility.
10. Video is created and returned to the user.

The Backend must not trust client-side validation.

### 5.3 Like a video

-   An authenticated user can like a visible video.
-   Repeating the like request must not create duplicate rows.
-   Unlike removes the user's like.
-   The Backend must enforce uniqueness for `(video_id, user_id)`.

### 5.4 Comment on a video

-   An authenticated user can submit a text comment.
-   The Backend validates content length and video visibility.
-   Users may delete their own comments, subject to the final moderation
    policy.
-   Comment pagination should be stable and ordered by creation time.
-   Nested replies are out of scope for MVP.

### 5.5 Open an attached product

-   A video may have no product.
-   If a product is attached, show a compact product card.
-   Selecting the card navigates to the existing Product Detail page.
-   If the product becomes unavailable, the video remains valid; the
    product card should show an unavailable state or be omitted
    according to the final UX decision.
-   Product price and availability must come from current Product data,
    not stale values copied into the Video record.

## 6. Proposed business rules

The following are proposals for review, not approved requirements.

  -----------------------------------------------------------------------
  ID                      Proposed rule           Open question / note
  ----------------------- ----------------------- -----------------------
  VD-BR01                 Only authenticated      Confirm account status
                          `CUSTOMER` and `SELLER` requirements.
                          accounts may publish.   

  VD-BR02                 Each video has exactly  Confirmed by the
                          one publisher.          proposed data model.

  VD-BR03                 `product_id` is         Optional product
                          optional.               attachment is
                                                  confirmed.

  VD-BR04                 A video can attach at   Proposed
                          most one product in     simplification.
                          MVP.                    

  VD-BR05                 Backend validates that  Align with Media module
                          the Media file belongs  contracts.
                          to the publisher and is 
                          a valid video asset.    

  VD-BR06                 Backend validates       Eligibility rules are
                          product eligibility     not yet approved.
                          when `product_id` is    
                          supplied.               

  VD-BR07                 Seller may only attach  Proposed; confirm
                          a product belonging to  whether cross-store
                          their own Store.        tagging is ever
                                                  allowed.

  VD-BR08                 Customer may attach any Proposed option; not
                          eligible active         yet confirmed.
                          product.                

  VD-BR09                 A user may like a video Enforce with database
                          only once at a time.    uniqueness.

  VD-BR10                 Only authenticated      Guest interaction
                          users may like or       policy remains open.
                          comment.                

  VD-BR11                 A publisher may         Proposed ownership
                          edit/delete only their  rule.
                          own video.              

  VD-BR12                 Public feed returns     Status lifecycle must
                          only videos in a        be approved.
                          public/visible state.   

  VD-BR13                 Deleting a video must   Must not delete a
                          safely remove dependent shared physical Media
                          business records and    object.
                          Media links.            

  VD-BR14                 A video is independent  Confirmed product
                          of Product Review and   direction.
                          Order Review            
                          eligibility.            
  -----------------------------------------------------------------------

## 7. Proposed data model

> This is a conceptual model only. It is **not** an approved SQL schema.
> Do not create Flyway migrations from this section until VD-01 is
> approved.

### 7.1 `videos`

Proposed fields:

  -----------------------------------------------------------------------
  Field                               Purpose
  ----------------------------------- -----------------------------------
  `id`                                Primary key

  `user_id`                           Publisher

  `product_id`                        Nullable attached product

  `media_id` or Media link relation   Uploaded video asset; final
                                      relation must follow Media module
                                      design

  `caption`                           Optional description

  `status`                            Proposed lifecycle/moderation
                                      status

  `created_at`                        Creation timestamp

  `updated_at`                        Last update timestamp
  -----------------------------------------------------------------------

Avoid storing a duplicate public URL if the Media module already owns
storage keys, delivery URLs, and visibility metadata.

### 7.2 `video_likes`

Proposed fields:

-   `id`
-   `video_id`
-   `user_id`
-   `created_at`

Required database invariant:

-   Unique constraint on `(video_id, user_id)`.

### 7.3 `video_comments`

Proposed fields:

-   `id`
-   `video_id`
-   `user_id`
-   `content`
-   Optional moderation/status field, if approved
-   `created_at`
-   `updated_at`

### 7.4 Optional moderation tables

If Admin moderation is approved:

-   `video_reports`: reporter, video target, reason, optional detail,
    status, timestamps.
-   `video_moderation_logs`: actor, action, reason/note, timestamp, and
    relevant metadata.

The exact fields, status transitions, uniqueness rules, deletion
behavior, and audit retention must be designed in VD-01.

### 7.5 Relationship overview

``` mermaid
erDiagram
    USERS ||--o{ VIDEOS : uploads
    PRODUCTS o|--o{ VIDEOS : tagged_in
    VIDEOS ||--o{ VIDEO_LIKES : receives
    USERS ||--o{ VIDEO_LIKES : likes
    VIDEOS ||--o{ VIDEO_COMMENTS : receives
    USERS ||--o{ VIDEO_COMMENTS : writes
    VIDEOS ||--o{ VIDEO_REPORTS : reported
```

`VIDEO_REPORTS` is optional and depends on approval of the moderation
scope. Media linkage is intentionally abstract here; use the actual
Media module model rather than inventing a new file table.

## 8. Proposed API surface

> Endpoint names and request/response contracts are drafts. Verify
> existing API conventions and avoid implementing them before VD-01
> approval.

### 8.1 Public feed and detail

  Method   Proposed endpoint            Purpose
  -------- ---------------------------- -----------------------
  `GET`    `/api/v1/videos/feed`        Paginated public feed
  `GET`    `/api/v1/videos/{videoId}`   Public video detail

Potential feed parameters:

-   `cursor` or the project's chosen cursor representation.
-   `size`, with a server-enforced maximum.
-   Optional filters only if approved.

Feed ordering for the first version is proposed as newest first. A
stable cursor must include a deterministic tie-breaker, such as creation
timestamp plus ID.

### 8.2 Publish and manage videos

  ----------------------------------------------------------------------------
  Method                  Proposed endpoint            Purpose
  ----------------------- ---------------------------- -----------------------
  `POST`                  `/api/v1/videos`             Publish video metadata
                                                       referencing an uploaded
                                                       `mediaId`

  `PUT`                   `/api/v1/videos/{videoId}`   Edit caption and
                                                       optional product

  `DELETE`                `/api/v1/videos/{videoId}`   Delete own video
  ----------------------------------------------------------------------------

Example draft request:

``` json
{
  "mediaId": 123,
  "caption": "A short product demonstration",
  "productId": 456
}
```

`productId` is optional and may be `null` or omitted. Confirm the
project's JSON conventions before finalizing.

### 8.3 Likes

  Method     Proposed endpoint                  Purpose
  ---------- ---------------------------------- ---------
  `POST`     `/api/v1/videos/{videoId}/likes`   Like
  `DELETE`   `/api/v1/videos/{videoId}/likes`   Unlike

The API should return a consistent representation of the resulting liked
state and count, according to existing SmartShop response conventions.

### 8.4 Comments

  -------------------------------------------------------------------------------------------------
  Method                  Proposed endpoint                                 Purpose
  ----------------------- ------------------------------------------------- -----------------------
  `GET`                   `/api/v1/videos/{videoId}/comments`               Paginated comments

  `POST`                  `/api/v1/videos/{videoId}/comments`               Create comment

  `DELETE`                `/api/v1/videos/{videoId}/comments/{commentId}`   Delete own comment
  -------------------------------------------------------------------------------------------------

Nested replies and comment editing are not included in the initial
proposal.

### 8.5 Reports and moderation

If approved:

  ---------------------------------------------------------------------------------------------
  Method                  Proposed endpoint                             Purpose
  ----------------------- --------------------------------------------- -----------------------
  `POST`                  `/api/v1/videos/{videoId}/reports`            Report video

  `GET`                   `/api/v1/admin/videos/reports`                Admin report queue

  `PUT`                   `/api/v1/admin/videos/reports/{reportId}`     Resolve/dismiss report

  `PUT`                   `/api/v1/admin/videos/{videoId}/moderation`   Hide/restore video
  ---------------------------------------------------------------------------------------------

These are illustrative only. Final API contracts must follow the
existing Admin and Review moderation conventions where appropriate.

## 9. Media and video storage

The Video module should reuse SmartShop's existing Media module and the
approved Media storage roadmap.

Proposed upload flow:

1.  Frontend requests an upload through the existing Media API.
2.  Backend validates file type, size, ownership, and intended
    entity/purpose according to the Media contract.
3.  File is stored using the configured StorageProvider (planned
    Cloudflare R2).
4.  Media metadata is persisted using the existing Media model.
5.  Video creation links the uploaded Media asset to the Video.
6.  Public delivery uses the configured CDN/public visibility strategy.

Important constraints:

-   Do not store binary video data in MySQL.
-   Do not create a parallel upload/storage subsystem.
-   Do not invent Media entity types, purposes, visibility values, or
    linking APIs. Inspect the existing implementation first.
-   Validate the actual Media upload limits before choosing Video
    limits.
-   Ensure only valid video assets can be attached.
-   Prevent a user from attaching another user's uploaded Media.
-   Handle abandoned uploads and failed Video creation safely.
-   When deleting a Video, detach its Media relationship first.
-   Do not physically delete a Media object while another business
    entity references it.
-   Follow the existing Media deletion/outbox/cleanup behavior.

## 10. Frontend UX proposal

### 10.1 Video Feed

Mobile-first vertical experience:

-   One active video occupies the main viewport.
-   Vertical swipe/scroll navigates between videos.
-   Autoplay the active video only when browser/device policy allows.
-   Pause videos outside the active viewport.
-   Show publisher identity and optional caption.
-   Show Like and Comment controls.
-   Show a product card only when `product_id` exists and the product is
    available.
-   Provide loading, empty, and error/retry states.

Desktop:

-   Keep the video in a centered portrait container.
-   Do not stretch a portrait video across the entire desktop width.
-   Keep interaction controls readable and accessible.

### 10.2 Comments panel

-   Use a bottom sheet/drawer on mobile.
-   Use an appropriate dialog/panel on desktop.
-   Load comments with pagination.
-   Provide text input and submit state.
-   Allow deletion only when authorized by the Backend.
-   Handle empty, loading, and error states.

### 10.3 Publish form

-   Select a video file.
-   Preview selected video.
-   Display upload progress and recoverable errors.
-   Enter optional caption.
-   Search/select an optional product.
-   Clearly distinguish products the current user is allowed to attach.
-   Prevent duplicate submission while upload/publish is in progress.
-   Preserve form state during upload retries.
-   Provide a clear success/failure result.

### 10.4 Accessibility and motion

-   Keyboard-accessible controls.
-   Visible focus states.
-   Accessible labels for icon-only buttons.
-   Respect `prefers-reduced-motion`.
-   Do not rely on autoplay with sound.
-   Provide pause/mute controls.
-   Maintain adequate contrast over video content.

## 11. Performance and reliability

-   Use cursor pagination for the feed if supported by the project's
    conventions.
-   Never load every video record at once.
-   Do not eagerly download all video binaries.
-   Load poster/thumbnail and metadata before or independently of full
    video playback where possible.
-   Pause non-active videos.
-   Avoid multiple simultaneous playback sessions.
-   Cancel or ignore stale feed requests when the user navigates
    quickly.
-   Use database indexes for feed ordering, likes, and comments.
-   Use a unique constraint for likes.
-   Avoid N+1 queries when loading publisher, product, Media, and
    interaction metadata.
-   Do not calculate global engagement analytics on every feed request.
-   Define a bounded page size.
-   Ensure counters are derived or updated consistently; do not trust
    client-supplied counts.

A full transcoding pipeline, adaptive bitrate streaming, and
recommendation engine are outside the initial MVP unless real
device/browser testing demonstrates they are necessary.

## 12. Security and authorization

Backend authorization is mandatory. Hiding buttons in the Frontend is
not sufficient.

At minimum, validate:

-   Only permitted authenticated roles can publish.
-   Publisher owns the Media asset being attached.
-   Media is a valid video and meets approved limits.
-   Product is eligible for tagging.
-   Seller tagging obeys Store ownership if that rule is approved.
-   Only the publisher can edit/delete their Video.
-   A user cannot like the same Video more than once.
-   A user can delete only their own comment unless an approved Admin
    moderation permission applies.
-   Hidden/deleted videos are not exposed through public feed/detail
    endpoints.
-   Report and moderation endpoints are protected by role-based
    authorization.
-   All IDs and ownership relationships are checked server-side.

Do not expose private user information in public Video responses.

## 13. Proposed implementation phases

  -----------------------------------------------------------------------
  Phase                   Scope                   Expected output
  ----------------------- ----------------------- -----------------------
  VD-00                   Read-only technical     Audit report of User,
                          audit                   Product, Media,
                                                  Security, API, Frontend
                                                  and database
                                                  conventions

  VD-01                   Business and technical  Approved business
                          design                  rules, schema, API
                                                  contracts, status
                                                  lifecycle, test plan

  VD-02                   Backend foundation      Entities, enums,
                                                  repositories,
                                                  migrations, services,
                                                  controllers,
                                                  integration tests

  VD-03                   Public Video experience Feed, playback, likes,
                                                  comments, product card

  VD-04                   Publisher experience    Upload, optional
                                                  product tagging,
                                                  own-video management

  VD-05                   Admin moderation and    Only if approved;
                          end-to-end hardening    moderation UI/API,
                                                  security and regression
                                                  tests
  -----------------------------------------------------------------------

Do not start VD-02 before VD-00 audit is reviewed and VD-01 design is
approved.

## 14. Acceptance criteria for MVP

The MVP is not complete until the following are verified:

### Publishing

-   Customer can publish a video.
-   Seller can publish a video.
-   Video can be published without a product.
-   Video can be published with an eligible product.
-   Invalid file type/size is rejected by the Backend.
-   A user cannot attach another user's Media asset.
-   Seller cannot attach an unauthorized product if Store-scoped tagging
    is approved.

### Feed and playback

-   Public feed is paginated.
-   Only eligible visible videos are returned.
-   Active video plays according to browser policy.
-   Non-active videos pause.
-   Feed does not download all video files at once.
-   Product card appears only when a valid product is attached.
-   Unavailable product is handled gracefully.

### Interactions

-   Like/unlike works.
-   Duplicate likes are prevented at database level.
-   Comments can be created and listed.
-   Comment deletion enforces ownership.
-   Counts and liked state are consistent after mutations.

### Management and moderation

-   Publisher can manage only their own videos.
-   Deleting a Video cleans up relationships safely.
-   Shared Media is not physically deleted while referenced elsewhere.
-   If moderation is approved, hide/restore and report handling are
    authorized and auditable.

### Quality

-   Backend integration tests cover authorization, ownership,
    validation, duplicate likes, deletion, and Media relationships.
-   Frontend lint/build pass.
-   Manual browser checks cover mobile and desktop.
-   No unverified test results are reported as passing.

## 15. Open decisions -- approval required

Do not silently resolve these questions in code. Record decisions in the
project's Decision Log when approved.

  ---------------------------------------------------------------------------
  ID                Question          Current proposal      Status
  ----------------- ----------------- --------------------- -----------------
  VD-OD01           Which products    Any eligible active   Pending
                    may a Customer    product               
                    attach?                                 

  VD-OD02           Which products    Only products         Pending
                    may a Seller      belonging to their    
                    attach?           own Store and         
                                      eligible for sale     

  VD-OD03           Is guest feed     Not decided           Pending
                    access allowed?                         

  VD-OD04           Maximum video     60 seconds            Proposed
                    duration?                               

  VD-OD05           Maximum file      50 MB, subject to     Proposed
                    size?             existing Media limits 

  VD-OD06           Supported         MP4 first; WebM if    Proposed
                    formats?          supported             

  VD-OD07           Maximum caption   2,000 characters      Proposed
                    length?                                 

  VD-OD08           Feed ordering?    Newest first          Proposed

  VD-OD09           Can publisher     Yes; video binary     Proposed
                    edit              itself is not         
                    caption/product   replaceable in MVP    
                    after publishing?                       

  VD-OD10           Can publisher     Yes, subject to safe  Proposed
                    delete a video at cleanup               
                    any time?                               

  VD-OD11           Are reports and   Minimal               Pending
                    Admin moderation  report/hide/restore   
                    part of MVP?      workflow              

  VD-OD12           Can users delete  Own comments only;    Pending
                    comments at any   moderation edge cases 
                    time?             pending               

  VD-OD13           Are comments      No automated          Pending
                    moderated         moderation in MVP     
                    automatically or                        
                    manually?                               

  VD-OD14           Is view counting  No                    Proposed
                    required?                               

  VD-OD15           Is one attached   Yes                   Proposed
                    product                                 
                    sufficient for                          
                    MVP?                                    
  ---------------------------------------------------------------------------

## 16. Agent operating instructions

These instructions apply to Agents working on this feature.

1.  Read this document and the relevant SmartShop architecture/design
    documents before changing code.
2.  Start with **VD-00 read-only audit**. Do not modify source code,
    SQL, migrations, APIs, or business behavior during the audit.
3.  Inspect the actual Media module, including upload validation, entity
    types, visibility, linking, deletion, and storage provider behavior.
    Do not infer contracts from names alone.
4.  Inspect current Product eligibility/status rules and Store ownership
    checks.
5.  Inspect User roles, authentication principal, security
    configuration, API response conventions, exception handling, and
    pagination patterns.
6.  Inspect frontend routing, layout/navigation, API client, query
    hooks, UI/UX Pro Max skill, and SmartShop design system.
7.  Do not invent tables, columns, enums, Media purposes, endpoints, or
    business rules.
8.  Do not change existing Review, Product, Order, Checkout, or Media
    behavior without explicit approval.
9.  Do not add dependencies or change architecture without explaining
    why and receiving approval.
10. Do not create Flyway migrations until VD-01 schema design is
    approved.
11. Do not commit or push unless explicitly requested.
12. Run the relevant tests and build/lint checks; report exact commands
    and actual results.
13. Do not claim browser testing unless it was actually performed.
14. Update `docs/10-Progress-Log.md` only when the phase's work is
    approved for implementation; do not edit this design document or
    Decision Log without authorization.
15. Report changed files, decisions needed, risks, tests, and remaining
    limitations at the end of each phase.

## 17. Change log

  -----------------------------------------------------------------------
  Version                 Date                    Description
  ----------------------- ----------------------- -----------------------
  0.1                     02/12/2026              Initial draft based on
                                                  the confirmed Video
                                                  Shopping direction.

  -----------------------------------------------------------------------

------------------------------------------------------------------------

**Current next step:** VD-00 -- perform a read-only audit of the
existing SmartShop codebase and report findings. No implementation or
database changes are authorized by this draft.

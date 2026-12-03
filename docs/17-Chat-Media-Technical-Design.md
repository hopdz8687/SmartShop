# MSG-03A — Chat Media (Image / Video) Technical Design

> **Trạng thái tài liệu**: Bản thiết kế kỹ thuật (Audit & Design — chưa triển khai code/migration).  
> **Phạm vi**: MSG-03 (Gửi và nhận ảnh/video trong hệ thống Chat SmartShop).  
> **Tiền điều kiện**: MSG-01 (Avatar Sync) và MSG-02 (Participant Identity `USER` / `STORE` & Free Chat) đã hoàn thành.

---

## 1. Executive Summary

### 1.1 Mục tiêu
Mở rộng hệ thống nhắn tin SmartShop (hiện chỉ hỗ trợ tin nhắn `TEXT`) để người dùng (`CUSTOMER`, `SELLER`, `ADMIN`) có thể gửi và xem **ảnh** và **video** trong các cuộc hội thoại `USER ↔ USER`, `USER ↔ STORE` và `STORE ↔ STORE`, đồng thời bảo vệ tuyệt đối quyền riêng tư của tệp media theo tư cách thành viên hội thoại (`conversation_participants`).

### 1.2 Tóm tắt kiến trúc đề xuất
- **Tái sử dụng tối đa hạ tầng Media hiện có**: Tận dụng luồng upload 2 pha lên Cloudflare R2 (`MediaService`), bảng `media_files` / `media_links` / `media_delete_outbox`, kiểm tra magic bytes, quota tạm và job dọn dẹp tự động (`MediaCleanupService`, `MediaDeleteOutboxService`).
- **Mở rộng enum & bảo mật `PRIVATE`**: Thêm `MediaPurpose.CHAT_MEDIA` (ép buộc `MediaVisibility.PRIVATE`) và `MediaEntityType.MESSAGE`. Tuyệt đối không dùng `PUBLIC` URL cho dữ liệu hội thoại riêng tư.
- **Gửi tin nhắn nguyên tử (Atomic Transaction)**: Client upload file trước để lấy `mediaId` (`PENDING_ATTACH`), sau đó gọi `POST /api/v1/conversations/{id}/messages` kèm `mediaIds` (và `content` tùy chọn). `ChatService.sendMessage` tạo `Message` và gọi `MediaLinkService.attachMedia` trong **cùng một `@Transactional`**, đảm bảo không bao giờ có tin nhắn mồ côi hoặc media gắn lỗi.
- **Ủy quyền truy cập Media theo hội thoại**: Mở rộng `MediaAccessService` để khi `purpose = CHAT_MEDIA`, hệ thống xác minh `actorUserId` là thành viên hợp lệ của `Conversation` chứa `Message` đó trước khi cấp signed GET URL ngắn hạn (tối đa 600 giây).

---

## 2. Current Architecture Audit

Kiến trúc SmartShop tuân thủ **Modular Monolith + Layered Architecture** (`Controller -> Service -> Repository -> Entity`), sử dụng Java 21, Spring Boot, MariaDB 10.4.32 (Flyway migrations `V1`–`V10`), và ReactJS + Vite + TanStack Query + Axios ở Frontend.

- **Module `media`**: Quản lý upload, validation định dạng, lưu trữ Cloudflare R2 (`PUBLIC` và `PRIVATE` bucket), liên kết đa hình qua `media_links`, dọn rác định kỳ và xóa R2 qua Outbox pattern.
- **Module `chat`**: Đã nâng cấp ở MSG-02 (`V10__upgrade_chat_participant_identity.sql`) để tách danh tính tham gia (`conversation_participants` với `USER` / `STORE`) và danh tính người gửi trên từng tin nhắn (`messages.sender_identity_type`, `messages.sender_store_id`).

---

## 3. Media Infrastructure Audit

Các kết luận dưới đây được đối chiếu trực tiếp từ source code thực tế trong `backend/src/main/java/com/smartshop/modules/media/` và `frontend/src/features/media/`:

### 3.1 Trạng thái, Visibility và Vòng đời Upload (`MediaService`, `MediaValidationService`)
1. **Upload tạo `MediaFile` với trạng thái và visibility nào?**
   - `MediaService.uploadMedia(Long ownerUserId, MultipartFile file, MediaPurpose purpose)` (dòng 99–145) thực hiện 2 pha:
     - **Pha 1 (`executePhase1`)**: Khóa `User` bằng `userRepository.lockByIdForUpdate(ownerUserId)`, kiểm tra quota file tạm (`TEMP_QUOTA_STATUSES = [UPLOADING, PENDING_ATTACH]` với giới hạn mặc định `userTempMaxFiles = 20`, `userTempMaxBytes = 157,286,400` = 150 MB trong `MediaUploadProperties`), rồi lưu `MediaFile` với `status = MediaStatus.UPLOADING`, `uploadToken = UUID`, `expiresAt = now + 15 phút`.
     - **Transfer R2 (`transferToStorage`)**: Đẩy stream lên `CloudflareR2StorageProvider.putObject` vào bucket `publicBucket` hoặc `privateBucket` tùy theo `MediaVisibility`, đồng thời tính SHA-256 và `actualSizeBytes`.
     - **Pha 2 (`executePhase2OrCleanup`)**: Cập nhật điều kiện `markPendingAttachIfUploading` (`WHERE id = :id AND status = 'UPLOADING' AND upload_token = :uploadToken`) sang `status = MediaStatus.PENDING_ATTACH`, `upload_token = NULL`, `expires_at = now + 24 giờ`.
   - `MediaValidationService.resolveVisibility(MediaPurpose)` (dòng 66–72): Hiện chỉ `RETURN_EVIDENCE` là `MediaVisibility.PRIVATE`; toàn bộ 7 purpose còn lại (`USER_AVATAR`, `STORE_LOGO`, `STORE_COVER`, `PRODUCT_IMAGE`, `PRODUCT_REVIEW`, `STORE_REVIEW`, `VIDEO_SHOPPING`) là `MediaVisibility.PUBLIC`.

2. **Khi nào chuyển từ `PENDING_ATTACH` sang `ATTACHED`?**
   - Chỉ chuyển trong `MediaLinkService.attachMedia(actorUserId, entityType, entityId, items)` (dòng 119–217): sau khi khóa target entity và khóa các `MediaFile` hợp lệ, service set `media.setStatus(MediaStatus.ATTACHED)`, `expiresAt = null`, `uploadToken = null`, và tạo bản ghi `MediaLink`.

3. **Kiểm tra Media Ownership và Attach một lần**:
   - `MediaLinkService.attachMedia` (dòng 165–171) bắt buộc `media.getOwner().getId().equals(actorUserId)`. Nếu khác chủ sở hữu -> ném `403 ACCESS_DENIED`.
   - **Không thể attach lần nữa**: Dòng 172–178 yêu cầu `media.getStatus() == MediaStatus.PENDING_ATTACH`, và dòng 186–192 kiểm tra `mediaLinkRepository.existsByMediaId(media.getId())` (`409 MEDIA_ALREADY_ATTACHED`). Ngoài ra bảng `media_links` có `UNIQUE KEY uk_media_links_target (media_id, entity_type, entity_id)`.

4. **Lock, Transaction và Detach trong `MediaLinkService`**:
   - `@Transactional`: Khóa target entity `FOR UPDATE` **trước** (`lockAndAuthorizeTargetEntity`), sau đó khóa `media_files` theo thứ tự `id ASC FOR UPDATE` (`findAllByIdInForUpdateOrderByIdAsc`) để chống deadlock.
   - `detachMedia` (dòng 219–303): Xóa `MediaLink` khỏi DB (`deleteAllInBatch` + `flush`). Nếu `mediaLinkRepository.existsByMediaId(id)` vẫn còn link khác -> giữ `ATTACHED`. Nếu không còn link và `snapshotProtected == true` -> chuyển `RETAINED` (giữ file trên R2). Nếu `snapshotProtected == false` -> chuyển `PENDING_DELETE` và tạo bản ghi `MediaDeleteOutbox` (`PENDING`).

5. **Outbox xóa file R2 (`MediaDeleteOutboxService`, `MediaCleanupService`)**:
   - `MediaCleanupJob` chạy mỗi 5 phút (`300_000 ms`): gọi `MediaCleanupService.cleanupExpiredMedia()` để chuyển các bản ghi `UPLOADING` quá hạn (15 phút + 2 phút grace) và `PENDING_ATTACH` quá hạn (24 giờ) sang `PENDING_DELETE` và đẩy vào `media_delete_outbox`.
   - `MediaDeleteOutboxJob` chạy mỗi 30 giây (`30_000 ms`): `MediaDeleteOutboxService.processOutboxBatch()` claim task với lease 5 phút (`claim_token`, `locked_until`), gọi `storageProvider.deleteObject(visibility, storageKey)` trên R2 (idempotent với `404`/`NoSuchKeyException`), thành công thì đánh dấu `MediaFile` thành `DELETED`. Lỗi mạng/R2 sẽ retry tối đa 10 lần với backoff.

6. **Signed URL hiện tại (`MediaAccessService`, `MediaController`)**:
   - Endpoint `GET /api/v1/media/{mediaId}/access-url` (`MediaController.getAccessUrl`, dòng 47–62) hiện gọi thẳng `mediaAccessService.generateReturnEvidenceAccessUrl(mediaId, userId, isAdmin, ttlSeconds)`.
   - `MediaAccessService.verifyAccessInReadOnlyTx` (dòng 192–270) **hardcode** kiểm tra:
     - `media.getVisibility() == MediaVisibility.PRIVATE` **và** `media.getPurpose() == MediaPurpose.RETURN_EVIDENCE` (nếu khác -> ném `400 MEDIA_ACCESS_URL_NOT_SUPPORTED`).
     - `media.getStatus() == MediaStatus.ATTACHED`.
     - Link duy nhất tới `MediaEntityType.RETURN_REQUEST`, và người gọi phải là `ADMIN`, `customer` sở hữu `ReturnRequest`, hoặc `seller` của `Store` trong `ReturnRequest`.
   - TTL tối đa: `MAX_SIGNED_URL_TTL_SECONDS = 600` (10 phút), cấu hình mặc định `app.media.r2.signed-url-ttl-seconds=600`.
   - **Kết luận audit**: Không thể tái sử dụng nguyên trạng `MediaAccessService` cho Chat Media; bắt buộc mở rộng logic điều phối và phân quyền riêng cho `CHAT_MEDIA`.

7. **Giới hạn định dạng, magic bytes và kích thước hiện tại**:
   - `MediaValidationService.detectFormat` (dòng 118–145) đọc 64 byte đầu để kiểm tra magic bytes:
     - Ảnh: `image/jpeg` (`FF D8 FF`), `image/png` (`89 50 4E 47 0D 0A 1A 0A`), `image/webp` (`RIFF....WEBP`).
     - Video: `video/mp4` (`....ftyp`), `video/webm` (`1A 45 DF A3` + chuỗi `"webm"`).
   - `validateDeclaredContentType`: đối chiếu `Content-Type` khai báo với MIME thực tế từ magic bytes (bỏ qua nếu rỗng hoặc `application/octet-stream`).
   - Kích thước (`application.properties` & `MediaUploadProperties`):
     - Ảnh tối đa: **5 MB** (`5,242,880` bytes).
     - Video tối đa: **50 MB** (`52,428,800` bytes).
     - Spring multipart: `max-file-size=50MB`, `max-request-size=55MB`.

8. **Frontend Media hiện tại (`frontend/src/features/media/`)**:
   - `mediaApi.js`: có `uploadMedia(file, purpose, { onUploadProgress, signal })` (timeout 300s) và `getMediaAccessUrl(mediaId)`.
   - `useMediaUpload.js`: quản lý hàng đợi upload, progress %, retry, validate client-side qua `mediaValidation.js`.
   - `useMediaAccessUrl.js`: dùng TanStack Query cache signed URL với `staleTime = 8 phút`, `gcTime = 9 phút`.

---

## 4. Chat Architecture Audit

Đối chiếu trực tiếp từ `backend/src/main/java/com/smartshop/modules/chat/` và `frontend/src/features/chat/`:

1. **Tạo và truy vấn tin nhắn `TEXT`**:
   - `ChatService.sendMessage(userId, conversationId, SendMessageRequest)` (dòng 245–299): kiểm tra hội thoại tồn tại và `ConversationStatus.OPEN`, gọi `requireMemberParticipant(conversationId, userId)`, kiểm tra `User` active, nếu `senderParticipant.identityType == STORE` thì bắt buộc `Store` không bị soft-delete và `status == StoreStatus.ACTIVE`. Lưu `Message` với `messageType = MessageType.TEXT`, `content = request.getContent().trim()`, cập nhật `conversations.updated_at`.
   - `ChatService.getConversationMessages(userId, conversationId, pageable)` (dòng 228–243): gọi `requireMemberParticipant`, truy vấn `messageRepository.findWithSenderByConversationId` (có `@EntityGraph(attributePaths = {"sender", "senderStore"})`).

2. **Phân quyền đọc/gửi dựa trên `conversation_participants`**:
   - `ConversationParticipantRepository.findMemberConversationIds` & `ChatService.requireMemberParticipant`: Thành viên hợp lệ là bản ghi có `cp.user.id = :userId` và (`cp.identityType == USER` hoặc `cp.store != null && cp.store.deletedAt == null`).
   - Lưu ý: Khi Store bị `SUSPENDED` (chưa soft-delete), Seller vẫn **đọc được** lịch sử hội thoại nhưng bị chặn **gửi tin nhắn mới** bằng danh tính `STORE` (`409 STORE_NOT_ACTIVE`).

3. **Lưu trữ danh tính người gửi (`USER` / `STORE`)**:
   - `Message.java` (dòng 62–72): lưu `sender` (`User`), `senderIdentityType` (`MessageSenderIdentityType`: `USER`, `STORE`, `SYSTEM`), và `senderStore` (`Store`, nullable).

4. **Schema `messages` hiện tại (`V1__init_schema.sql` & `V10__upgrade_chat_participant_identity.sql`)**:
   - `messages.content`: `TEXT NOT NULL` (dòng 345 `V1`, không cho phép `NULL`).
   - `messages.message_type`: `ENUM('TEXT','IMAGE','SYSTEM') NOT NULL DEFAULT 'TEXT'` trong `V1` (chưa có `VIDEO` hay `MEDIA`). `MessageType.java` hiện chỉ có `TEXT`, `IMAGE`, `SYSTEM`.

5. **Phân trang, DTO và Frontend Polling**:
   - `ConversationController.getMessages` (`GET /api/v1/conversations/{id}/messages`): mặc định `size = 20`, frontend `chatApi.js` gọi `page=0, size=30` với `sort=createdAt,desc&sort=id,desc` rồi đảo ngược thứ tự khi hiển thị.
   - `MessageResponse`: trả `id`, `conversationId`, `senderId`, `senderName`, `senderAvatarUrl`, `senderIdentityType`, `senderStoreId`, `senderDisplayName`, `senderIdentityAvatarUrl`, `content`, `messageType`, `createdAt`. Chưa có danh sách media đính kèm.
   - `useChat.js`: polling danh sách hội thoại mỗi 8s (`refetchInterval: 8000`), polling tin nhắn mỗi 4s (`refetchInterval: 4000`).
   - Legacy compatibility: `POST /api/v1/conversations` với `{ storeId }` chỉ dùng để mở/tạo hội thoại; gửi/đọc tin nhắn đi qua `/conversations/{id}/messages` nên hoàn toàn tương thích ngược.

---

## 5. Proposed Business Flow

### 5.1 Quyết định kiến trúc cốt lõi: Upload-First + Atomic Attach
- **Luồng đề xuất**: **Upload Media trước -> Gửi Message sau**.
  1. Người dùng chọn ảnh/video trong `ChatThread` -> Frontend validate định dạng & kích thước -> gọi `POST /api/v1/media/upload` với `purpose = CHAT_MEDIA` (có progress bar).
  2. Backend lưu `MediaFile` với `visibility = PRIVATE`, `status = PENDING_ATTACH`, `expiresAt = now + 24h`, trả về `mediaId`.
  3. Người dùng bấm Gửi -> Frontend gọi `POST /api/v1/conversations/{id}/messages` với `{ content, mediaIds }`.
  4. `ChatService.sendMessage` mở **một transaction duy nhất**:
     - Kiểm tra quyền thành viên, trạng thái hội thoại `OPEN`, trạng thái `Store` nếu gửi bằng `STORE`.
     - Tạo & `saveAndFlush` bản ghi `Message` để lấy `messageId`.
     - Gọi `mediaLinkService.attachMedia(userId, MediaEntityType.MESSAGE, messageId, items)` để gắn `media_links` và chuyển `MediaFile` sang `ATTACHED`.
     - Nếu bất kỳ bước nào lỗi -> **rollback toàn bộ** (không có Message rỗng media, không có Media bị attach vào Message lỗi).
- **Tránh file mồ côi**: Nếu upload xong nhưng người dùng hủy không gửi hoặc `sendMessage` lỗi, file vẫn ở trạng thái `PENDING_ATTACH` và sẽ bị `MediaCleanupJob` + `MediaDeleteOutboxJob` tự động xóa khỏi R2 sau 24 giờ.
- **Không dùng lại Media giữa nhiều Message**: `MediaLinkService` đã khóa cứng chỉ cho phép attach khi `status == PENDING_ATTACH` và `!existsByMediaId`. Điều này ngăn việc một user lấy `mediaId` từ hội thoại khác để phát tán lại.

### 5.2 Sequence Diagram (Upload -> Send -> View Signed URL)

```mermaid
sequenceDiagram
    autonumber
    actor Sender as Người gửi (Frontend)
    participant MediaCtrl as MediaController / MediaService
    participant R2 as Cloudflare R2 (Private Bucket)
    participant ChatCtrl as ConversationController / ChatService
    participant LinkSvc as MediaLinkService
    actor Receiver as Người nhận (Frontend)
    participant AccessSvc as MediaAccessService

    Sender->>MediaCtrl: POST /api/v1/media/upload (file, purpose=CHAT_MEDIA)
    MediaCtrl->>R2: putObject (PRIVATE bucket)
    R2-->>MediaCtrl: ETag
    MediaCtrl-->>Sender: 201 Created { mediaId, status: PENDING_ATTACH }

    Sender->>ChatCtrl: POST /api/v1/conversations/{id}/messages { content, mediaIds }
    Note over ChatCtrl,LinkSvc: Single @Transactional boundary
    ChatCtrl->>ChatCtrl: Verify Conversation OPEN & Participant & Active Store
    ChatCtrl->>ChatCtrl: saveAndFlush(Message) -> messageId
    ChatCtrl->>LinkSvc: attachMedia(userId, MESSAGE, messageId, mediaIds)
    LinkSvc->>LinkSvc: Lock Message & MediaFiles (ORDER BY id ASC)
    LinkSvc->>LinkSvc: Verify owner=userId, PENDING_ATTACH, CHAT_MEDIA, limits
    LinkSvc-->>ChatCtrl: MediaFile -> ATTACHED + MediaLink created
    ChatCtrl-->>Sender: 201 Created MessageResponse (with media[])

    Receiver->>ChatCtrl: GET /api/v1/conversations/{id}/messages
    ChatCtrl-->>Receiver: Page<MessageResponse> (metadata media[], no raw R2 URL)
    Receiver->>AccessSvc: GET /api/v1/media/{mediaId}/access-url
    AccessSvc->>AccessSvc: Verify ATTACHED + linked to MESSAGE + actor is ConversationParticipant
    AccessSvc->>R2: Generate presigned GET URL (TTL <= 600s)
    AccessSvc-->>Receiver: 200 OK { url, expiresAt }
    Receiver->>R2: GET presigned URL (hiển thị ảnh / stream video)
```

---

## 6. Proposed Database Design

### 6.1 So sánh Visibility: `PRIVATE + Signed URL` vs `PUBLIC`

| Tiêu chí | Phương án 1: `MediaVisibility.PRIVATE` + Signed URL (Khuyến nghị) | Phương án 2: `MediaVisibility.PUBLIC` |
|---|---|---|
| **Bảo mật & rò rỉ URL** | URL có chữ ký hết hạn sau tối đa 600 giây; người ngoài có `mediaId` hoặc đoán key vẫn bị từ chối khi xin URL. | Bất kỳ ai có URL public đều xem được vĩnh viễn, không kiểm soát được quyền hội thoại. |
| **Thu hồi quyền truy cập** | Khi Store bị xóa mềm hoặc Message bị thu hồi (MSG-04), backend ngừng cấp signed URL mới ngay lập tức. | Không thể thu hồi quyền truy cập nếu URL đã bị lưu/chia sẻ. |
| **Tích hợp hạ tầng R2** | `CloudflareR2StorageProvider` và `privateBucket` đã có sẵn `generatePresignedGetUrl`. | Dùng `publicBucket`, đơn giản hơn nhưng vi phạm yêu cầu bảo mật hội thoại. |
| **Ảnh hưởng Frontend** | Frontend cần gọi `/api/v1/media/{mediaId}/access-url` (đã có sẵn `useMediaAccessUrlQuery` cache 8 phút). | Render trực tiếp `<img src={publicUrl}>`. |

**Khuyến nghị kỹ thuật**: Bắt buộc chọn **Phương án 1 (`MediaVisibility.PRIVATE` + Signed URL ngắn hạn)**.

### 6.2 Thay đổi Schema đề xuất (dự kiến cho Migration `V11` ở MSG-03B)

1. **Bảng `messages`**:
   - Cho phép `content` nullable để hỗ trợ tin nhắn chỉ có ảnh/video không kèm chữ:
     ```sql
     ALTER TABLE messages
       MODIFY COLUMN content TEXT NULL,
       MODIFY COLUMN message_type ENUM('TEXT','IMAGE','VIDEO','MEDIA','SYSTEM') NOT NULL DEFAULT 'TEXT';
     ```
   - **Giải thích `MessageType`**:
     - `TEXT`: Tin nhắn văn bản thuần (bắt buộc `content` không rỗng).
     - `IMAGE`: Tin nhắn chỉ chứa 1 hoặc nhiều ảnh (kèm `content` caption tùy chọn).
     - `VIDEO`: Tin nhắn chỉ chứa 1 hoặc nhiều video (kèm `content` caption tùy chọn).
     - `MEDIA`: Tin nhắn chứa hỗn hợp ảnh + video (nếu cho phép trộn trong cùng 1 tin nhắn), hoặc dùng `IMAGE`/`VIDEO`/`MEDIA` đồng nhất.
     - `SYSTEM`: Tin nhắn hệ thống (giữ nguyên).
2. **Quan hệ `Message <-> MediaFile` qua `media_links`**:
   - **Không tạo bảng nối mới**. Tái sử dụng hoàn toàn `media_links` (`entity_type = 'MESSAGE'`, `entity_id = messages.id`, `display_order` lưu thứ tự hiển thị 0..N-1).
   - `media_links` đã có `UNIQUE KEY uk_media_links_target (media_id, entity_type, entity_id)` và `KEY idx_media_links_entity_order (entity_type, entity_id, display_order)`.
3. **Không nhân bản metadata vào `messages`**:
   - `mime_type`, `size_bytes`, `original_filename`, `media_type` được đọc trực tiếp từ `media_files` thông qua `media_links` (`findEntityMediaLinksByEntityIds` để tránh N+1 query).
4. **Enum Java**:
   - `MediaPurpose`: thêm `CHAT_MEDIA` -> map `MediaVisibility.PRIVATE`, cho phép `IMAGE` và `VIDEO`.
   - `MediaEntityType`: thêm `MESSAGE` -> chỉ tương thích với `MediaPurpose.CHAT_MEDIA`.
   - `MessageType`: thêm `VIDEO` (và `MEDIA` nếu cho phép trộn ảnh + video).

---

## 7. Proposed API Design

### 7.1 Upload Chat Media (tái sử dụng endpoint hiện có)
- **Method & URL**: `POST /api/v1/media/upload` (`multipart/form-data`)
- **Request**: `file` (MultipartFile), `purpose=CHAT_MEDIA`
- **Response (`201 Created`)**:
  ```json
  {
    "success": true,
    "message": "Media uploaded successfully",
    "data": {
      "mediaId": 105,
      "visibility": "PRIVATE",
      "purpose": "CHAT_MEDIA",
      "mediaType": "IMAGE",
      "mimeType": "image/jpeg",
      "originalFilename": "photo.jpg",
      "sizeBytes": 245120,
      "checksumSha256": "...",
      "status": "PENDING_ATTACH",
      "publicUrl": null,
      "expiresAt": "2026-12-05T00:50:00"
    }
  }
  ```
- **Validation & Authorization**: Người dùng đã đăng nhập (`CUSTOMER`, `SELLER`, `ADMIN`); kiểm tra magic bytes, MIME, kích thước (ảnh <= 5 MB, video <= 50 MB), quota tạm (20 files / 150 MB).
- **Error codes**: `401 UNAUTHORIZED`, `400 MEDIA_EMPTY_FILE`, `400 MEDIA_UNSUPPORTED_FORMAT`, `400 MEDIA_MIME_MISMATCH`, `400 MEDIA_FILE_TOO_LARGE`, `400 MEDIA_QUOTA_EXCEEDED`.

### 7.2 Gửi Message kèm Media (mở rộng `POST /api/v1/conversations/{id}/messages`)
- **Method & URL**: `POST /api/v1/conversations/{id}/messages`
- **Request JSON**:
  ```json
  {
    "content": "Shop kiểm tra giúp mình đơn này nhé",
    "mediaIds": [105, 106]
  }
  ```
  - Tương thích ngược: Nếu client cũ chỉ gửi `{ "content": "Xin chào" }` (không có `mediaIds`), vẫn hoạt động như `TEXT`.
- **Validation**:
  - Phải có ít nhất một trong hai: `content` (non-blank, `<= 5000` ký tự) **hoặc** `mediaIds` (non-empty, tối đa theo giới hạn được duyệt).
  - Không trùng lặp `mediaId` trong `mediaIds`.
- **Authorization**:
  - `requireMemberParticipant(conversationId, userId)`.
  - Hội thoại phải ở trạng thái `OPEN`.
  - Nếu gửi bằng `STORE` identity: Store phải chưa xóa mềm và `status == ACTIVE`.
  - Trong `MediaLinkService.attachMedia`: mỗi `mediaId` phải thuộc về `userId` (`owner_user_id`), đang `PENDING_ATTACH`, `purpose == CHAT_MEDIA`, chưa gắn vào entity nào khác.
- **Transaction boundary**: Toàn bộ tạo `Message` + `attachMedia` + `touchUpdatedAt` nằm trong một `@Transactional` duy nhất của `ChatService.sendMessage`.
- **Error codes**: `401 UNAUTHORIZED`, `403 ACCESS_DENIED`, `409 CONVERSATION_CLOSED`, `409 STORE_NOT_ACTIVE`, `400 MEDIA_INVALID_STATUS`, `409 MEDIA_ALREADY_ATTACHED`, `400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED`, `400 INVALID_MESSAGE_PAYLOAD`.

### 7.3 Lấy danh sách Message kèm thông tin Media
- **Method & URL**: `GET /api/v1/conversations/{id}/messages`
- **Response item (`MessageResponse`)**:
  ```json
  {
    "id": 88,
    "conversationId": 12,
    "senderId": 5,
    "senderIdentityType": "USER",
    "senderDisplayName": "Nguyễn Văn A",
    "content": "Shop kiểm tra giúp mình đơn này nhé",
    "messageType": "IMAGE",
    "media": [
      {
        "mediaId": 105,
        "mediaType": "IMAGE",
        "mimeType": "image/jpeg",
        "originalFilename": "photo.jpg",
        "sizeBytes": 245120,
        "displayOrder": 0
      }
    ],
    "createdAt": "2026-12-04T00:52:00"
  }
  ```
- **Tối ưu truy vấn (tránh N+1)**: Sau khi lấy `Page<Message>`, `ChatService` thu thập danh sách `messageIds` và gọi 1 query batch `mediaLinkRepository.findEntityMediaLinksByEntityIds(MediaEntityType.MESSAGE, messageIds, MediaVisibility.PRIVATE, MediaPurpose.CHAT_MEDIA, MediaStatus.ATTACHED)` rồi map vào từng `MessageResponse`.
- **Cập nhật `ConversationResponse.lastMessageContent`**: Khi `lastMessage` là tin nhắn media không có `content`, hiển thị fallback thân thiện như `"[Hình ảnh]"` hoặc `"[Video]"` ở danh sách hội thoại.

### 7.4 Cấp Signed URL xem Chat Media
- **Method & URL**: `GET /api/v1/media/{mediaId}/access-url?ttlSeconds=600` (tái sử dụng endpoint, mở rộng `MediaAccessService`)
- **Authorization**:
  - Xác minh `MediaFile` có `visibility == PRIVATE`, `purpose == CHAT_MEDIA`, `status == ATTACHED`.
  - Tìm `MediaLink` duy nhất với `entityType == MESSAGE`.
  - Truy vấn `Message` -> `Conversation` -> kiểm tra `actorUserId` là thành viên hợp lệ trong `conversation_participants` (`USER` hoặc `STORE` chưa bị xóa mềm).
  - **Quan trọng**: Trả `404 MEDIA_NOT_FOUND` (che giấu sự tồn tại của tài nguyên) nếu người gọi không thuộc hội thoại.
- **Response (`200 OK`)**: `{ "url": "https://...", "expiresAt": "..." }`.

---

## 8. Media Upload & Attachment Lifecycle

1. `UPLOADING` (TTL 15 phút) -> transfer R2 thành công -> `PENDING_ATTACH` (TTL 24 giờ).
2. `PENDING_ATTACH` -> `ChatService.sendMessage` gọi `MediaLinkService.attachMedia` -> `ATTACHED` (`expiresAt = null`).
3. Nếu người dùng hủy trước khi gửi hoặc `sendMessage` rollback -> file giữ nguyên `PENDING_ATTACH`, hết hạn 24h sẽ được `MediaCleanupJob` chuyển `PENDING_DELETE` -> `MediaDeleteOutboxJob` xóa trên R2 -> `DELETED`.
4. **Chuẩn bị cho MSG-04 (Xóa / Thu hồi tin nhắn)**:
   - Khi thu hồi/xóa mềm `Message` ở MSG-04, `ChatService` gọi `MediaLinkService.detachMedia(actorUserId, MediaEntityType.MESSAGE, messageId, mediaIds)`.
   - Vì `MediaLinkService.detachMedia` kiểm tra `mediaLinkRepository.existsByMediaId(id)` và `snapshotProtected` trước khi đẩy vào `media_delete_outbox`, sẽ không bao giờ xóa nhầm file nếu còn tham chiếu khác.

---

## 9. Private Media Access & Authorization

Mọi kiểm tra quyền xem Chat Media phải đi qua `conversation_participants` của hội thoại chứa tin nhắn đó:

| Trường hợp | Hành vi hệ thống |
|---|---|
| User ngoài hội thoại biết `mediaId` | Từ chối với `404 MEDIA_NOT_FOUND` (không lộ `mediaId` có tồn tại hay không). |
| Thành viên hội thoại khác biết `mediaId` | Kiểm tra `conversation_participants` theo `message.conversation_id` -> không phải thành viên -> `404 MEDIA_NOT_FOUND`. |
| `ADMIN` không thuộc hội thoại | **Không** cho phép bypass như `RETURN_EVIDENCE`; chỉ xem được nếu `ADMIN` thực sự là participant của hội thoại đó. |
| Seller gửi bằng `STORE` identity | Cả người gửi (`STORE` participant) và người nhận (`USER`/`STORE` participant) đều xem được media. |
| Seller gửi bằng `USER` identity | Chỉ thành viên của hội thoại `USER ↔ ...` đó mới xem được; không trộn quyền sang `STORE` identity. |
| Store bị `SUSPENDED` | Thành viên vẫn **xem được** media lịch sử trong hội thoại đã mở, nhưng bị chặn **gửi** tin nhắn/media mới bằng `STORE` identity (`409 STORE_NOT_ACTIVE`). |
| Store bị soft-delete (`deletedAt != null`) | Thành viên `STORE` mất quyền truy cập hội thoại -> không xin được signed URL mới. |
| Media thuộc user khác (chưa attach) | `MediaLinkService.attachMedia` chặn ngay bước gửi tin nhắn (`403 ACCESS_DENIED`). |
| Media đã `ATTACHED` vào entity khác | `MediaLinkService.attachMedia` chặn (`400 MEDIA_INVALID_STATUS` / `409 MEDIA_ALREADY_ATTACHED`). |
| Media hết hạn (`PENDING_DELETE` / `DELETED`) | Không thể attach khi gửi tin nhắn (`400 MEDIA_INVALID_STATUS`) và không thể xin signed URL (`404 MEDIA_NOT_FOUND`). |

---

## 10. Error Handling, Retry & Cleanup

- **Lỗi upload lên R2**: `MediaService` tự đánh dấu `PENDING_DELETE` + tạo `MediaDeleteOutbox` để `MediaDeleteOutboxJob` dọn dẹp R2 (tránh rác trên bucket nếu transfer đứt giữa chừng).
- **Lỗi `sendMessage` sau khi upload xong**: Client giữ lại `mediaId` trong hàng đợi composer (nếu lỗi tạm thời như mạng/5xx) để cho phép người dùng bấm Gửi lại mà không cần upload lại file; nếu lỗi `CONVERSATION_CLOSED` hoặc `STORE_NOT_ACTIVE`, hiển thị thông báo rõ ràng.
- **Lỗi tải ảnh/video khi hết hạn signed URL**: `useMediaAccessUrlQuery` cache 8 phút (nhỏ hơn TTL 10 phút); khi lỗi `403` từ R2 (URL hết hạn do tab mở lâu), component hiển thị nút/tự động `refetch()` `/media/{mediaId}/access-url`.

---

## 11. Frontend UX Proposal

Đề xuất mở rộng [ChatThread.jsx](file:///c:/Projects/SmartShop/frontend/src/features/chat/components/ChatThread.jsx) (không ảnh hưởng luồng gửi `TEXT` hiện tại):
1. **Nút đính kèm**: Icon kẹp giấy / ảnh cạnh ô nhập liệu trong composer, mở file picker (`accept` ảnh JPG/PNG/WebP và video MP4/WebM).
2. **Preview & Upload Progress trước khi gửi**:
   - Hiển thị hàng preview thumbnail ảnh/video ngay phía trên `<textarea>`.
   - Thanh tiến trình `%` cho từng file đang upload, nút `X` để gỡ bỏ file khỏi hàng chờ, và nút `Thử lại` nếu upload lỗi.
   - Nút `Gửi` bị disable khi có file đang `uploading` hoặc khi cả `draft.trim()` và danh sách media thành công đều rỗng.
3. **Hiển thị trong khung chat**:
   - Tin nhắn có ảnh: grid thumbnail bo góc trong bubble chat, click mở lightbox xem full-size.
   - Tin nhắn có video: `<video controls preload="metadata">` bo góc, giới hạn kích thước khung.
   - Lazy-load signed URL: chỉ gọi `useMediaAccessUrlQuery(mediaId)` khi message hiển thị, có skeleton loading và fallback khi lỗi tải.
4. **Responsive**: Tối ưu kích thước grid preview và bubble media trên màn hình Mobile (`max-w-[80%]`) và Desktop (`max-w-[70%]`).

---

## 12. Security Threat Analysis

1. **IDOR qua `mediaId` hoặc `messageId`**: Bị chặn bởi kiểm tra `conversation_participants` trên `MediaAccessService` và `owner_user_id` trên `MediaLinkService.attachMedia`.
2. **Rò rỉ URL công khai**: Loại bỏ hoàn toàn bằng `MediaVisibility.PRIVATE` và bucket private trên R2; URL ký chỉ có hiệu lực tối đa 600 giây.
3. **Upload file giả mạo MIME (e.g., HTML/JS/exe đổi đuôi `.jpg`)**: Đã được `MediaValidationService.detectFormat` chặn bằng kiểm tra magic bytes 64 byte đầu + đối chiếu `Content-Type`.
4. **Tấn công cạn kiệt dung lượng (Storage DoS)**: Đã được chặn bởi quota file tạm (`20 files / 150 MB` per user) và `MediaCleanupJob` dọn file mồ côi sau 24 giờ.
5. **Cross-identity leakage (`USER` vs `STORE`)**: `ChatService.sendMessage` dùng `requireMemberParticipant` và lưu `senderIdentityType` + `senderStoreId` trên `Message`, không trộn lẫn hai danh tính của cùng một Seller.

---

## 13. Testing Strategy

- **Backend Integration Tests (`ChatMediaIntegrationTest` / mở rộng `ChatIntegrationTest`)**:
  - Upload `CHAT_MEDIA` (ảnh/video) -> kiểm tra `visibility == PRIVATE`, `status == PENDING_ATTACH`.
  - Gửi tin nhắn kèm `mediaIds` thành công (`USER ↔ USER`, `USER ↔ STORE`, `STORE ↔ STORE`), kiểm tra `Message` và `MediaLink` cùng `ATTACHED`.
  - Gửi tin nhắn với `mediaId` của user khác -> `403 ACCESS_DENIED` và không tạo `Message`.
  - Gửi tin nhắn với `mediaId` đã `ATTACHED` -> `400 MEDIA_INVALID_STATUS` / `409 MEDIA_ALREADY_ATTACHED`.
  - Rollback nguyên tử: giả lập lỗi attach giữa chừng -> không tồn tại `Message` rác.
  - Xin signed URL: thành viên hội thoại -> `200 OK`; người ngoài hội thoại / Admin ngoài hội thoại / Store đã soft-delete -> `404 MEDIA_NOT_FOUND`.
  - Store `SUSPENDED`: vẫn xin được signed URL xem media cũ, nhưng bị chặn gửi media mới bằng `STORE` identity (`409 STORE_NOT_ACTIVE`).
- **Frontend**: `oxlint`, `vite build`, và kiểm tra thủ công desktop/mobile cho preview, progress, retry, lightbox/video player.

---

## 14. Migration & Rollback Strategy

- **Migration đề xuất (MSG-03B)**: `V11__add_chat_media_support.sql`
  - Chỉ `ALTER TABLE messages MODIFY COLUMN content TEXT NULL, MODIFY COLUMN message_type ENUM('TEXT','IMAGE','VIDEO','MEDIA','SYSTEM') NOT NULL DEFAULT 'TEXT';`
  - Không làm thay đổi dữ liệu tin nhắn `TEXT` / `SYSTEM` hiện có.
- **Rollback**:
  - Trước khi có dữ liệu `VIDEO`/`MEDIA`/`content IS NULL` trên production, có thể rollback bằng cách revert code Backend/Frontend (cột `content` nullable không làm hỏng code cũ miễn là code cũ luôn ghi non-null).
  - Nếu đã có dữ liệu `content IS NULL`, khi rollback schema cần backfill `UPDATE messages SET content = '' WHERE content IS NULL` trước khi đặt lại `NOT NULL`.

---

## 15. Open Questions / Decisions Required

Phân biệt rõ:
- **Đã khóa trước đó**: Dùng `MediaVisibility.PRIVATE` + signed URL (yêu cầu bảo mật MSG-03A), giữ `conversation_participants` làm nguồn phân quyền duy nhất, giữ tương thích legacy `{ storeId }`.
- **Đề xuất kỹ thuật của Agent & Câu hỏi nghiệp vụ chờ chủ dự án phê duyệt**:

| # | Câu hỏi nghiệp vụ | Đề xuất kỹ thuật của Agent | Trade-off cần chủ dự án chốt |
|---|---|---|---|
| 1 | **Một tin nhắn tối đa bao nhiêu file?** | Tối đa **5 file** (giống `PRODUCT_REVIEW` / `RETURN_EVIDENCE`). | 5 file cân bằng tốt giữa UX gửi nhiều ảnh và hiệu năng render/polling; tăng lên 10 sẽ nặng payload và chậm render bubble. |
| 2 | **Một tin nhắn có được chứa đồng thời ảnh và video không?** | **Có** (dùng `MessageType.MEDIA` khi trộn, hoặc `IMAGE`/`VIDEO` khi thuần loại). | Cho phép trộn tiện cho người dùng gửi bộ bằng chứng/sản phẩm trong 1 lần bấm; nếu cấm trộn sẽ đơn giản UI hơn nhưng ép người dùng gửi 2 tin. |
| 3 | **Có giới hạn số video trong một tin nhắn không?** | Tối đa **1 video** mỗi tin nhắn (giống `RETURN_EVIDENCE` / `REVIEW`). | Video tối đa 50 MB; cho phép nhiều video trong 1 tin nhắn dễ gây nghẽn băng thông upload và nặng trình duyệt khi render `<video>`. |
| 4 | **Dùng `PRIVATE + signed URL` có phải phương án được chốt không?** | **Khuyến nghị bắt buộc dùng `PRIVATE + signed URL`** (TTL <= 600s). | Bảo vệ quyền riêng tư hội thoại; đánh đổi thêm 1 request nhẹ lấy signed URL (đã có cache 8 phút ở `useMediaAccessUrlQuery`). |
| 5 | **Có cần hiển thị preview trước khi gửi không?** | **Có** (hiển thị thumbnail + progress + nút xóa/retry trước khi bấm Gửi). | Giúp người dùng kiểm tra đúng ảnh/video trước khi gửi; không preview sẽ gửi nhầm nhiều hơn. |
| 6 | **Khi gửi nhiều file, hệ thống gửi thành 1 Message hay nhiều Message?** | Gửi thành **1 Message** chứa nhiều `mediaIds` (kèm 1 `content` chung nếu có). | Giữ lịch sử chat gọn gàng, đúng mô hình `media_links` (`display_order`) và dễ thu hồi đồng bộ ở MSG-04; gửi nhiều Message sẽ làm loãng danh sách tin nhắn. |
| 7 | **Giới hạn kích thước hiện tại (Ảnh 5 MB, Video 50 MB) có phù hợp với Chat không?** | **Giữ nguyên 5 MB (ảnh) và 50 MB (video)** để đồng bộ với cấu hình `MediaUploadProperties` và Spring multipart hiện tại. | Không phải đổi cấu hình hạ tầng/nginx/Spring; nếu muốn nén ảnh hoặc giảm video xuống 20–30 MB để chat nhanh hơn thì cần cấu hình giới hạn riêng cho `CHAT_MEDIA`. |

---

## 16. Recommended Implementation Breakdown

- **MSG-03B (Backend & Database)**:
  1. Tạo Flyway migration `V11` (`messages.content` nullable, mở rộng `message_type`).
  2. Cập nhật enums (`MediaPurpose.CHAT_MEDIA`, `MediaEntityType.MESSAGE`, `MessageType`).
  3. Cập nhật `MediaValidationService` (`CHAT_MEDIA` -> `PRIVATE`, hỗ trợ `IMAGE` + `VIDEO`) và `MediaLinkService` (`MESSAGE` lock/authorize/limits).
  4. Mở rộng `MediaAccessService` hỗ trợ `CHAT_MEDIA` kiểm tra `conversation_participants` qua `Message`.
  5. Cập nhật `SendMessageRequest`, `MessageResponse` (thêm `List<ChatMediaItemDto> media`), `ChatService.sendMessage` & `getConversationMessages` (batch fetch `media_links` tránh N+1).
  6. Viết `ChatMediaIntegrationTest` bao phủ toàn bộ ma trận bảo mật & rollback.
- **MSG-03C (Frontend)**:
  1. Mở rộng `mediaValidation.js` hỗ trợ `CHAT_MEDIA`.
  2. Cập nhật `chatApi.js` / `useChat.js` gửi `mediaIds`.
  3. Xây dựng composer đính kèm, preview, progress bar, retry và component render ảnh (lightbox) + video (`useMediaAccessUrlQuery`) trong `ChatThread.jsx`.
  4. Kiểm tra `oxlint`, `vite build` và E2E trên Desktop/Mobile.

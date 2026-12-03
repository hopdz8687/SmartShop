# MSG-03A — Chat Media (Image / Video) Technical Design (Final)

> **Trạng thái tài liệu**: Bản thiết kế kỹ thuật hoàn chỉnh (đã khóa toàn bộ Business Decisions bởi chủ dự án — sẵn sàng để triển khai MSG-03B / MSG-03C).  
> **Phạm vi**: MSG-03 (Gửi và nhận ảnh/video trong hệ thống Chat SmartShop).  
> **Tiền điều kiện**: MSG-01 (Avatar Sync) và MSG-02 (Participant Identity `USER` / `STORE` & Free Chat) đã hoàn thành.  
> **Lưu ý**: Tài liệu phân biệt rõ **Hiện trạng source code** và **Thiết kế đề xuất cho MSG-03B/C**.

---

## 1. Executive Summary & Phạm vi MSG-03

### 1.1 Phạm vi thuộc MSG-03
- Cho phép người dùng hợp lệ (`CUSTOMER`, `SELLER`, `ADMIN`) gửi và xem **ảnh** (`JPG`, `PNG`, `WebP`) và **video** (`MP4`, `WebM`) trong các cuộc hội thoại `USER ↔ USER`, `USER ↔ STORE`, `STORE ↔ STORE`.
- Hỗ trợ gửi **tối đa 5 file trong một `Message`** (có thể kèm `content` văn bản hoặc không), cho phép kết hợp ảnh và video (tối đa **1 video** mỗi tin nhắn).
- Lưu trữ ở chế độ `MediaVisibility.PRIVATE` trên Cloudflare R2 và cấp quyền xem qua **Signed URL ngắn hạn** sau khi xác minh tư cách thành viên hội thoại (`conversation_participants`).

### 1.2 Ngoài phạm vi MSG-03
- Xóa phía mình / thu hồi tin nhắn (**MSG-04** — thiết kế này chỉ chuẩn bị sẵn quy tắc `detachMedia` để MSG-04 tái sử dụng).
- Real-time WebSocket / STOMP (**Future Scope** — tiếp tục dùng REST polling).
- Nén/transcode video phía server, lưu binary trong MariaDB, hoặc thay đổi luồng legacy tạo hội thoại `{ storeId }`.

---

## 2. Approved Business Decisions (Đã được chủ dự án phê duyệt)

| Hạng mục | Quyết định đã khóa |
|---|---|
| Số file tối đa mỗi tin nhắn | **5** |
| Kết hợp ảnh và video | **Cho phép** |
| Số video tối đa mỗi tin nhắn | **1** |
| Định dạng ảnh | **JPG, PNG, WebP** |
| Dung lượng ảnh | **Tối đa 5 MB/file** (`5,242,880` bytes) |
| Định dạng video | **MP4, WebM** |
| Dung lượng video | **Tối đa 50 MB/file** (`52,428,800` bytes) |
| Chế độ lưu trữ | **`PRIVATE`** |
| Cơ chế truy cập | **Signed URL** |
| Xem trước trước khi gửi | **Có** |
| Cách gửi | **Nhiều file trong cùng một `Message`** |

> **Nguyên tắc bắt buộc**: Backend phải tự kiểm tra toàn bộ giới hạn (số file, số video, dung lượng từng file, tổng dung lượng request/quota, MIME thực tế từ magic bytes, quyền sở hữu Media và quyền tham gia hội thoại). Không bao giờ tin tưởng kiểm tra ở Frontend.

---

## 3. Current Architecture & Infrastructure Audit

### 3.1 Hạ tầng Media hiện có (`backend/.../modules/media/`)
- **Upload 2 pha (`MediaService.uploadMedia`, dòng 99–145)**:
  - Pha 1 (`executePhase1`): Khóa `User` (`userRepository.lockByIdForUpdate`), kiểm tra quota file tạm (`UPLOADING` + `PENDING_ATTACH` tối đa **20 files** và **150 MB** = `157,286,400` bytes theo `MediaUploadProperties`), lưu `MediaFile` ở trạng thái `UPLOADING`, `uploadToken = UUID`, `expiresAt = now + 15 phút`.
  - Transfer (`transferToStorage`): Stream lên `CloudflareR2StorageProvider.putObject` (tính SHA-256 và `actualSizeBytes`).
  - Pha 2 (`executePhase2OrCleanup`): Cập nhật điều kiện `markPendingAttachIfUploading` sang `PENDING_ATTACH`, `expiresAt = now + 24 giờ`, `uploadToken = NULL`. Nếu lỗi transfer hoặc hết lease -> `PENDING_DELETE` + `MediaDeleteOutbox`.
- **Validation (`MediaValidationService`, dòng 29–200)**:
  - Kiểm tra magic bytes 64 byte đầu (`detectFormat`): JPG (`FF D8 FF`), PNG (`89 50 4E 47 0D 0A 1A 0A`), WebP (`RIFF....WEBP`), MP4 (`....ftyp`), WebM (`1A 45 DF A3` + `"webm"`).
  - Đối chiếu `Content-Type` khai báo với MIME thực tế (`validateDeclaredContentType`).
  - Kích thước: Ảnh <= 5 MB, Video <= 50 MB (`spring.servlet.multipart.max-file-size=50MB`, `max-request-size=55MB` trong `application.properties`).
  - `resolveVisibility(MediaPurpose)`: Hiện chỉ `RETURN_EVIDENCE` là `PRIVATE`; các purpose khác là `PUBLIC`.
- **Attach/Detach (`MediaLinkService`, dòng 119–423)**:
  - `@Transactional` (propagation mặc định `REQUIRED`).
  - Thứ tự khóa: Khóa target entity `FOR UPDATE` trước (`lockAndAuthorizeTargetEntity`), sau đó khóa `media_files` theo `id ASC FOR UPDATE` (`findAllByIdInForUpdateOrderByIdAsc`) để chống deadlock.
  - Bắt buộc `media.owner.id == actorUserId`, `status == PENDING_ATTACH`, `isPurposeCompatibleWithEntityType`, và `!mediaLinkRepository.existsByMediaId(id)`.
  - Hiện tại `MediaEntityType` gồm `USER, STORE, PRODUCT, PRODUCT_REVIEW, STORE_REVIEW, RETURN_REQUEST, VIDEO` — **chưa hỗ trợ `MESSAGE`**.
  - Hiện tại `MediaLinkService.validateEntityMediaLimits` kiểm tra giới hạn riêng từng cặp `(purpose, mediaType)`, **chưa có kiểm tra tổng số file gộp (`IMAGE + VIDEO <= 5`)**.
- **Cleanup & Outbox (`MediaCleanupService`, `MediaDeleteOutboxService`)**:
  - `MediaCleanupJob` (mỗi 5 phút): chuyển `UPLOADING` quá hạn (15m + 2m grace) và `PENDING_ATTACH` quá hạn (24h) sang `PENDING_DELETE` và tạo `MediaDeleteOutbox` (`PENDING`).
  - `MediaDeleteOutboxJob` (mỗi 30 giây): claim task với lease 5 phút, gọi `storageProvider.deleteObject` trên R2 (idempotent với 404/`NoSuchKeyException`), đánh dấu `DELETED` (tối đa 10 lần retry).
- **Signed URL (`MediaAccessService`, `MediaController`, `CloudflareR2StorageProvider`)**:
  - `GET /api/v1/media/{mediaId}/access-url` hiện hardcode gọi `generateReturnEvidenceAccessUrl`.
  - `CloudflareR2StorageProvider.generatePresignedGetUrl` dùng `S3Presigner.presignGetObject` tạo URL ký ngắn hạn (tối đa `MAX_SIGNED_URL_TTL_SECONDS = 600` giây).

### 3.2 Hệ thống Chat hiện có (`backend/.../modules/chat/` & `frontend/.../features/chat/`)
- **Schema hiện tại (`V1__init_schema.sql` & `V10__upgrade_chat_participant_identity.sql`)**:
  - `messages.content`: `TEXT NOT NULL`.
  - `messages.message_type`: `ENUM('TEXT','IMAGE','SYSTEM') NOT NULL DEFAULT 'TEXT'`.
  - `messages.sender_identity_type`: `VARCHAR(20) NOT NULL` (`USER`, `STORE`, `SYSTEM`); `sender_store_id`: `BIGINT NULL`.
- **Service & Transaction (`ChatService`, dòng 228–299)**:
  - `ChatService.sendMessage` có `@Transactional` (mặc định `REQUIRED`).
  - Kiểm tra hội thoại `OPEN`, gọi `requireMemberParticipant(conversationId, userId)` (dựa trên `conversation_participants`, không dùng `customer_id`/`store_id` legacy), kiểm tra `User` active và nếu `STORE` identity thì bắt buộc `Store` chưa soft-delete và `status == StoreStatus.ACTIVE`.
- **Frontend (`chatApi.js`, `useChat.js`, `ChatThread.jsx`)**:
  - Polling `conversations` (8s) và `messages` (4s); `useMediaAccessUrlQuery` cache signed URL 8 phút (`staleTime = 8m`, `gcTime = 9m`).

---

## 4. Phân tích chuyên sâu 4 vấn đề kỹ thuật bắt buộc

### 4.1 Vấn đề A — `MediaLinkService` hỗ trợ `MESSAGE`
Hiện tại `MediaEntityType` và `MediaLinkService` **chưa hỗ trợ `MESSAGE`**. Không được phép chỉ thêm enum `MESSAGE` mà bỏ qua khóa và phân quyền. Cần triển khai đầy đủ:
1. **Enum**:
   - Thêm `MediaPurpose.CHAT_MEDIA` (map `MediaVisibility.PRIVATE`, cho phép `IMAGE` và `VIDEO`).
   - Thêm `MediaEntityType.MESSAGE` (chỉ tương thích với `MediaPurpose.CHAT_MEDIA`).
2. **Entity Locking**:
   - Bổ sung trên `MessageRepository`:
     ```java
     @Lock(LockModeType.PESSIMISTIC_WRITE)
     @Query("SELECT m FROM Message m WHERE m.id = :id")
     Optional<Message> lockByIdForUpdate(@Param("id") Long id);
     ```
3. **Xác định Conversation & Authorization trong `lockAndAuthorizeTargetEntity(actorUserId, MediaEntityType.MESSAGE, messageId)`**:
   - Khóa `Message` `FOR UPDATE` -> lấy `conversationId = message.getConversation().getId()`.
   - Kiểm tra `message.getSender().getId().equals(actorUserId)` (người dùng không được phép attach/detach media vào tin nhắn của người khác).
   - Kiểm tra `actorUserId` còn là thành viên hợp lệ của `conversationId` qua `ConversationParticipantRepository`: tồn tại bản ghi `cp` có `cp.conversation.id = conversationId` và `cp.user.id = actorUserId` với (`cp.identityType == USER` hoặc `cp.store != null && cp.store.deletedAt == null`).
4. **Giới hạn số lượng kết hợp (`IMAGE + VIDEO <= 5`, `VIDEO <= 1`)**:
   - Trong `MediaLinkService.validateEntityMediaLimits`, ngoài kiểm tra `IMAGE <= 5` và `VIDEO <= 1` riêng lẻ, bắt buộc kiểm tra thêm **tổng số file gắn vào cùng `MESSAGE`** (`existingTotal + incomingTotal <= 5`).
5. **Tương thích MSG-04 (Xóa / Thu hồi Message)**:
   - Khi thu hồi hoặc xóa Message ở MSG-04, `ChatService` phải gọi `mediaLinkService.detachMedia(actorUserId, MediaEntityType.MESSAGE, messageId, mediaIds)` trước khi đánh dấu xóa/thu hồi `Message`, tận dụng đúng logic kiểm tra `existsByMediaId` và đẩy `MediaDeleteOutbox` của `MediaLinkService`.

### 4.2 Vấn đề B — Transaction giữa `ChatService` và `MediaLinkService`
- **Transaction Boundary**:
  - `ChatService.sendMessage()` dùng `@Transactional` (propagation mặc định `REQUIRED`).
  - `MediaLinkService.attachMedia()` dùng `@Transactional` (propagation mặc định `REQUIRED`).
  - **Không có `REQUIRES_NEW` hay `TransactionTemplate` lồng nhau** trong hai method này, do đó `attachMedia()` **tham gia trực tiếp vào cùng một database transaction** với `sendMessage()`.
- **Thứ tự thực thi trong transaction `sendMessage`**:
  1. Kiểm tra hội thoại `OPEN`, `requireMemberParticipant`, `User` active, `Store` active nếu gửi bằng `STORE`.
  2. Validate payload: bắt buộc có `content` (non-blank) hoặc `mediaIds` (non-empty); nếu có `mediaIds` thì kiểm tra không trùng lặp, tổng `<= 5`.
  3. Tạo `Message` -> `messageRepository.saveAndFlush(message)` để lấy `message.id` (vẫn nằm trong transaction chưa commit).
  4. Nếu có `mediaIds`: gọi `mediaLinkService.attachMedia(userId, MediaEntityType.MESSAGE, saved.getId(), items)`.
  5. Gọi `conversationRepository.touchUpdatedAt(conversationId, LocalDateTime.now())`.
- **Đảm bảo Rollback toàn phần**:
  - Nếu file thứ `k` trong `mediaIds` thất bại (không phải `owner`, không ở `PENDING_ATTACH`, đã gắn entity khác, vượt quá 5 file hoặc quá 1 video), `MediaLinkService` ném `RuntimeException` (`BusinessException` / `ResourceNotFoundException`).
  - Spring đánh dấu transaction rollback-only và **rollback toàn bộ**: bản ghi `messages` vừa insert, mọi `media_links` đã insert trước đó trong batch, cập nhật `media_files.status = ATTACHED`, và `conversations.updated_at`. Không bao giờ có `Message` mồ côi hoặc commit một phần.
- **Xử lý Media Orphan khi upload R2 thành công nhưng gửi Message thất bại**:
  - Vì upload R2 (`POST /api/v1/media/upload`) chạy ở một HTTP request trước đó và commit `MediaFile` ở trạng thái `PENDING_ATTACH` (`expires_at = now + 24h`), việc `sendMessage` rollback **không làm mất hoặc làm hỏng trạng thái** của `MediaFile` — nó vẫn ở `PENDING_ATTACH`.
  - Người dùng có thể bấm Gửi lại nếu lỗi tạm thời, hoặc bỏ qua thì sau 24 giờ `MediaCleanupJob` chuyển sang `PENDING_DELETE` và `MediaDeleteOutboxJob` tự động xóa file trên R2.

### 4.3 Vấn đề C — Signed URL và khả năng thu hồi trên Cloudflare R2
- **Bản chất Signed URL của R2**: `CloudflareR2StorageProvider.generatePresignedGetUrl` tạo URL có chữ ký mật mã học bằng `S3Presigner`. **Cloudflare R2 không có cơ chế thu hồi tức thì một presigned URL đã phát hành trước thời điểm hết hạn.**
- **Hệ quả bảo mật**:
  - Nếu một user bị mất quyền truy cập hội thoại (ví dụ Store bị soft-delete) hoặc tin nhắn bị thu hồi (MSG-04), việc detach/xóa liên kết **chỉ ngăn hệ thống cấp Signed URL mới**; URL đã cấp trước đó vẫn có thể truy cập được cho đến khi hết TTL (hoặc cho đến khi `MediaDeleteOutboxJob` xóa hẳn object trên R2).
- **Quy tắc bắt buộc để giảm thiểu rủi ro**:
  1. **TTL ngắn hạn**: Sử dụng cấu hình hiện tại `signedUrlTtlSeconds = 600` (10 phút, tối đa `600s`); Frontend `useMediaAccessUrlQuery` cache `staleTime = 8 phút` trong bộ nhớ RAM (React Query), không lưu vào `localStorage`/`sessionStorage`.
  2. **Không lưu Signed URL trong Database**: Cột `media_files` và DTO `MessageResponse` tuyệt đối không chứa signed URL hay raw `storageKey`.
  3. **Xác thực lại mỗi lần cấp URL**: Mỗi request `GET /api/v1/media/{mediaId}/access-url` đều chạy qua `MediaAccessService` để kiểm tra `MediaStatus == ATTACHED`, `MediaEntityType.MESSAGE`, và `actorUserId` **hiện tại vẫn là thành viên** của `Conversation` đó.
  4. **Không bypass cho Admin ngoài hội thoại**: Khác với `RETURN_EVIDENCE`, đối với `CHAT_MEDIA`, tài khoản `ADMIN` **không được xem** nếu không phải `ConversationParticipant` của hội thoại đó.

### 4.4 Vấn đề D — Thống nhất `MessageType`
- **Hiện trạng**: `MessageType` có `TEXT, IMAGE, SYSTEM`; bảng `messages` có `ENUM('TEXT','IMAGE','SYSTEM')` và `content TEXT NOT NULL`.
- **Mô hình thống nhất đề xuất**: Mở rộng `MessageType` thành `TEXT`, `IMAGE`, `VIDEO`, `MEDIA`, `SYSTEM` (đại diện cho **loại nội dung chính của Message**, mỗi tin nhắn là **1 bản ghi `Message` duy nhất**):

| Trường hợp gửi | `content` | Attachments | `MessageType` lưu DB |
|---|---|---|---|
| Chỉ văn bản | Non-blank | 0 | `TEXT` |
| 1 hoặc nhiều ảnh (kèm hoặc không kèm chữ) | Nullable / Optional | 1..5 `IMAGE` | `IMAGE` |
| 1 video (kèm hoặc không kèm chữ) | Nullable / Optional | 1 `VIDEO` | `VIDEO` |
| Hỗn hợp ảnh + video (kèm hoặc không kèm chữ) | Nullable / Optional | 1..4 `IMAGE` + 1 `VIDEO` | `MEDIA` |
| Tin nhắn hệ thống | Non-blank | 0 | `SYSTEM` |

- **Tương thích dữ liệu cũ**: Toàn bộ tin nhắn `TEXT` và `SYSTEM` cũ giữ nguyên `message_type` và `content`, trả về `media: []` trong `MessageResponse`. Không tạo thêm bảng hoặc enum trùng lặp.

---

## 5. Luồng nghiệp vụ & Sơ đồ xử lý

> **Phân biệt 3 trạng thái độc lập**:
> 1. **Upload Media thành công** (`MediaFile.status = PENDING_ATTACH`): File đã lên R2 private bucket nhưng **chưa thuộc về cuộc trò chuyện nào**.
> 2. **Media đã được attach** (`MediaFile.status = ATTACHED` + `MediaLink` tới `MESSAGE`): Chỉ xảy ra bên trong transaction của `sendMessage`.
> 3. **Message đã gửi thành công** (`201 Created`): Transaction đã commit cả `Message` và toàn bộ `MediaLink`.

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
    MediaCtrl->>MediaCtrl: Validate magic bytes, MIME, size (Img<=5MB, Vid<=50MB), quota
    MediaCtrl->>R2: putObject (PRIVATE bucket)
    R2-->>MediaCtrl: ETag
    MediaCtrl-->>Sender: 201 Created { mediaId, status: PENDING_ATTACH }

    Note over Sender: Preview hiển thị trước khi gửi.<br/>File chưa tồn tại trong hội thoại!

    Sender->>ChatCtrl: POST /api/v1/conversations/{id}/messages { content?, mediaIds[] }
    Note over ChatCtrl,LinkSvc: Single @Transactional (Propagation.REQUIRED)
    ChatCtrl->>ChatCtrl: Verify OPEN, ConversationParticipant, Active Store (if STORE)
    ChatCtrl->>ChatCtrl: saveAndFlush(Message) -> messageId
    ChatCtrl->>LinkSvc: attachMedia(userId, MESSAGE, messageId, items)
    LinkSvc->>LinkSvc: Lock Message FOR UPDATE -> Lock MediaFiles ORDER BY id ASC
    LinkSvc->>LinkSvc: Verify owner, PENDING_ATTACH, CHAT_MEDIA, <=5 files & <=1 video
    LinkSvc-->>ChatCtrl: MediaFile -> ATTACHED + MediaLink(display_order)
    ChatCtrl-->>Sender: 201 Created MessageResponse (message + media[])

    Receiver->>ChatCtrl: GET /api/v1/conversations/{id}/messages
    ChatCtrl-->>Receiver: Page<MessageResponse> (metadata media[], no R2 URL)
    Receiver->>AccessSvc: GET /api/v1/media/{mediaId}/access-url
    AccessSvc->>AccessSvc: Verify PRIVATE + CHAT_MEDIA + ATTACHED + ConversationParticipant
    AccessSvc->>R2: presignGetObject (TTL <= 600s)
    AccessSvc-->>Receiver: 200 OK { url, expiresAt }
    Receiver->>R2: GET presigned URL
```

---

## 6. Proposed Data Model & Migration (Dự kiến cho MSG-03B)

### 6.1 Flyway Migration `V11__add_chat_media_support.sql`
```sql
ALTER TABLE messages
  MODIFY COLUMN content TEXT NULL,
  MODIFY COLUMN message_type ENUM('TEXT','IMAGE','VIDEO','MEDIA','SYSTEM') NOT NULL DEFAULT 'TEXT';
```
- **Quan hệ `Message <-> MediaFile`**: Dùng trực tiếp bảng `media_links` hiện có (`entity_type = 'MESSAGE'`, `entity_id = messages.id`, `display_order = 0..4`). Đã có sẵn `UNIQUE KEY uk_media_links_target (media_id, entity_type, entity_id)` và `KEY idx_media_links_entity_order (entity_type, entity_id, display_order)`.
- **Không nhân bản dữ liệu**: `mime_type`, `size_bytes`, `original_filename`, `media_type` lấy từ `media_files` qua `media_links`.

---

## 7. API Contract dự kiến

### 7.1 `POST /api/v1/media/upload` (Tái sử dụng endpoint hiện có)
- **Params**: `file` (MultipartFile), `purpose=CHAT_MEDIA`.
- **Response `201 Created`**: `MediaUploadResponse` với `visibility = PRIVATE`, `purpose = CHAT_MEDIA`, `status = PENDING_ATTACH`, `publicUrl = null`.
- **Errors**: `401 UNAUTHORIZED`, `400 MEDIA_EMPTY_FILE`, `400 MEDIA_UNSUPPORTED_FORMAT`, `400 MEDIA_MIME_MISMATCH`, `400 MEDIA_FILE_TOO_LARGE`, `400 MEDIA_QUOTA_EXCEEDED`.

### 7.2 `POST /api/v1/conversations/{id}/messages` (Mở rộng `SendMessageRequest`)
- **Request JSON**:
  ```json
  {
    "content": "Shop xem giúp mình sản phẩm này",
    "mediaIds": [105, 106]
  }
  ```
  - Tương thích ngược: `{ "content": "Xin chào" }` (không có `mediaIds`) vẫn hoạt động bình thường.
  - Validation: `content` (sau `trim`) hoặc `mediaIds` phải có ít nhất một giá trị; `content` tối đa 5000 ký tự; `mediaIds` tối đa 5 phần tử, không `null`, không trùng lặp.
- **Response `201 Created` (`MessageResponse`)**:
  ```json
  {
    "success": true,
    "message": "Message sent",
    "data": {
      "id": 88,
      "conversationId": 12,
      "senderId": 5,
      "senderName": "Nguyễn Văn A",
      "senderAvatarUrl": "...",
      "senderIdentityType": "USER",
      "senderStoreId": null,
      "senderDisplayName": "Nguyễn Văn A",
      "senderIdentityAvatarUrl": "...",
      "content": "Shop xem giúp mình sản phẩm này",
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
      "createdAt": "2026-12-04T01:00:00"
    }
  }
  ```

### 7.3 `GET /api/v1/conversations/{id}/messages`
- Batch-fetch `mediaLinkRepository.findEntityMediaLinksByEntityIds(MediaEntityType.MESSAGE, messageIds, MediaVisibility.PRIVATE, MediaPurpose.CHAT_MEDIA, MediaStatus.ATTACHED)` để tránh N+1 query, gán `media[]` (mặc định `[]` nếu tin nhắn `TEXT`).
- `ConversationResponse.lastMessageContent`: nếu tin nhắn cuối không có `content`, trả fallback `"[Hình ảnh]"` / `"[Video]"` / `"[Tệp đính kèm]"`.

### 7.4 `GET /api/v1/media/{mediaId}/access-url?ttlSeconds=600`
- Mở rộng `MediaAccessService` điều phối theo `media.getPurpose()`:
  - `RETURN_EVIDENCE`: giữ nguyên logic hiện tại.
  - `CHAT_MEDIA`: kiểm tra `visibility == PRIVATE`, `status == ATTACHED`, link duy nhất tới `MediaEntityType.MESSAGE`, xác minh `actorUserId` là thành viên hợp lệ trong `conversation_participants` (`USER` hoặc `STORE` với `deletedAt IS NULL`). Trả `404 MEDIA_NOT_FOUND` nếu không đủ quyền.

---

## 8. Authorization, Validation & Security Rules

### 8.1 Ma trận phân quyền truy cập Chat Media
- **Người gửi**: Phải là `ConversationParticipant` hợp lệ, `MediaFile.owner == actorUserId`, `status == PENDING_ATTACH`. Nếu gửi bằng `STORE` identity thì `Store` phải `ACTIVE` và `deletedAt == null`.
- **Người xem (`access-url`)**: Phải là `ConversationParticipant` hợp lệ của hội thoại chứa `Message` (`USER` hoặc `STORE` chưa soft-delete).
  - Store `SUSPENDED`: vẫn xem được media lịch sử, bị chặn gửi media mới bằng `STORE` identity.
  - Store soft-delete: mất quyền truy cập hội thoại và không xin được signed URL mới.
  - Người ngoài hội thoại / thành viên hội thoại khác / `ADMIN` không thuộc hội thoại: **404 MEDIA_NOT_FOUND**.

### 8.2 Validation hai tầng (Frontend & Backend)
- **Frontend (`mediaValidation.js`)**: Kiểm tra sớm đuôi file, MIME, kích thước (Ảnh <= 5 MB, Video <= 50 MB), tối đa 5 file và tối đa 1 video trước khi upload để phản hồi tức thì.
- **Backend (`MediaValidationService`, `MediaLinkService`, `ChatService`)**: Bắt buộc kiểm tra lại toàn bộ qua magic bytes, `Content-Type`, dung lượng, quota tạm (20 files / 150 MB), tổng số file <= 5, số video <= 1, ownership và conversation membership.

### 8.3 Logging & Bảo mật
- Không log signed URL, token JWT, hoặc `storageKey` đầy đủ ở mức `INFO`; chỉ log `mediaId`, `messageId`, `conversationId`, `actorUserId` khi cần audit/debug lỗi.

---

## 9. Frontend UX, Error Handling & Retry Proposal

- **Composer trong `ChatThread.jsx`**:
  - Nút đính kèm (ảnh/video) bên cạnh `<textarea>`, giữ nguyên hoàn toàn phím tắt `Enter` gửi / `Shift+Enter` xuống dòng cho `TEXT`.
  - **Preview trước khi gửi**: Hàng thumbnail ảnh/video phía trên ô nhập, hiển thị thanh tiến trình `%`, nút `X` xóa khỏi hàng chờ, nút `Thử lại` nếu upload lỗi.
  - Khóa nút `Gửi` khi có file đang `uploading` hoặc khi cả `draft.trim()` và danh sách media thành công đều rỗng.
  - **Retry khi `sendMessage` lỗi**: Giữ nguyên các `mediaId` đã upload thành công trong state composer để người dùng bấm Gửi lại không cần upload lại file.
- **Hiển thị trong `ChatThread.jsx`**:
  - Nếu `msg.media?.length > 0`: render ảnh dạng grid thumbnail (click mở lightbox) và video `<video controls preload="metadata">`, lấy URL qua `useMediaAccessUrlQuery(mediaId)`. Nếu R2 trả `403` do URL hết hạn, cung cấp nút tải lại (`refetch`).
  - Nếu `msg.content` không rỗng: render nội dung văn bản như hiện tại (có thể đi kèm media hoặc đứng độc lập).

---

## 10. Test Plan bắt buộc (19 tình huống)

| # | Tình huống kiểm thử | Kết quả kỳ vọng | Loại test |
|---|---|---|---|
| 1 | Gửi một ảnh | `MessageType = IMAGE`, `1` `MediaLink`, `ATTACHED` | Tự động (Integration) |
| 2 | Gửi nhiều ảnh (2–5 ảnh) | `MessageType = IMAGE`, `display_order` 0..N-1 đúng thứ tự | Tự động (Integration) |
| 3 | Gửi một video | `MessageType = VIDEO`, `1` `MediaLink`, `ATTACHED` | Tự động (Integration) |
| 4 | Gửi văn bản kèm ảnh | `MessageType = IMAGE`, có cả `content` và `media[]` | Tự động (Integration) |
| 5 | Gửi văn bản kèm video | `MessageType = VIDEO`, có cả `content` và `media[]` | Tự động (Integration) |
| 6 | Gửi ảnh và video cùng một `Message` | `MessageType = MEDIA`, tổng <= 5, tối đa 1 video | Tự động (Integration) |
| 7 | Gửi quá 5 file (6 ảnh hoặc 5 ảnh + 1 video) | `400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED`, rollback | Tự động (Integration) |
| 8 | Gửi 2 video trong một `Message` | `400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED`, rollback | Tự động (Integration) |
| 9 | File vượt dung lượng (Ảnh > 5MB / Video > 50MB) | `400 MEDIA_FILE_TOO_LARGE` | Tự động (Integration) |
| 10 | MIME giả mạo (e.g. HTML/script đổi đuôi `.jpg`) | `400 MEDIA_UNSUPPORTED_FORMAT` / `MEDIA_MIME_MISMATCH` | Tự động (Integration) |
| 11 | Media không thuộc người gửi (`owner != userId`) | `403 ACCESS_DENIED`, không tạo `Message` | Tự động (Integration) |
| 12 | Người ngoài Conversation (kể cả Admin ngoài hội thoại) xin signed URL | `404 MEDIA_NOT_FOUND` | Tự động (Integration) |
| 13 | Participant đã mất quyền (Store soft-delete) xin signed URL | `404 MEDIA_NOT_FOUND` | Tự động (Integration) |
| 14 | Một attachment lỗi giữa quá trình attach (e.g. file #2 đã `ATTACHED`) | Ném lỗi, **rollback** cả `Message` và file #1 | Tự động (Integration) |
| 15 | Transaction rollback khi `sendMessage` lỗi | Không có `Message` mồ côi, file #1 vẫn `PENDING_ATTACH` | Tự động (Integration) |
| 16 | Upload thành công nhưng gửi `Message` thất bại | File vẫn `PENDING_ATTACH` (không mất), không hiện trong chat | Tự động (Integration) |
| 17 | Media orphan được cleanup sau TTL | `MediaCleanupService` -> `PENDING_DELETE` -> `Outbox` xóa R2 | Tự động (Integration/Unit) |
| 18 | Hội thoại `USER↔USER`, `USER↔STORE`, `STORE↔STORE` | Gửi và xem media hoạt động đúng cho cả 3 loại | Tự động (Integration) + Thủ công UI |
| 19 | Tin nhắn văn bản cũ + giao diện Desktop/Mobile | Tin nhắn `TEXT` cũ hiển thị bình thường; preview/lightbox/video responsive | Tự động (Regression) + Thủ công UI |

---

## 11. Migration & Rollback Strategy

- **Migration `V11__add_chat_media_support.sql`**: Chỉ sửa `messages.content` thành `NULL` và mở rộng `messages.message_type`. Không ảnh hưởng dữ liệu hiện tại.
- **Rollback**: Nếu cần hạ cấp schema khi đã có dữ liệu `content IS NULL`, chạy `UPDATE messages SET content = '' WHERE content IS NULL` trước khi khôi phục `NOT NULL`.

---

## 12. Recommended Implementation Breakdown

- **MSG-03B (Backend & Database)**: Migration `V11`, cập nhật enums, `MessageRepository.lockByIdForUpdate`, `MediaValidationService`, `MediaLinkService` (bao gồm check tổng `<= 5`), `MediaAccessService`, `ChatService` / DTOs, và `ChatMediaIntegrationTest`.
- **MSG-03C (Frontend)**: Cập nhật `mediaValidation.js`, `chatApi.js`, `useChat.js`, và `ChatThread.jsx` (composer đính kèm, preview, progress, retry, lightbox/video player), kiểm tra `oxlint`, `vite build` và E2E Desktop/Mobile.

# MSG-04A — Source Audit & Technical Design: Message Delete / Recall

> **Trạng thái tài liệu**: Bản thiết kế kỹ thuật (Audit & Design — **chưa triển khai code/migration**).  
> **Phạm vi**: MSG-04 (Xóa tin nhắn phía tôi, Thu hồi tin nhắn với mọi người, Xóa cuộc trò chuyện phía mình và Dọn dẹp Media an toàn).  
> **Tiền điều kiện**: MSG-01, MSG-02 (Participant Identity `USER` / `STORE`) và MSG-03 (Chat Media `PRIVATE` + Signed URL) đã hoàn thành.

---

## 1. Current Source Audit

Các nhận định dưới đây được đối chiếu trực tiếp từ source code thực tế trong repository `SmartShop` (branch `main`):

### 1.1 Backend Chat (`backend/src/main/java/com/smartshop/modules/chat/`)
- **Entities**:
  - `Conversation.java`: Bảng `conversations` (`id`, `customer_id` nullable, `store_id` nullable, `participant_pair_key` UNIQUE `VARCHAR(128) NOT NULL`, `status` `OPEN|CLOSED`, `created_at`, `updated_at`). Chưa có cột theo dõi xóa hội thoại.
  - `ConversationParticipant.java`: Bảng `conversation_participants` (`id`, `conversation_id`, `participant_slot` `1|2`, `identity_type` `USER|STORE`, `user_id`, `store_id` nullable, `participant_key`, `created_at`). Chưa có cột `deleted_at` hoặc `cleared_before_message_id`.
  - `Message.java`: Bảng `messages` (`id`, `conversation_id`, `sender_id`, `sender_identity_type` `USER|STORE|SYSTEM`, `sender_store_id`, `content` `TEXT NULL`, `message_type` `TEXT|IMAGE|VIDEO|MEDIA|SYSTEM`, `read_at`, `created_at`). Chưa có `recalled_at` hoặc `recalled_by_user_id`.
- **Repositories**:
  - `ConversationParticipantRepository.java`:
    - `findMemberConversationIds(userId, pageable)`: Lấy các `conversation.id` có `cp.user.id = :userId` và (`cp.identityType = USER` hoặc `s IS NOT NULL AND s.deletedAt IS NULL`), sắp xếp `c.updatedAt DESC, c.id DESC`.
    - `existsActiveMember(conversationId, userId)`: Kiểm tra tư cách thành viên hợp lệ tương tự.
  - `MessageRepository.java`:
    - `lockByIdForUpdate(id)`: Native SQL `SELECT * FROM messages WHERE id = :id FOR UPDATE` (tương thích MariaDB 10.4.32).
    - `findWithSenderByConversationId(conversationId, pageable)`: Lấy tất cả tin nhắn trong hội thoại, chưa lọc `message_user_deletions` hay `cleared_before_message_id`.
    - `findLatestByConversationIdIn(conversationIds)`: Lấy `MAX(m2.id)` theo `conversation_id`, chưa loại trừ tin nhắn đã bị user hiện tại delete-for-me.
  - `ConversationRepository.java`: `findByParticipantPairKey`, `touchUpdatedAt`.
- **Services & Controllers**:
  - `ChatService.java`:
    - `getMyConversations(userId, pageable)`: Gọi `findMemberConversationIds`, nạp batch `Conversation`, `ConversationParticipant` và `findLatestByConversationIdIn`, map qua `ConversationResponse.from(...)`.
    - `getConversationMessages(userId, conversationId, pageable)`: Kiểm tra `requireMemberParticipant`, nạp `Page<Message>`, batch-fetch `MediaLink` qua `mediaLinkRepository.findEntityMediaLinksByEntityIds(...)`, map qua `MessageResponse.from(msg, media)`.
    - `sendMessage(userId, conversationId, SendMessageRequest)`: `@Transactional(REQUIRED)` — tạo `Message`, gắn `MediaLink` qua `MediaLinkService.attachMedia`.
  - `ConversationController.java`: Hiện có `GET /api/v1/conversations`, `GET /targets`, `POST /conversations`, `GET /{id}/messages`, `POST /{id}/messages`. Chưa có endpoint xóa/thu hồi tin nhắn hoặc xóa hội thoại.

### 1.2 Backend Media (`backend/src/main/java/com/smartshop/modules/media/`)
- **Entities & Repositories**:
  - `MediaFile.java` (`media_files`), `MediaLink.java` (`media_links`), `MediaDeleteOutbox.java` (`media_delete_outbox`).
  - `MediaStatus`: `UPLOADING, PENDING_ATTACH, ATTACHED, RETAINED, PENDING_DELETE, DELETED`.
  - `MediaEntityType`: `USER, STORE, PRODUCT, PRODUCT_REVIEW, STORE_REVIEW, RETURN_REQUEST, VIDEO, MESSAGE`.
  - `MediaDeleteOutboxStatus`: `PENDING, PROCESSING, DONE, FAILED`.
  - `MediaLinkRepository.java`: Có `findByEntityTypeAndEntityIdAndMediaIdIn`, `findByMediaIdAndEntityType`, `findEntityMediaLinksByEntityIds`, `existsByMediaId(mediaId)`.
- **Services & Jobs**:
  - `MediaLinkService.java`:
    - `detachMedia(actorUserId, entityType, entityId, mediaIds)` (`@Transactional(REQUIRED)`): Khóa target entity `FOR UPDATE` trước (`lockAndAuthorizeTargetEntity`), sau đó khóa `media_files ORDER BY id ASC FOR UPDATE`. Xóa `MediaLink` khỏi DB (`deleteAllInBatch` + `flush`). Kiểm tra `mediaLinkRepository.existsByMediaId(media.getId())`: nếu còn link khác thì giữ `ATTACHED`; nếu không còn link và `snapshotProtected == true` thì chuyển `RETAINED`; nếu `snapshotProtected == false` thì chuyển `PENDING_DELETE` và tạo `MediaDeleteOutbox` (`PENDING`, chống trùng qua `existsByMediaId` và `uk_media_outbox_media`).
    - **Điểm cần lưu ý trong `lockAndAuthorizeTargetEntity` cho `MESSAGE`**: Hiện dòng 373–382 kiểm tra `message.getSender().getId().equals(actorUserId)`! Điều này đúng cho **Recall bởi người gửi**, nhưng nếu **cả hai participant cùng xóa conversation** thì người gọi `DELETE /conversations/{id}` cuối cùng có thể **không phải** `sender` của tất cả tin nhắn media trong cuộc hội thoại đó. Do đó cần bổ sung phương thức nội bộ (hoặc system/conversation-cleanup detach path) trong `MediaLinkService` cho luồng cleanup hội thoại đã bị cả hai bên xóa!
  - `MediaAccessService.java`:
    - `verifyChatMediaAccess(media, actorUserId)`: Kiểm tra `media_links` (`MESSAGE`), tải `Message`, kiểm tra `existsActiveMember(conversationId, actorUserId)` và `media.getStatus() == MediaStatus.ATTACHED`.
    - **Điểm cần thay đổi**: Cần bổ sung kiểm tra `message.getRecalledAt() == null` và `participant.getDeletedAt() == null` (nếu đã xóa hội thoại phía mình thì không còn quyền xin Signed URL mới).
  - `MediaDeleteOutboxService.java` & `MediaDeleteOutboxJob.java`: Chạy mỗi 30s (`30_000 ms`), claim task với lease 5 phút, gọi `storageProvider.deleteObject(visibility, storageKey)` trên Cloudflare R2 (idempotent với 404/`NoSuchKeyException`), retry tối đa 10 lần.
  - `MediaCleanupService.java` & `MediaCleanupJob.java`: Chạy mỗi 5 phút (`300_000 ms`), dọn `UPLOADING` / `PENDING_ATTACH` hết hạn.

### 1.3 Database Migrations (`backend/src/main/resources/db/migration/`)
- `V1__init_schema.sql`: Tạo `conversations`, `messages`.
- `V6__add_media_management.sql`: Tạo `media_files`, `media_links` (`uk_media_links_target`), `media_delete_outbox` (`uk_media_outbox_media`).
- `V10__upgrade_chat_participant_identity.sql`: Tạo `conversation_participants` (`uk_conv_participant_slot`, `uk_conv_participant_key`, `idx_conv_participants_user`, `idx_conv_participants_store`), thêm `participant_pair_key`, `sender_identity_type`, `sender_store_id`.
- `V11__add_chat_media_support.sql`: Đặt `messages.content NULL`, mở rộng `message_type` thành `ENUM('TEXT','IMAGE','VIDEO','MEDIA','SYSTEM')`.

### 1.4 Frontend (`frontend/src/features/chat/`)
- `MessagesPage.jsx`: Quản lý `selectedParamId` (`?conversationId=...`), nạp danh sách hội thoại qua `useConversationsQuery`.
- `ConversationList.jsx`: Hiển thị danh sách `conversations` và `conv.lastMessageContent`.
- `ChatThread.jsx`:
  - `useConversationMessagesQuery(conversationId, { size: 30 })` polling mỗi 4 giây (`useChat.js`).
  - Duy trì state cục bộ `olderMessages` (khi bấm "Tải tin nhắn cũ hơn") và gộp với `latestBatch` (`page=0`) qua `Map` theo `msg.id`.
  - **Rủi ro cache khi xóa/thu hồi**: Nếu chỉ invalidate `conversationMessagesQueryKey(conversationId)`, `latestBatch` (`page=0`) được cập nhật nhưng `olderMessages` trong state cục bộ của `ChatThread` sẽ **vẫn giữ tin nhắn cũ** nếu không đồng bộ/xóa khỏi `olderMessages`!
- `ChatMessageMedia.jsx`: Render `msg.media` qua `useMediaAccessUrlQuery(mediaId)` (cache React Query 8 phút).

---

## 2. Database Design (Đề xuất Migration `V12__add_message_delete_recall.sql`)

Toàn bộ thay đổi là **additive** (không xóa cột/bảng cũ, không mất dữ liệu lịch sử, tương thích MariaDB 10.4.32 / InnoDB / `utf8mb4_unicode_ci`). Không cần backfill dữ liệu cũ vì các cột mới mặc định `NULL`.

### 2.1 Delete-for-me: Bảng `message_user_deletions`
```sql
CREATE TABLE message_user_deletions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  message_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  deleted_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_msg_user_deletion (message_id, user_id),
  KEY idx_msg_user_del_user_msg (user_id, message_id),
  CONSTRAINT fk_msg_user_del_message FOREIGN KEY (message_id) REFERENCES messages(id),
  CONSTRAINT fk_msg_user_del_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```
- **Vì sao chọn bảng riêng thay vì cột trên `messages`?** Một tin nhắn có 2 người xem; nếu A xóa ở phía A thì B vẫn phải thấy bình thường. Tách bảng `message_user_deletions` chuẩn hóa quan hệ N-N theo `(message_id, user_id)`, không làm phình bảng `messages`.
- **Chống trùng bản ghi**: `UNIQUE KEY uk_msg_user_deletion (message_id, user_id)` đảm bảo mỗi user chỉ xóa-phía-mình 1 lần cho mỗi tin nhắn ngay cả khi bấm đúp hoặc retry đồng thời.
- **Tối ưu truy vấn**: `idx_msg_user_del_user_msg (user_id, message_id)` phục vụ `NOT EXISTS (SELECT 1 FROM message_user_deletions d WHERE d.message_id = m.id AND d.user_id = :userId)`.

### 2.2 Recall-for-everyone: Tombstone trên bảng `messages`
```sql
ALTER TABLE messages
  ADD COLUMN recalled_at DATETIME(3) NULL AFTER read_at,
  ADD COLUMN recalled_by_user_id BIGINT NULL AFTER recalled_at,
  ADD CONSTRAINT fk_messages_recalled_by FOREIGN KEY (recalled_by_user_id) REFERENCES users(id),
  ADD KEY idx_messages_conv_recalled (conversation_id, recalled_at);
```
- **Vì sao giữ bản ghi `messages` (Tombstone)?** Đảm bảo khi tải lại trang hoặc polling, cả hai participant đều thấy trạng thái đã thu hồi mà không làm mất thứ tự/ID phân trang hay metadata audit. Khi thu hồi, `content` được đặt về `NULL` (đã cho phép từ V11) và toàn bộ `MediaLink` bị detach để dọn file R2.

### 2.3 Delete whole conversation: Trạng thái xóa trên `conversation_participants`
```sql
ALTER TABLE conversation_participants
  ADD COLUMN deleted_at DATETIME(3) NULL AFTER participant_key,
  ADD COLUMN cleared_before_message_id BIGINT NULL AFTER deleted_at,
  ADD KEY idx_conv_part_user_deleted (user_id, deleted_at, conversation_id);
```
- **Vì sao đặt trên `conversation_participants` thay vì bảng mới?** Mỗi cuộc hội thoại luôn có đúng 2 bản ghi `conversation_participants` (`slot 1`, `slot 2`). Đặt `deleted_at` và `cleared_before_message_id` ngay trên `conversation_participants` giúp:
  1. Kiểm tra cực nhanh xem người dùng hiện tại đã xóa cuộc trò chuyện chưa (`cp.deleted_at IS NULL`).
  2. Kiểm tra điều kiện **cả hai bên đã xóa** ngay trên 2 dòng của cùng `conversation_id`: `NOT EXISTS (SELECT 1 FROM conversation_participants cp WHERE cp.conversation_id = :convId AND cp.deleted_at IS NULL)`.
  3. **Giải quyết bài toán mở lại hội thoại (Reactivation)**: Vì `conversations.participant_pair_key` là `UNIQUE`, nếu A xóa hội thoại (lúc đó `MAX(message.id) = 100`, lưu `cleared_before_message_id = 100`, `deleted_at = now`), rồi sau đó B gửi tin nhắn mới `101` (hoặc A mở lại hội thoại), hệ thống set `cp.deleted_at = NULL` cho A và lọc chỉ hiển thị tin nhắn `m.id > COALESCE(cp.cleared_before_message_id, 0)` — nhờ đó **tin nhắn cũ 1..100 của A không bao giờ bị sống lại**!

---

## 3. Backend API Design

Mọi API đều yêu cầu JWT hợp lệ (`@AuthenticationPrincipal CustomUserDetails`) và kiểm tra `ConversationParticipant` tại Backend (chống IDOR).

### 3.1 Delete-for-me một Message
- **Endpoint**: `DELETE /api/v1/conversations/{conversationId}/messages/{messageId}`
- **Response (`200 OK`)**: `ApiResponse.ok("Message deleted for current user", null)`
- **Authorization**:
  - `conversationId` tồn tại; `actorUserId` là thành viên hợp lệ (`USER` hoặc `STORE` chưa soft-delete) của `conversationId`.
  - `message` thuộc đúng `conversationId` (nếu khác -> `404 MESSAGE_NOT_FOUND` để chống IDOR chéo hội thoại).
  - Nếu `cp.clearedBeforeMessageId != null && message.id <= cp.clearedBeforeMessageId` -> coi như không tồn tại với user này (`404 MESSAGE_NOT_FOUND`).
- **Idempotency**: Nếu bản ghi `(messageId, userId)` đã tồn tại trong `message_user_deletions` -> trả `200 OK` (idempotent).
- **Transaction boundary**: `@Transactional` (chỉ insert `message_user_deletions`, **không** đụng `MediaLink` hay `MediaFile`).
- **Error codes**: `401 UNAUTHORIZED`, `403 ACCESS_DENIED`, `404 CONVERSATION_NOT_FOUND`, `404 MESSAGE_NOT_FOUND`.

### 3.2 Recall-for-everyone một Message
- **Endpoint**: `POST /api/v1/conversations/{conversationId}/messages/{messageId}/recall`
- **Response (`200 OK`)**: `ApiResponse<MessageResponse>` với `recalled: true`, `recalledAt`, `content: null`, `media: []`.
- **Authorization**:
  - `actorUserId` là thành viên hợp lệ của `conversationId` và `message.conversation.id == conversationId`.
  - Quyền thu hồi (theo đề xuất chờ chốt tại Mục 6): `message.sender.id == actorUserId` (và nếu gửi bằng `STORE` identity thì Store phải chưa bị xóa mềm / còn thuộc user).
  - Nếu tin nhắn là `SYSTEM`: từ chối (`400 CANNOT_RECALL_SYSTEM_MESSAGE`).
- **Idempotency**: Nếu `message.recalledAt != null` và người gọi có quyền -> trả `200 OK` với tombstone `MessageResponse` (không detach media lần thứ hai).
- **Transaction boundary**: `@Transactional`: khóa `Message` `FOR UPDATE` -> cập nhật `recalled_at`, `recalled_by_user_id`, `content = NULL` -> tìm `MediaLink` (`MESSAGE`, `messageId`) -> nếu có thì gọi `MediaLinkService.detachMedia(...)` -> `touchUpdatedAt(conversationId)`.
- **Error codes**: `401 UNAUTHORIZED`, `403 ACCESS_DENIED`, `404 CONVERSATION_NOT_FOUND`, `404 MESSAGE_NOT_FOUND`, `400 CANNOT_RECALL_SYSTEM_MESSAGE`, `409 RECALL_TIME_EXPIRED` (nếu chủ dự án chốt giới hạn thời gian).

### 3.3 Delete Conversation phía Participant hiện tại
- **Endpoint**: `DELETE /api/v1/conversations/{conversationId}`
- **Response (`200 OK`)**: `ApiResponse.ok("Conversation deleted", null)`
- **Authorization**: `actorUserId` phải là `ConversationParticipant` hợp lệ của `conversationId`.
- **Idempotency**: Nếu `cp.deletedAt != null` -> trả `200 OK`.
- **Transaction boundary**: `@Transactional`:
  1. Khóa `Conversation` `FOR UPDATE`, sau đó khóa cả 2 `ConversationParticipant` theo `participant_slot ASC FOR UPDATE`.
  2. Lấy `maxMessageId` hiện tại của hội thoại; cập nhật `cp.deletedAt = now` và `cp.clearedBeforeMessageId = maxMessageId`.
  3. Kiểm tra nếu **tất cả** participant của `conversationId` đều có `deletedAt != null` -> thực hiện cleanup media toàn hội thoại (xem Mục 5).
- **Error codes**: `401 UNAUTHORIZED`, `403 ACCESS_DENIED`, `404 CONVERSATION_NOT_FOUND`.

### 3.4 Lấy danh sách Conversation & Lịch sử Message sau khi xóa/thu hồi
- **`GET /api/v1/conversations`**:
  - `findMemberConversationIds`: thêm điều kiện `AND cp.deletedAt IS NULL`.
  - `lastMessage`: truy vấn tin nhắn mới nhất của từng hội thoại thỏa `m.id > COALESCE(cp.clearedBeforeMessageId, 0)` và `NOT EXISTS (message_user_deletions)`. Nếu tin nhắn mới nhất có `recalledAt != null`, trả preview `"[Tin nhắn đã được thu hồi]"`.
- **`GET /api/v1/conversations/{id}/messages`**:
  - Kiểm tra `cp.deletedAt IS NULL` (nếu đã xóa hội thoại và chưa có tin mới, trả page rỗng hoặc `404` tùy luồng; khuyến nghị lọc `m.id > COALESCE(cp.clearedBeforeMessageId, 0)` và `NOT EXISTS message_user_deletions`).
  - Với tin nhắn có `recalledAt != null`: `MessageResponse` luôn mask `content = null`, `media = List.of()`, `recalled = true`, `recalledAt = ...`.

---

## 4. Authorization & Business Logic (Participant Identity)

- **Phân biệt `USER` và `STORE` identity**: Một tài khoản `SELLER` có thể có hội thoại dùng `USER` identity và hội thoại khác dùng `STORE` identity. Mọi thao tác (`delete-for-me`, `recall`, `delete conversation`, `access-url`) đều xác minh thông qua `ConversationParticipant` của chính `conversationId` đó — không suy luận từ `user.role` hay legacy `conversations.customer_id` / `conversations.store_id`.
- **Kiểm tra Store bị xóa mềm / tạm khóa**:
  - `STORE` participant có `store.deletedAt != null` mất quyền thành viên (`existsActiveMember = false`).
  - `STORE` bị `SUSPENDED`: vẫn có thể xem lịch sử hoặc delete-for-me / xóa hội thoại của mình; việc có cho phép recall khi `SUSPENDED` hay không tuân theo quy tắc `Message` thuộc sender.
- **Tài khoản `ADMIN`**: Chỉ được thao tác (xóa, thu hồi, xem signed URL) trong những hội thoại mà `ADMIN` thực sự là `ConversationParticipant`. Không có ngoại lệ bypass.

---

## 5. Media Cleanup, Signed URL & Concurrency (Trọng tâm kỹ thuật)

### 5.1 Ma trận vòng đời Media theo từng hành động

| Hành động | Ảnh hưởng `Message` | Ảnh hưởng `MediaLink` | Ảnh hưởng `MediaFile` & `MediaDeleteOutbox` | Quyền cấp Signed URL mới |
|---|---|---|---|---|
| **1 bên Delete-for-me** | Giữ nguyên `messages`, thêm `message_user_deletions` | **Không đổi** | **Không đổi** (người kia vẫn xem được) | Người xóa: từ chối (`404`); Người còn lại: vẫn cấp bình thường |
| **Recall-for-everyone** | Đặt `recalled_at`, `recalled_by_user_id`, `content = NULL` | Detach toàn bộ link của `MESSAGE` | Nếu `!existsByMediaId` & `!snapshotProtected` -> `PENDING_DELETE` + `MediaDeleteOutbox` | Từ chối cả 2 bên (`404 MEDIA_NOT_FOUND`) |
| **1 bên Delete Conversation** | Set `cp.deleted_at` + `cleared_before_message_id` | **Không đổi** | **Không đổi** | Người xóa: từ chối (`404`); Người còn lại: vẫn cấp bình thường |
| **Cả 2 bên Delete Conversation** | Cả 2 `cp.deleted_at != null` | Detach toàn bộ link các message trong hội thoại | Nếu `!existsByMediaId` & `!snapshotProtected` -> `PENDING_DELETE` + `MediaDeleteOutbox` | Từ chối cả 2 bên (`404 MEDIA_NOT_FOUND`) |

### 5.2 Thứ tự khóa chống Deadlock (Lock Ordering)
Để tránh deadlock khi hai participant thao tác đồng thời (ví dụ: A xóa hội thoại đúng lúc B cũng xóa hội thoại, hoặc A thu hồi đúng lúc B gửi/xem):
1. Khóa `Conversation` (`SELECT * FROM conversations WHERE id = :id FOR UPDATE`).
2. Khóa `ConversationParticipant` theo `participant_slot ASC` (`FOR UPDATE`).
3. Khóa `Message` theo `id ASC` (`SELECT * FROM messages WHERE id IN (:ids) ORDER BY id ASC FOR UPDATE`).
4. Khóa `MediaFile` theo `id ASC` (`findAllByIdInForUpdateOrderByIdAsc` — đã có sẵn trong `MediaLinkService`).

### 5.3 Xử lý Race Condition & Lỗi giữa chừng
- **Hai participant xóa hội thoại đồng thời**: Nhờ khóa `Conversation` `FOR UPDATE` ở bước 1, giao dịch thứ 1 commit `cp1.deleted_at` (thấy `cp2.deleted_at IS NULL` -> chưa cleanup); giao dịch thứ 2 lấy lock sau đó thấy cả `cp1.deleted_at` và `cp2.deleted_at` đều khác `NULL` -> kích hoạt cleanup đúng **một lần duy nhất**.
- **Chống trùng Outbox & Bảo vệ Media dùng chung**: `MediaLinkService.detachMedia` luôn chạy `deleteAllInBatch` + `flush()`, sau đó kiểm tra `mediaLinkRepository.existsByMediaId(id)` (nếu entity khác vẫn tham chiếu thì giữ `ATTACHED`) và `outboxRepository.existsByMediaId(id)` (có thêm `UNIQUE KEY uk_media_outbox_media` ở DB).
- **Lỗi giữa chừng & Rollback**: Toàn bộ cập nhật DB (`recalled_at` / `cp.deleted_at` + `delete MediaLink` + `MediaFile PENDING_DELETE` + insert `MediaDeleteOutbox`) nằm trong **cùng một `@Transactional`**. R2 **chỉ** bị gọi xóa bởi `MediaDeleteOutboxJob` **sau khi** transaction DB đã commit thành công. Nếu R2 lỗi mạng, Outbox retry tối đa 10 lần với backoff.
- **Race condition giữa `/access-url` và Cleanup/Recall**: `MediaAccessService` chạy trong read-only transaction kiểm tra `MediaStatus.ATTACHED`, `MediaLink` tồn tại, `message.recalledAt == null`, `!messageUserDeletionRepository.existsByMessageIdAndUserId(...)`, và `cp.deletedAt == null`. Nếu Recall/Cleanup commit trước -> `/access-url` lập tức trả `404 MEDIA_NOT_FOUND`.
- **Giới hạn Signed URL 600 giây**: Tài liệu xác nhận rõ Cloudflare R2 **không** có API thu hồi presigned URL đã phát hành; các URL đã cấp trước thời điểm thu hồi/xóa có thể vẫn truy cập được tối đa đến hết TTL 600 giây (hoặc sớm hơn nếu `MediaDeleteOutboxJob` xóa object trên R2 sau 30 giây).

---

## 6. Frontend UX Proposal

1. **Menu thao tác trên từng Message (`ChatThread.jsx`)**:
   - Nút `...` (hiện khi hover trên Desktop, luôn dễ chạm trên Mobile) mở menu:
     - `Xóa ở phía tôi` (mở confirm nhẹ hoặc thực thi ngay).
     - `Thu hồi` (chỉ hiện nếu user đủ quyền theo quy tắc được duyệt, luôn có **Confirmation Dialog** cảnh báo thu hồi với cả hai bên).
2. **Xóa cuộc trò chuyện**:
   - Nút `Xóa cuộc trò chuyện` ở header `ChatThread` (hoặc menu item trên `ConversationList`) kèm **Confirmation Dialog**. Sau khi xóa thành công: xóa khỏi cache danh sách hội thoại, bỏ chọn `conversationId` trên URL.
3. **Tombstone UI**:
   - Khi `msg.recalled === true`: ẩn hoàn toàn `msg.content` và `msg.media`, hiển thị bong bóng chữ nghiêng màu nhạt: *"Tin nhắn đã được thu hồi"* (kèm icon nhỏ).
4. **React Query Cache & `olderMessages` State Sync**:
   - Khi Delete-for-me thành công: loại bỏ `msg.id` khỏi `olderMessages` state cục bộ **và** cập nhật/invalidate `conversationMessagesQueryKey(conversationId)` + `CONVERSATIONS_QUERY_KEY`.
   - Khi Recall thành công: cập nhật `msg` thành tombstone trong `olderMessages` **và** `queryClient.setQueryData` + invalidate queries.
   - Nhờ Backend đã lọc `message_user_deletions` và trả `recalled = true`, các lần polling (4s/8s) sau đó **không bao giờ** làm tin nhắn đã xóa/thu hồi xuất hiện trở lại.

---

## 7. Open Questions / Business Decisions Required

Phân loại rõ ràng:

### 7.1 Đã được chủ dự án phê duyệt
- Delete-for-me chỉ ẩn phía người xóa; không xóa vật lý `Message`, `MediaLink` hay `MediaFile`.
- Recall-for-everyone ẩn nội dung gốc với cả hai bên và lưu tombstone bền vững.
- Delete conversation độc lập theo từng participant; chỉ cleanup khi cả hai đã xóa; bền vững qua đăng xuất/tải lại.
- Media chỉ xóa trên R2 qua `MediaDeleteOutbox` khi không còn participant nào có quyền và không còn entity khác tham chiếu; Signed URL cũ có thể còn hiệu lực tối đa 600 giây.

### 7.2 Có thể suy ra từ quy tắc đã duyệt
- Đặt `deleted_at` + `cleared_before_message_id` trên `conversation_participants` để tương thích với `UNIQUE participant_pair_key` khi hội thoại được nhắn lại.
- Dùng `MediaLinkService.detachMedia` (bổ sung path cleanup nội bộ không yêu cầu `message.sender == actor` khi cả hai participant xóa hội thoại).
- Frontend đồng bộ cả `olderMessages` state và React Query cache để polling không làm sống lại tin nhắn đã xóa.

### 7.3 Cần chủ dự án quyết định trước khi triển khai MSG-04B

| # | Câu hỏi nghiệp vụ | Phương án kỹ thuật đề xuất | Tác động nếu chưa chốt |
|---|---|---|---|
| 1 | **Ai có quyền Recall?** Chỉ người gửi gốc (`message.sender_id == actorUserId`) hay bất kỳ participant nào? | Chỉ **người gửi gốc** (và đúng danh tính tham gia hội thoại). | Ảnh hưởng rule kiểm tra quyền trong `ChatService.recallMessage` và ẩn/hiện nút `Thu hồi` trên UI. |
| 2 | **Có giới hạn thời gian Recall không?** (ví dụ: 15 phút, 24 giờ, hay không giới hạn?) | Đề xuất cấu hình được (ví dụ **24 giờ** hoặc không giới hạn tùy nhu cầu CSKH). | Ảnh hưởng validation `recalledAt` vs `createdAt` và error code `RECALL_TIME_EXPIRED`. |
| 3 | **Tin nhắn `SYSTEM` có được Delete-for-me / Recall không?** | Cho phép **Delete-for-me** để dọn màn hình cá nhân; **Cấm Recall** tin nhắn `SYSTEM`. | Ảnh hưởng điều kiện `messageType == SYSTEM` ở Backend và menu UI. |
| 4 | **Khi Recall, giao diện hiển thị Tombstone hay ẩn hoàn toàn?** | Hiển thị **Tombstone** (*"Tin nhắn đã được thu hồi"*), khớp với yêu cầu lưu tombstone ở Mục 3.2. | Ảnh hưởng `MessageResponse` và render UI trong `ChatThread.jsx`. |
| 5 | **Khi cả hai xóa conversation, cleanup Media ngay lập tức hay chờ retention (ví dụ 7/30 ngày)?** | Cleanup **ngay qua `MediaDeleteOutbox`** khi cả hai participant đã xóa (đơn giản, không cần thêm job retention mới). | Nếu cần retention 7/30 ngày thì phải bổ sung job quét `conversations` hết hạn trước khi `detachMedia`. |
| 6 | **Nếu A xóa conversation rồi B nhắn tin mới vào cùng `pair_key`, hội thoại có hiện lại cho A (chỉ hiện tin mới từ mốc `cleared_before_message_id`) không?** | **Có** — đặt lại `cp.deleted_at = NULL` cho A khi có tin nhắn mới hoặc A mở lại hội thoại, vẫn ẩn tin cũ `<= cleared_before_message_id`. | Nếu không hiện lại thì A sẽ không bao giờ nhận được tin nhắn mới từ B vì `participant_pair_key` là duy nhất. |

---

## 8. Test Plan (Phân loại Unit / Integration / Manual E2E)

| # | Kịch bản kiểm thử | Kết quả kỳ vọng | Phân loại |
|---|---|---|---|
| 1 | Delete-for-me ở cả hai chiều (`USER` / `STORE`) | Người xóa không thấy nữa (`GET /messages`), người còn lại vẫn thấy bình thường | Integration |
| 2 | Delete-for-me tin nhắn có Media | Người còn lại vẫn thấy Media và xin được Signed URL `200 OK`; không tạo `MediaDeleteOutbox` | Integration |
| 3 | Recall-for-everyone (TEXT & MEDIA) | Cả hai bên thấy `recalled=true, content=null, media=[]`; Media bị detach & vào `MediaDeleteOutbox` | Integration |
| 4 | Người ngoài hội thoại (kể cả `ADMIN` ngoài hội thoại) gọi Delete/Recall/Delete Conv | Từ chối `403 ACCESS_DENIED` / `404` | Integration |
| 5 | Seller với `USER` identity và `STORE` identity ở 2 hội thoại khác nhau | Thao tác trên hội thoại này không ảnh hưởng hội thoại kia | Integration |
| 6 | Delete conversation 1 phía | Hội thoại biến mất khỏi `GET /conversations` của người xóa; phía kia vẫn thấy đủ | Integration |
| 7 | Delete conversation cả 2 phía | Toàn bộ `MediaLink` bị detach, `MediaFile -> PENDING_DELETE`, tạo `MediaDeleteOutbox` | Integration |
| 8 | Media được tham chiếu bởi entity khác | `existsByMediaId == true` -> **không** xóa `MediaFile` và **không** tạo `MediaDeleteOutbox` | Unit / Integration |
| 9 | R2 Outbox cleanup thành công & thất bại/retry | Thành công -> `DELETED`/`DONE`; Lỗi R2 -> tăng `retry_count`, giữ `PENDING` retry | Integration |
| 10 | Concurrent Delete-for-me / Concurrent Delete Conversation / Concurrent Recall | Không lỗi 500, không duplicate `uk_msg_user_deletion` / `uk_media_outbox_media`, không deadlock | Integration (Multi-thread) |
| 11 | Signed URL cũ vs cấp URL mới sau Recall/Delete | URL mới bị từ chối `404`; xác nhận hành vi TTL 600s của URL cũ | Integration + Manual |
| 12 | Rollback khi lỗi giữa chừng (ví dụ lỗi trong lúc detach batch) | Transaction rollback hoàn toàn, không có trạng thái nửa vời | Integration |
| 13 | Regression tin nhắn `TEXT` và `MEDIA` cũ + Polling + Cache UI | Tin nhắn cũ hiển thị đúng; xóa/thu hồi không bị polling làm hiện lại; Desktop/Mobile responsive | Integration + Manual E2E |

---

## 9. Implementation Breakdown

| Slice | Phạm vi (Scope) | File dự kiến thay đổi | Dependencies | Acceptance Criteria |
|---|---|---|---|---|
| **MSG-04A** | Source Audit & Technical Design | `docs/18-Message-Delete-Recall-Technical-Design.md` | MSG-03 hoàn thành | Chủ dự án review & chốt 6 câu hỏi Mục 7.3 |
| **MSG-04B** | Database Migration `V12` + Backend API (`Delete-for-me`, `Recall`, `Delete Conversation`, `MediaAccessService`, `MediaLinkService` cleanup) | `V12__add_message_delete_recall.sql`, `Message.java`, `ConversationParticipant.java`, `MessageUserDeletion.java`, Repositories, `ChatService.java`, `ConversationController.java`, `MediaLinkService.java`, `MediaAccessService.java`, DTOs | MSG-04A được duyệt | Toàn bộ Backend Integration Tests & Maven build PASS |
| **MSG-04C** | Frontend UI (Menu thao tác message, Confirm dialogs, Tombstone UI, Delete conversation, Sync React Query + `olderMessages`) | `chatApi.js`, `useChat.js`, `ChatThread.jsx`, `ConversationList.jsx`, `MessagesPage.jsx` | MSG-04B hoàn thành | `oxlint` 0 errors, `vite build` PASS |
| **MSG-04D** | Kiểm thử tích hợp End-to-End Desktop & Mobile + Cập nhật Progress Log | `docs/10-Progress-Log.md` | MSG-04B + MSG-04C | Kiểm thử thực tế 2 tài khoản song song PASS |

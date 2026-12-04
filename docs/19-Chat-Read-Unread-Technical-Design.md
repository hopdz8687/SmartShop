# MSG-05A — Source Audit & Technical Design: Read / Unread Messaging

> **Trạng thái tài liệu**: Bản thiết kế kỹ thuật (Audit & Design ONLY — **chưa triển khai code/migration**).  
> **Phạm vi**: MSG-05 (Đánh dấu đã đọc / chưa đọc, Unread Count theo hội thoại, Read Receipt cho người gửi và Đồng bộ UI).  
> **Tiền điều kiện**: MSG-01, MSG-02 (Participant Identity `USER` / `STORE`), MSG-03 (Chat Media), MSG-04 (Delete / Recall / Delete Conversation) đã hoàn thành.

---

## 1. Executive Summary

### 1.1 Mục tiêu
Bổ sung cơ chế theo dõi trạng thái **đã đọc / chưa đọc** cho hệ thống nhắn tin 1-1 SmartShop:
1. Hiển thị `unreadCount` (số tin nhắn chưa đọc) trên từng cuộc hội thoại ở `ConversationList`.
2. Đánh dấu đã đọc (`POST /api/v1/conversations/{conversationId}/read`) chỉ khi người dùng thực sự mở và đang xem hội thoại, tuyệt đối không đánh dấu đã đọc khi polling chạy ở nền.
3. Hiển thị trạng thái **Đã gửi / Đã xem** (`readAt` / `read`) cho tin nhắn do người dùng hiện tại gửi.
4. Đồng bộ mượt mà giữa `ConversationList`, `ChatThread` và React Query cache trên Desktop và Mobile.

### 1.2 Kết luận kiến trúc cốt lõi
- **Tái sử dụng `messages.read_at` sẵn có**: Không cần tạo bảng mới hay thêm cột mới vào `messages` vì mọi cuộc hội thoại trong SmartShop đều là **1-1** (mỗi tin nhắn chỉ có đúng 1 người gửi và 1 người nhận).
- **Truy vấn Unread Count không N+1**: Sử dụng 1 câu query `GROUP BY conversation_id` trong `ChatService.getMyConversations()`, tôn trọng đầy đủ `deleted_at`, `cleared_before_message_id`, `message_user_deletions`, `recalled_at` và loại trừ `SYSTEM`.
- **Idempotent & Không lock hội thoại**: `markConversationAsRead` dùng conditional bulk `UPDATE messages SET read_at = :now WHERE ... AND read_at IS NULL`, an toàn trước concurrent mark-read và polling.

---

## 2. Source Audit — Hiện trạng thực tế

Đối chiếu trực tiếp từ source code trong repository `SmartShop` (`main`):

### 2.1 Cơ chế đọc hiện tại (`read_at`)
- **Đã có trong source**:
  - `V1__init_schema.sql` (dòng 347): cột `read_at DATETIME(3)` đã tồn tại trên bảng `messages`.
  - `Message.java` (dòng 83–84): `@Column(name = "read_at") private LocalDateTime readAt;`.
  - `V12__add_message_delete_recall.sql` (dòng 22): tham chiếu `AFTER read_at`.
- **Chưa có trong source**:
  - Qua quét toàn bộ `backend/src` và `frontend/src`, `readAt` / `read_at` **chưa được sử dụng** ở bất kỳ repository, service, controller, DTO hay component frontend nào.
  - `ConversationResponse.java` chưa có `unreadCount`.
  - `MessageResponse.java` chưa có `readAt` / `read`.
  - `ConversationController.java` chưa có endpoint mark-read.

### 2.2 Mô hình Participant & Khả năng tái sử dụng `read_at`
- `ConversationParticipant.java` và `V10__upgrade_chat_participant_identity.sql` khóa cứng `participant_slot IN (1, 2)` với `UNIQUE (conversation_id, participant_slot)`. `ChatService` chặn `CANNOT_CHAT_SELF` và `CANNOT_CHAT_OWN_STORE`.
- Vì vậy, mọi cuộc hội thoại đều là **1-1** (1 người gửi `sender_id` và 1 người nhận còn lại). Không có chat nhóm nhiều người nhận -> **`messages.read_at` tái sử dụng được an toàn 100%** cho cả hội thoại `USER ↔ USER`, `USER ↔ STORE` và `STORE ↔ STORE`.
- **Tin nhắn `SYSTEM`**: Hiện `Message` với `messageType = SYSTEM` có `sender` là một `User` cụ thể (ví dụ actor). Nếu không loại trừ `message_type <> 'SYSTEM'`, tin nhắn hệ thống sẽ bị đếm nhầm thành tin nhắn chưa đọc cho phía kia.

### 2.3 Luồng Backend & Frontend hiện tại
- `ChatService.getMyConversations(userId, pageable)`: Lấy `Page<Long> idPage` qua `findMemberConversationIds` (đã lọc `cp.deletedAt IS NULL`), nạp batch `Conversation`, `ConversationParticipant` và `findLatestVisibleByConversationIdIn(userId, ids)`. Có thể nạp batch `unreadCount` theo cùng `ids` mà không gây N+1.
- `ChatService.getConversationMessages(userId, conversationId, pageable)`: `@Transactional(readOnly = true)`, gọi `findVisibleWithSenderByConversationId` (đã lọc `clearedBeforeMessageId` và `message_user_deletions`).
- Frontend `useChat.js`: Polling `conversations` mỗi 8s (`refetchInterval: 8000`) và polling `messages` mỗi 4s (`refetchInterval: 4000`).
- Frontend `MessagesPage.jsx`, `ConversationList.jsx`, `ChatThread.jsx`: `ChatThread` được mount theo `key={activeConversation?.id || 'empty'}`.

---

## 3. Business Rules đề xuất

Phân tách rõ:
- **Suy ra từ quy tắc đã khóa (MSG-02 / MSG-04)**:
  1. Quyền đọc xác định theo tư cách thành viên trong `conversation_participants` (`USER` hoặc `STORE` chưa soft-delete), không phân biệt `senderIdentityType` hay suy đoán theo role.
  2. Không bao giờ đánh dấu tin nhắn của chính mình (`m.sender_id <> :actorUserId`).
  3. Tin nhắn đã Recall (`recalled_at IS NOT NULL`), đã Delete-for-me (`message_user_deletions`), hoặc nằm trước `cleared_before_message_id` không được tính vào `unreadCount`.
  4. Hội thoại đã bị participant hiện tại xóa (`cp.deleted_at IS NOT NULL`) không hiển thị và không tính `unreadCount` cho đến khi được reactivate.
  5. `GET /conversations` và `GET /conversations/{id}/messages` là các endpoint **chỉ đọc**, tuyệt đối không tự cập nhật `read_at` khi polling.
- **Đề xuất mới (chờ xác nhận tại Mục 10)**:
  1. Loại trừ tin nhắn `SYSTEM` khỏi `unreadCount` và `markRead`.
  2. Dùng endpoint `POST /api/v1/conversations/{conversationId}/read` (có `lastReadMessageId` tùy chọn) để đánh dấu đã đọc.
  3. Hiển thị `Đã xem` / `Đã gửi` trên tin nhắn do mình gửi (chỉ hiện ở tin nhắn mới nhất của mình hoặc mọi tin nhắn chưa thu hồi).

---

## 4. Database Design

- **Không cần tạo bảng mới hoặc thêm cột mới** — tái sử dụng hoàn toàn `messages.read_at DATETIME(3) NULL` đã có từ `V1`.
- **Đề xuất Migration `V13__add_chat_read_unread_index.sql`** (chỉ bổ sung index tối ưu hiệu năng cho MariaDB 10.4.32):
  ```sql
  -- ============================================================================
  -- SmartShop Database Migration V13: MSG-05 Read/Unread Query Index
  -- Alters: messages (composite index for unread count & bulk mark-read)
  -- Compatible with MariaDB 10.4.32 (XAMPP) / InnoDB
  -- ============================================================================

  CREATE INDEX idx_messages_conv_read_sender
    ON messages (conversation_id, read_at, sender_id, id);
  ```
- **Lý do index**: Hỗ trợ cả truy vấn đếm unread (`WHERE conversation_id IN (...) AND read_at IS NULL AND sender_id <> :userId`) và câu lệnh `UPDATE messages SET read_at = :now WHERE conversation_id = :convId AND read_at IS NULL AND sender_id <> :userId` quét trực tiếp các dòng chưa đọc mà không phải full-scan toàn bộ lịch sử hội thoại.

---

## 5. Repository Query Design

### 5.1 Batch Unread Count (`MessageRepository`) — Không N+1
```java
@Query("""
    SELECT m.conversation.id, COUNT(m.id)
    FROM Message m
    JOIN ConversationParticipant cp
      ON cp.conversation.id = m.conversation.id
     AND cp.user.id = :userId
    WHERE m.conversation.id IN :conversationIds
      AND cp.deletedAt IS NULL
      AND m.sender.id <> :userId
      AND m.messageType <> com.smartshop.modules.chat.entity.MessageType.SYSTEM
      AND m.readAt IS NULL
      AND m.recalledAt IS NULL
      AND (cp.clearedBeforeMessageId IS NULL OR m.id > cp.clearedBeforeMessageId)
      AND NOT EXISTS (
          SELECT 1 FROM MessageUserDeletion mud
          WHERE mud.message.id = m.id AND mud.user.id = :userId
      )
    GROUP BY m.conversation.id
    """)
List<Object[]> countUnreadByConversationIdIn(
    @Param("userId") Long userId,
    @Param("conversationIds") List<Long> conversationIds
);
```

### 5.2 Bulk Conditional Mark-Read (`MessageRepository`)
```java
@Modifying(clearAutomatically = true, flushAutomatically = true)
@Query("""
    UPDATE Message m
    SET m.readAt = :readAt
    WHERE m.conversation.id = :conversationId
      AND m.sender.id <> :actorUserId
      AND m.messageType <> com.smartshop.modules.chat.entity.MessageType.SYSTEM
      AND m.readAt IS NULL
      AND m.recalledAt IS NULL
      AND (:maxMessageId IS NULL OR m.id <= :maxMessageId)
      AND (:clearedBeforeId IS NULL OR m.id > :clearedBeforeId)
      AND NOT EXISTS (
          SELECT 1 FROM MessageUserDeletion mud
          WHERE mud.message.id = m.id AND mud.user.id = :actorUserId
      )
    """)
int markConversationMessagesAsRead(
    @Param("conversationId") Long conversationId,
    @Param("actorUserId") Long actorUserId,
    @Param("readAt") LocalDateTime readAt,
    @Param("maxMessageId") Long maxMessageId,
    @Param("clearedBeforeId") Long clearedBeforeId
);
```
- **Lưu ý**: Không cập nhật tin nhắn của chính `actorUserId`, không cập nhật tin nhắn đã `recalled`, không cập nhật tin nhắn ngoài `conversationId` hoặc trước `clearedBeforeId`, và nếu client truyền `lastReadMessageId` thì chỉ mark các tin nhắn mà client đã thực sự render (`m.id <= :maxMessageId`).

---

## 6. Backend Service & API Contract

### 6.1 Endpoint mới: `POST /api/v1/conversations/{conversationId}/read`
- **Request Body (Optional)**:
  ```json
  {
    "lastReadMessageId": 245
  }
  ```
  - Cho phép body rỗng (`@RequestBody(required = false)`): nếu không truyền `lastReadMessageId`, mặc định đánh dấu toàn bộ tin nhắn peer hợp lệ hiện có trong hội thoại.
- **Response (`200 OK`)**:
  ```json
  {
    "success": true,
    "message": "Messages marked as read",
    "data": {
      "conversationId": 12,
      "markedCount": 3,
      "readAt": "2026-12-04T15:55:00"
    }
  }
  ```
- **Authorization**:
  - Xác minh `conversationId` tồn tại (`404 CONVERSATION_NOT_FOUND`).
  - Xác minh `actorUserId` là thành viên hợp lệ trong `conversation_participants` (`USER` hoặc `STORE` chưa soft-delete — `403 ACCESS_DENIED`).
  - Nếu `actorParticipant.deletedAt != null` (đã xóa hội thoại phía mình và chưa reactivate): không mark read, trả `markedCount = 0` (hoặc `403`/`404` tùy quy tắc, khuyến nghị an toàn trả `markedCount = 0` và không làm sống lại hội thoại).
- **Transaction boundary**: `@Transactional` trên `ChatService.markConversationAsRead()`.

### 6.2 Mở rộng DTO
- **`ConversationResponse`**: thêm `private long unreadCount;` (mặc định `0`).
- **`MessageResponse`**: thêm `private LocalDateTime readAt;` và `private boolean read;` (`read = message.getReadAt() != null && message.getRecalledAt() == null`). Nếu tin nhắn đã Recall (`recalled == true`), trả `readAt = null`, `read = false`.

---

## 7. Frontend UX & React Query Design

### 7.1 `ConversationList.jsx` — Unread Badge
- Khi `conv.unreadCount > 0`:
  - Hiển thị badge tròn màu nổi (`bg-primary text-primary-foreground`) ở cạnh phải dòng preview hoặc cạnh thời gian (`conv.unreadCount > 99 ? '99+' : conv.unreadCount`).
  - Làm đậm nhẹ tên đối phương và dòng `lastMessageContent` (`font-semibold text-foreground`) để người dùng nhận diện nhanh hội thoại có tin mới.

### 7.2 `ChatThread.jsx` — Cơ chế Mark-Read thông minh (Không spam mỗi 4 giây)
- **Điều kiện kích hoạt `markRead`**:
  1. `conversationId` hợp lệ và `ChatThread` đang mở.
  2. Tab trình duyệt đang active/visible (`document.visibilityState === 'visible'` — lắng nghe sự kiện `visibilitychange`).
  3. Tìm `maxUnreadPeerMessageId` trong `mergedMessages` (`msg.senderId !== currentUserId && !msg.readAt && !msg.recalled && msg.messageType !== 'SYSTEM'`).
  4. Chỉ gọi `markReadMutation.mutate({ conversationId, lastReadMessageId: maxUnreadPeerMessageId })` nếu `maxUnreadPeerMessageId != null` **và** khóa `${conversationId}:${maxUnreadPeerMessageId}` khác với `lastMarkedKeyRef.current` **và** `!markReadMutation.isPending`.
- **Xử lý chuyển nhanh giữa 2 hội thoại**:
  - Truyền `conversationId` trực tiếp trong biến mutation thay vì đóng cứng vào closure hook, giúp `onSuccess` cập nhật đúng cache của `conversationId` vừa được mark-read kể cả khi user đã click sang hội thoại khác.
- **Đồng bộ React Query Cache**:
  - `onSuccess(res, { conversationId, lastReadMessageId })`:
    - Cập nhật `CONVERSATIONS_QUERY_KEY` via `setQueriesData`: đặt `unreadCount: 0` (hoặc giảm đúng số lượng) cho `conversationId`.
    - Cập nhật `conversationMessagesQueryKey(conversationId)`: gắn `readAt` và `read: true` cho các tin nhắn peer `<= lastReadMessageId`.

### 7.3 `ChatThread.jsx` — Read Receipt UI
- Trên tin nhắn của mình (`isOwn && !isRecalled && msg.messageType !== 'SYSTEM'`):
  - Hiển thị nhãn nhỏ cạnh giờ gửi: `Đã xem` (màu `text-primary` / icon `CheckCheck`) khi `msg.read` (`msg.readAt != null`), hoặc `Đã gửi` (màu `text-muted-foreground` / icon `Check`) khi `!msg.read`.
  - Mobile & Desktop: bố cục gọn trong dòng timestamp dưới bubble, không làm vỡ layout.

---

## 8. Concurrency, Security & Performance

- **Hai request mark-read đồng thời**: Câu lệnh SQL `UPDATE ... WHERE read_at IS NULL` chạy nguyên tử ở mức hàng InnoDB; request thứ nhất trả `markedCount = N`, request thứ hai thấy `read_at IS NOT NULL` và trả `markedCount = 0` — hoàn toàn idempotent, không lỗi, không deadlock.
- **Tin nhắn mới đến đúng lúc mark-read**: Nhờ tham số `lastReadMessageId` (`m.id <= :maxMessageId`), tin nhắn mới có `id > lastReadMessageId` vẫn giữ `read_at IS NULL` nên `unreadCount` vẫn tăng và badge vẫn hiện cho tới khi người dùng thực sự thấy tin nhắn đó.
- **Polling và mark-read đồng thời**: `GET /messages` chỉ đọc (`readOnly = true`), không bao giờ mutate DB.
- **Tránh lock `Conversation`**: Bulk `UPDATE` chỉ khóa các dòng `messages` thỏa `read_at IS NULL`, không khóa bảng `conversations` hay `conversation_participants`, tránh xung đột với `sendMessage` / `openOrCreateConversation`.
- **Chống IDOR**: Mọi truy vấn `unreadCount` và `markRead` đều xác minh `ConversationParticipant` từ `currentUser.getUserId()` trong JWT, không tin `userId` hay `unreadCount` từ client.

---

## 9. Test Plan

| # | Kịch bản kiểm thử | Kết quả kỳ vọng | Phân loại |
|---|---|---|---|
| 1 | A gửi tin nhắn cho B (TEXT & MEDIA) | `unreadCount` phía B = `1`; phía A = `0`; tin của A hiển thị `Đã gửi` | Integration |
| 2 | B gọi `POST /conversations/{id}/read` | `markedCount = 1`, `readAt != null`; `unreadCount` phía B = `0`; tin phía A hiển thị `Đã xem` (`read = true`) | Integration |
| 3 | A gọi `POST /conversations/{id}/read` cho tin của chính A | `markedCount = 0`, `readAt` của tin A vẫn `NULL` | Integration |
| 4 | Polling `GET /messages` hoặc `GET /conversations` ở nền | Không tự cập nhật `read_at`, `unreadCount` giữ nguyên | Integration |
| 5 | Tin nhắn bị Recall trước khi B đọc | Không tính vào `unreadCount` của B; `readAt = null` | Integration |
| 6 | B Delete-for-me một tin nhắn chưa đọc | Tin đó không còn tính vào `unreadCount` của B | Integration |
| 7 | B Delete conversation rồi A nhắn tin mới (`reactivation`) | Tin cũ `<= cleared_before_message_id` không tính unread; chỉ tin mới tính `unreadCount = 1` | Integration |
| 8 | Tin nhắn `SYSTEM` | Không tính vào `unreadCount` | Integration |
| 9 | Người ngoài hội thoại (kể cả `ADMIN` ngoài hội thoại) gọi `POST /read` | `403 ACCESS_DENIED` | Integration |
| 10 | Concurrent `POST /read` (2 request đồng thời) | Cả 2 trả `200 OK`, tổng `markedCount` hợp lệ, không deadlock/500 | Integration (Multi-thread) |
| 11 | Tin mới đến ngay lúc `POST /read` kèm `lastReadMessageId` | Tin mới (`id > lastReadMessageId`) vẫn giữ `read_at IS NULL` (`unreadCount = 1`) | Integration |
| 12 | Seller dùng `USER` identity và `STORE` identity ở 2 hội thoại | `unreadCount` và `readAt` tách biệt hoàn toàn giữa 2 hội thoại | Integration |
| 13 | N+1 check khi `GET /conversations` có 20 hội thoại | Chỉ chạy 1 query batch `countUnreadByConversationIdIn` | Integration / SQL Log |
| 14 | Frontend UI Desktop/Mobile | Badge unread, chuyển tab/hội thoại nhanh, `visibilitychange`, `Đã gửi`/`Đã xem` | Manual E2E |

---

## 10. Các quyết định cần chủ dự án phê duyệt

| # | Câu hỏi nghiệp vụ | Đề xuất kỹ thuật | Tác động nếu chọn khác |
|---|---|---|---|
| 1 | **Tin nhắn `SYSTEM` có tính vào `unreadCount` không?** | **Không tính** (loại trừ `SYSTEM`). | Nếu tính, user sẽ thấy badge unread ngay khi hệ thống tạo thông báo dù đối phương chưa nhắn. |
| 2 | **Read receipt (`Đã xem` / `Đã gửi`) hiển thị trên mỗi tin nhắn của mình hay chỉ ở tin nhắn cuối cùng của mình?** | Hiển thị nhẹ trên **tin nhắn cuối cùng do mình gửi** (hoặc tất cả tin nhắn của mình nếu muốn chi tiết). | Ảnh hưởng mật độ UI trên bong bóng chat ở MSG-05C. |
| 3 | **Có cần hiển thị tổng số tin nhắn chưa đọc (badge tổng) trên menu `Tin nhắn` ở `AppShell` / `MobileNavDrawer` không?** | Khuyến nghị **Có** (hoặc tách thành phần tùy chọn trong MSG-05C) bằng cách cộng `unreadCount` từ `CONVERSATIONS_QUERY_KEY` hoặc endpoint nhẹ `/conversations/unread-total`. | Nếu chỉ hiển thị trong `ConversationList`, người dùng ở trang `/products` sẽ không biết có tin nhắn mới. |

---

## 11. Implementation Plan

- **MSG-05B (Database & Backend)**:
  1. Tạo `V13__add_chat_read_unread_index.sql` (`idx_messages_conv_read_sender`).
  2. Bổ sung `countUnreadByConversationIdIn` và `markConversationMessagesAsRead` vào `MessageRepository.java`.
  3. Cập nhật `ConversationResponse` (`unreadCount`), `MessageResponse` (`readAt`, `read`), tạo `MarkReadRequest` & `MarkReadResponse`.
  4. Triển khai `ChatService.markConversationAsRead()`, tích hợp `unreadCount` batch vào `getMyConversations()`, thêm `POST /api/v1/conversations/{conversationId}/read` vào `ConversationController`.
  5. Viết `ChatReadUnreadIntegrationTest` bao phủ toàn bộ 13 kịch bản Backend + chạy full test suite + `mvnw package`.
- **MSG-05C (Frontend)**:
  1. Thêm `chatApi.markAsRead(conversationId, lastReadMessageId)` và `useMarkConversationReadMutation` trong `useChat.js`.
  2. Hiển thị badge `unreadCount` trong `ConversationList.jsx`.
  3. Tích hợp auto mark-read (khi tab visible + có unread peer message + chống gọi lặp mỗi 4s) và Read Receipt (`Đã gửi` / `Đã xem`) trong `ChatThread.jsx`.
  4. Chạy `oxlint`, `vite build` và kiểm thử E2E Desktop/Mobile.

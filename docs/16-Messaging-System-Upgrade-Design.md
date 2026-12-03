# MSG-01 & MSG-02: Audit hệ thống Tin nhắn SmartShop & Thiết kế nâng cấp

> **Trạng thái tài liệu:**
> - **MSG-01 (Sửa đồng bộ Avatar):** **Completed / Accepted** (đã triển khai & kiểm thử, không thay đổi Database).
> - **MSG-02 (Hội thoại dựa trên Participant Identity & Chat tự do):** **Approved Business Rules / Technical Design In Progress** (chỉ mới lập thiết kế kỹ thuật, chưa triển khai code/migration).
> - **MSG-03, MSG-04, MSG-05:** **Proposal / Future Scope** (chưa triển khai, còn các câu hỏi chờ phê duyệt tại Mục 13).
>
> **Lưu ý tuân thủ:** Tài liệu này tuân thủ `AGENTS.md`, SQL DDL v2.1 đã duyệt và các tài liệu nghiệp vụ hiện hành. Trong phạm vi task hoàn thiện thiết kế MSG-02, **không có thay đổi source code, Flyway migration hay Database nào được thực hiện**.

---

## 1. Executive Summary

Hệ thống Tin nhắn MVP ban đầu của SmartShop được xây dựng theo mô hình **Customer ↔ Store** (1-1 cố định), sử dụng **REST polling** (`8s` cho danh sách hội thoại, `4s` cho luồng tin nhắn) và chỉ hỗ trợ tin nhắn văn bản (`TEXT`).

- **Đã hoàn thành ở MSG-01:** Xử lý triệt để lỗi không đồng bộ avatar/logo bằng cách bổ sung `customerAvatarUrl` vào `ConversationResponse`, `senderAvatarUrl` vào `MessageResponse`, cập nhật hiển thị live + fallback ở `ConversationList.jsx` và `ChatThread.jsx`, và invalidate cache `['chat', 'conversations']` / `['chat', 'messages']` khi đổi avatar/logo.
- **Mục tiêu MSG-02 (đang thiết kế):** Chuyển đổi từ mô hình khóa cứng `Customer ↔ Store` sang mô hình **Participant Identity** (`USER` và `STORE`), cho phép nhắn tin tự do `USER ↔ USER`, `USER ↔ STORE`, `STORE ↔ STORE`, mở quyền cho `ADMIN` (`USER` identity), cho phép `SELLER` chọn danh tính Cá nhân hoặc Cửa hàng độc lập mà vẫn giữ tương thích ngược hoàn toàn với dữ liệu lịch sử.

---

## 2. Current Architecture & Audit Findings

> **Phân biệt hiện trạng:** Các mô tả dưới đây phản ánh trạng thái mã nguồn thực tế sau khi hoàn thành **MSG-01** (trước khi triển khai MSG-02).

### 2.1. Backend & Database

| Thành phần | Vị trí mã nguồn | Hiện trạng (sau MSG-01) & Giới hạn đối với MSG-02 |
|---|---|---|
| Bảng `conversations` | `backend/src/main/resources/db/migration/V1__init_schema.sql#L328-L339` | Có `customer_id` (`FK -> users.id`, `NOT NULL`) và `store_id` (`FK -> stores.id`, `NOT NULL`), `UNIQUE KEY uk_conversation_customer_store(customer_id, store_id)`. Chưa có bảng `conversation_participants` nên chưa hỗ trợ `USER ↔ USER`, `STORE ↔ STORE`, hay `ADMIN`. |
| Bảng `messages` | `backend/src/main/resources/db/migration/V1__init_schema.sql#L341-L352` | Có `sender_id` (`FK -> users.id`), `content TEXT NOT NULL`, `message_type ENUM('TEXT','IMAGE','SYSTEM')`, `read_at DATETIME(3)`, `created_at`. Chưa phân biệt `sender_identity_type` (`USER` vs `STORE`) trên từng tin nhắn. |
| Entity `Conversation`, `Message` | `backend/src/main/java/com/smartshop/modules/chat/entity/Conversation.java`, `Message.java` | Khớp DDL v2.1; `MessageType` hiện có `TEXT`, `IMAGE`, `SYSTEM`. |
| DTOs | `ConversationResponse.java#L15-L42`, `MessageResponse.java#L14-L35` | **MSG-01 đã bổ sung** `customerAvatarUrl` và `senderAvatarUrl` (đọc live từ `User`/`Store`). Chưa có `myParticipant` / `counterparty` cho mô hình đa danh tính. |
| Repository | `ConversationRepository.java#L17-L37`, `MessageRepository.java#L15-L26` | Dùng `@EntityGraph(attributePaths = {"customer", "store", "store.user"})` và `findLatestByConversationIdIn` (batch query, không bị N+1). |
| Service | `ChatService.java#L71-L222` | `openOrCreateConversation` chỉ nhận `storeId`, chặn `store.getUser().getId().equals(customerId)` (`CANNOT_CHAT_OWN_STORE`). `sendMessage` ép cứng `MessageType.TEXT`. |
| Authorization & IDOR | `ChatService.java#L201-L213`, `SecurityConfig.java#L95-L96` | `verifyMembership` kiểm tra `customer.id == userId` hoặc `store.user.id == userId && store.deletedAt == null`. `SecurityConfig` đang giới hạn `POST /api/v1/conversations` cho `CUSTOMER` và `/api/v1/conversations/**` cho `CUSTOMER`, `SELLER` (chưa cho `ADMIN`). |

### 2.2. Frontend

| Thành phần | Vị trí mã nguồn | Hiện trạng (sau MSG-01) & Giới hạn đối với MSG-02 |
|---|---|---|
| API & Hooks | `frontend/src/features/chat/api/chatApi.js`, `useChat.js` | Dùng React Query polling (`8000ms` conversations, `4000ms` messages, `refetchIntervalInBackground: false`). |
| Trang chính & Routing | `frontend/src/features/chat/pages/MessagesPage.jsx`, `frontend/src/routes/AppRouter.jsx#L66-L70` | `/messages` hiện giới hạn `allowedRoles={['CUSTOMER', 'SELLER']}`. `MessagesPage` ưu tiên bản ghi từ `conversations` trước `location.state?.initialConversation`. |
| Danh sách hội thoại | `frontend/src/features/chat/components/ConversationList.jsx` | **MSG-01 đã cập nhật** `ConversationAvatar` hiển thị live `storeLogoUrl` / `customerAvatarUrl` kèm fallback. Vẫn đang suy diễn vai trò qua `isCustomerSide = conv.customerId === currentUserId`. |
| Luồng chat | `frontend/src/features/chat/components/ChatThread.jsx` | **MSG-01 đã cập nhật** `ParticipantAvatar` cho header và tin nhắn đối phương (`!isOwn`). Phân trang `page=0, size=30` (`createdAt,desc,id,desc`) đảo mảng ở client. |
| Đồng bộ Cache | `AccountPage.jsx#L159-L166`, `SellerStorePage.jsx` | **MSG-01 đã cập nhật** invalidate `CONVERSATIONS_QUERY_KEY` và `['chat', 'messages']` sau khi cập nhật avatar/logo. |

### 2.3. Media Infrastructure (Tài liệu tham chiếu cho MSG-03 / MSG-04)

- `V6__add_media_management.sql#L7-L68`: `media_files.purpose` và `media_links.entity_type` là `VARCHAR(40)`, dễ mở rộng `CHAT_MEDIA` và `MESSAGE` mà không đổi DDL bảng Media.
- `MediaValidationService.java`, `MediaLinkService.java`, `MediaAccessService.java`: đã sẵn sàng validation magic bytes/MIME (`IMAGE` ≤ 5 MB, `VIDEO` ≤ 50 MB) và `MediaDeleteOutbox`.

### 2.4. Realtime & Hiệu năng

- Hiện dùng 100% REST polling (`useChat.js`). `backend/pom.xml` chưa có `spring-boot-starter-websocket`.
- Cột `messages.read_at` có trong DB nhưng chưa được sử dụng.

---

## 3. Root Cause: Avatar Synchronization (Đã xử lý ở MSG-01)

> **Trạng thái:** **Completed / Accepted**. Phần này được giữ nguyên làm hồ sơ kỹ thuật của MSG-01.

1. **Nguyên nhân gốc rễ trước MSG-01:**
   - `ConversationResponse` thiếu `customerAvatarUrl`; `MessageResponse` thiếu `senderAvatarUrl`.
   - `ConversationList.jsx` và `ChatThread.jsx` chỉ render `<img>` khi `isCustomerSide && storeLogoUrl`, và không hiển thị avatar cạnh tin nhắn đối phương.
   - `AccountPage.jsx` và `SellerStorePage.jsx` chưa invalidate cache chat khi cập nhật avatar/logo.
2. **Giải pháp đã nghiệm thu ở MSG-01:**
   - Bổ sung `customerAvatarUrl` và `senderAvatarUrl` live từ `users`/`stores` trong `ConversationResponse` và `MessageResponse`.
   - Bổ sung `ConversationAvatar` và `ParticipantAvatar` có `onError` fallback.
   - Invalidate `['chat', 'conversations']` và `['chat', 'messages']` khi đổi avatar/logo.

---

## 4. Proposed Business Model (MSG-02 — Approved Business Rules)

Các quy tắc nghiệp vụ dưới đây **đã được chủ dự án phê duyệt** cho MSG-02:

### 4.1. Định nghĩa Danh tính (Participant Identity)

Mỗi bên tham gia hội thoại được xác định bởi một **Participant Identity** gồm `(identityType, userId, storeId)`:
- **`USER` identity:**
  - Áp dụng cho `CUSTOMER`, `ADMIN`, và `SELLER` khi nhắn với tư cách cá nhân.
  - Đại diện bằng `user_id` (với `store_id = NULL`).
  - Tên và ảnh hiển thị lấy live từ `users.full_name` và `users.avatar_url`.
- **`STORE` identity:**
  - Chỉ áp dụng cho `SELLER` khi nhắn với tư cách Cửa hàng.
  - Đại diện bằng `store_id` (cùng `user_id = stores.user_id` để xác định quyền sở hữu).
  - **Điều kiện hợp lệ bắt buộc:** Store phải thuộc về tài khoản Seller đang đăng nhập (`stores.user_id == currentUserId`), có `status = ACTIVE` và `deleted_at IS NULL`.
  - Tên và ảnh hiển thị lấy live từ `stores.store_name` và `stores.logo_url`.

### 4.2. Tính độc lập của hai danh tính trên một tài khoản Seller

- Một tài khoản `SELLER` có thể đồng thời sở hữu cả `USER` identity (cá nhân) và `STORE` identity (cửa hàng), nhưng **hai danh tính này hoàn toàn độc lập và không được đánh đồng**.
- Một `SELLER` có thể tham gia nhiều hội thoại khác nhau bằng các danh tính khác nhau (ví dụ: dùng `USER` identity để mua hàng/hỏi thăm Shop khác, và dùng `STORE` identity để tư vấn khách hàng hoặc trao đổi với Shop khác).
- **Quy tắc tách biệt hội thoại:** `USER A ↔ STORE B` và `STORE A ↔ STORE B` là **hai hội thoại độc lập hoàn toàn**, không gộp chung lịch sử giữa hai danh tính.
- Mỗi hội thoại gắn cố định với **đúng hai participant identity** từ lúc khởi tạo; không cho phép đổi danh tính bên trong một hội thoại đã tồn tại.

### 4.3. Các cặp danh tính được phép & Quy tắc chống tự nhắn tin

1. **Ba loại cặp danh tính được hỗ trợ:**
   - `USER ↔ USER` (Customer/Seller/Admin nhắn cho nhau với tư cách cá nhân).
   - `USER ↔ STORE` (Customer/Seller cá nhân/Admin nhắn với một Store).
   - `STORE ↔ STORE` (Store nhắn với Store khác).
2. **Không yêu cầu đơn hàng hoặc giao dịch trước khi chat.**
3. **Quy tắc chống tự nhắn tin (bắt buộc chặn ở Backend):**
   - Không cho `USER` nhắn với chính `USER` đó (`senderUserId == targetUserId`).
   - Không cho `STORE` nhắn với chính `STORE` đó (`senderStoreId == targetStoreId`).
   - Không cho `SELLER` dùng `USER` identity nhắn với chính Store do tài khoản đó sở hữu (`targetStore.user.id == senderUserId`).
   - Không cho phép tạo hội thoại tự nhắn với chính mình dưới bất kỳ hình thức nào.

### 4.4. Quyền của ADMIN & Đồng bộ Avatar/Logo

- **`ADMIN`** được quyền truy cập và sử dụng hệ thống Tin nhắn với `USER` identity.
- Tên hiển thị và avatar/logo trong lịch sử chat luôn đọc live từ `users` (`USER` identity) và `stores` (`STORE` identity).

---

## 5. Proposed Database Design (MSG-02 Scope + Tương thích tương lai)

> **Lưu ý:** Mục 5.1 và 5.2 là thiết kế cho **MSG-02**. Các cột/bảng của MSG-03/MSG-04 chỉ mang tính định hướng tham chiếu, chưa triển khai trong MSG-02.

### 5.1. Thiết kế bảng `conversation_participants` (Mới — MSG-02)

```sql
CREATE TABLE conversation_participants (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  conversation_id BIGINT NOT NULL,
  participant_slot TINYINT NOT NULL,
  identity_type VARCHAR(20) NOT NULL,
  user_id BIGINT NOT NULL,
  store_id BIGINT NULL,
  participant_key VARCHAR(64) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_conv_participant_slot (conversation_id, participant_slot),
  UNIQUE KEY uk_conv_participant_key (conversation_id, participant_key),
  KEY idx_conv_participants_user (user_id, conversation_id),
  KEY idx_conv_participants_store (store_id, conversation_id),
  CONSTRAINT fk_conv_participants_conv FOREIGN KEY (conversation_id) REFERENCES conversations(id),
  CONSTRAINT fk_conv_participants_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_conv_participants_store FOREIGN KEY (store_id) REFERENCES stores(id),
  CONSTRAINT chk_conv_participant_slot CHECK (participant_slot IN (1, 2)),
  CONSTRAINT chk_conv_participant_identity_store CHECK (
    (identity_type = 'USER' AND store_id IS NULL)
    OR (identity_type = 'STORE' AND store_id IS NOT NULL)
  )
) ENGINE=InnoDB;
```

**Giải thích thiết kế & xử lý bẫy kỹ thuật MySQL/MariaDB:**
1. **Chống lỗi `UNIQUE` có cột `NULL` trên MySQL/MariaDB:** Trong MySQL/MariaDB, `UNIQUE(conversation_id, identity_type, user_id, store_id)` vẫn cho phép chèn trùng 2 dòng có `store_id = NULL` vì `NULL != NULL`. Do đó, sử dụng cột **`participant_key VARCHAR(64) NOT NULL`** (giá trị chuẩn hóa `'USER:' + user_id` hoặc `'STORE:' + store_id`) kết hợp `UNIQUE KEY uk_conv_participant_key (conversation_id, participant_key)` để đảm bảo mỗi danh tính chỉ xuất hiện tối đa 1 lần trong một hội thoại.
2. **Đảm bảo một conversation luôn có chính xác 2 participant identity:**
   - **Giới hạn của DB constraint:** `UNIQUE KEY uk_conv_participant_slot (conversation_id, participant_slot)` kết hợp `CHECK (participant_slot IN (1, 2))` chỉ đảm bảo **tối đa 2** participants cho mỗi conversation, **không tự động đảm bảo** conversation luôn có **đủ chính xác 2** participants (ví dụ 0 hoặc 1 participant vẫn không vi phạm `UNIQUE`). Ngoài ra, tùy phiên bản MySQL (< 8.0.16) hoặc MariaDB mục tiêu, ràng buộc `CHECK` có thể không được enforce ở tầng storage engine.
   - **Cơ chế đảm bảo ở Application Layer:** Mỗi conversation mới **bắt buộc** được tạo cùng **chính xác 2 bản ghi `conversation_participants`** (`participant_slot = 1` và `participant_slot = 2`) trong **cùng một database transaction** (validate đủ 2 danh tính hợp lệ và khác nhau trước khi ghi; nếu tạo hoặc chèn bất kỳ participant nào thất bại thì toàn bộ transaction phải rollback, tuyệt đối không để lại conversation thiếu participant).
   - **Cơ chế đảm bảo ở Migration & Authorization:** Migration backfill phải kiểm tra mọi conversation có đúng 2 participants hợp lệ (Mục 10.4), và mọi bước kiểm tra quyền truy cập conversation đều đọc từ `conversation_participants` (không dựa vào `conversations.customer_id` hoặc `conversations.store_id`).
3. **Cách lưu `user_id` và `store_id` cho từng identity:**
   - Khi `identity_type = 'USER'`: `user_id = <userId>`, `store_id = NULL`, `participant_key = 'USER:<userId>'`.
   - Khi `identity_type = 'STORE'`: `user_id = <stores.user_id>` (chủ sở hữu Store), `store_id = <storeId>`, `participant_key = 'STORE:<storeId>'`.
   - Việc luôn lưu `user_id` cho cả `STORE` participant giúp truy vấn mọi hội thoại của một tài khoản (cả tư cách Cá nhân lẫn Cửa hàng) qua một index duy nhất `idx_conv_participants_user (user_id, conversation_id)`.

### 5.2. Mở rộng bảng `conversations` và `messages` (MSG-02)

1. **Bảng `conversations`:**
   - Thêm cột `participant_pair_key VARCHAR(128) NOT NULL` (được thêm `NULL` trước, backfill xong mới `MODIFY ... NOT NULL`) với `UNIQUE KEY uk_conversations_pair_key (participant_pair_key)`.
   - **Quy tắc sinh `participant_pair_key`:** Sắp xếp 2 `participant_key` theo thứ tự từ điển:
     - `pairKey = min(keyA, keyB) + "|" + max(keyA, keyB)`
     - Ví dụ: `"STORE:12|USER:45"`, `"USER:10|USER:45"`, `"STORE:3|STORE:12"`.
   - **Tương thích ngược với `customer_id` và `store_id` hiện tại:**
     - **Không xóa** cột `customer_id`, `store_id` hay các FK `fk_conversations_customer`, `fk_conversations_store` để bảo toàn dữ liệu và tránh gãy bất kỳ truy vấn/báo cáo nào.
     - Chuyển `customer_id` và `store_id` sang **`NULL`**.
     - Với hội thoại mới dạng `USER ↔ STORE`: vẫn có thể điền `customer_id` và `store_id` (hoặc để `NULL`), nhưng `participant_pair_key` là khóa duy nhất chính thức. Với `USER ↔ USER` (`store_id = NULL`) và `STORE ↔ STORE` (`customer_id = NULL`), `uk_conversation_customer_store(customer_id, store_id)` trên MySQL/MariaDB không gây xung đột vì có một cột `NULL`.

2. **Bảng `messages`:**
   - Thêm `sender_identity_type VARCHAR(20) NULL` trong bước additive migration, chỉ đặt `NOT NULL` **sau khi** backfill và validation hoàn tất (`'USER'` | `'STORE'` | `'SYSTEM'`). **Không** đặt `DEFAULT 'USER'` để tránh gán sai danh tính cho dữ liệu lịch sử hoặc tin `SYSTEM`.
   - Thêm `sender_store_id BIGINT NULL` (`FK -> stores(id)`).
   - Quy ước giá trị:
     - `sender_identity_type = 'USER'`: `sender_id = currentUserId`, `sender_store_id = NULL`.
     - `sender_identity_type = 'STORE'`: `sender_id = currentUserId` (người thao tác gửi), `sender_store_id = participant.store_id` (Store mà người đó đang đại diện).
     - `sender_identity_type = 'SYSTEM'` (khi `message_type = 'SYSTEM'`): `sender_store_id = NULL` (lưu ý giới hạn schema hiện tại ở `V1__init_schema.sql#L344,L351`: `messages.sender_id` đang là `BIGINT NOT NULL` có `FK -> users(id)` nên vẫn phải gắn với một `users.id` hợp lệ).

3. **Truy vấn hội thoại của tài khoản sở hữu nhiều identity (0 N+1):**
   - Bước 1: Phân trang `conversation_id` từ `conversation_participants cp` với `cp.user_id = :currentUserId` (và nếu `cp.identity_type = 'STORE'`, đảm bảo `store.deleted_at IS NULL`) sắp xếp theo `conversation.updatedAt DESC, conversation.id DESC`.
   - Bước 2: Batch load `Conversation`, toàn bộ `conversation_participants` (kèm `user`, `store`) theo `conversationId IN (:ids)`, và `findLatestByConversationIdIn(:ids)`.

### 5.3. Định hướng mở rộng cho MSG-03 & MSG-04 (Future Scope — Chưa triển khai trong MSG-02)

- **MSG-03 (Media):** Bổ sung `MediaPurpose.CHAT_MEDIA`, `MediaEntityType.MESSAGE`, `MessageType.VIDEO`, cho phép `messages.content NULL`.
- **MSG-04 (Xóa/Thu hồi):** Bổ sung `messages.recalled_at`, `messages.recalled_by_user_id` và bảng `message_user_deletions`.

---

## 6. Proposed API Design (MSG-02)

Giữ prefix `/api/v1/conversations` và chuẩn `ApiResponse<T>`.

### 6.1. `POST /api/v1/conversations` — Mở hoặc tạo hội thoại

- **Authorization:** `CUSTOMER`, `SELLER`, `ADMIN` (mở rộng từ `CUSTOMER` hiện tại ở `SecurityConfig.java#L95`).
- **Request Body (hỗ trợ cả contract cũ và mới):**
  ```json
  // Contract mới (MSG-02)
  {
    "senderIdentityType": "USER | STORE",
    "targetIdentityType": "USER | STORE",
    "targetId": 123
  }

  // Contract cũ (Backward compatible)
  {
    "storeId": 123
  }
  ```
- **Quy tắc xử lý & Validation:**
  - Nếu client chỉ gửi `storeId` (không có `targetIdentityType`/`targetId`), Backend chuẩn hóa thành: `senderIdentityType = USER`, `targetIdentityType = STORE`, `targetId = storeId`.
  - Nếu gửi contract mới: `senderIdentityType`, `targetIdentityType`, `targetId` bắt buộc không null (`400 BAD_REQUEST` nếu thiếu hoặc trộn lẫn không hợp lệ).
  - Nếu `senderIdentityType == STORE`:
    - Chỉ hợp lệ khi user hiện tại có role `SELLER` và sở hữu Store `ACTIVE` (`deletedAt == null`). Ngược lại trả `403 STORE_IDENTITY_FORBIDDEN` hoặc `404 STORE_NOT_FOUND`.
    - **Tuyệt đối không nhận `senderUserId` hay `senderStoreId` từ client** — luôn lấy từ `CustomUserDetails` và Store thuộc `currentUserId`.
  - Kiểm tra đối tượng đích (`targetIdentityType`, `targetId`):
    - `USER`: User phải tồn tại, `status = ACTIVE`, `deletedAt == null` (`404 USER_NOT_FOUND`).
    - `STORE`: Store phải tồn tại, `status = ACTIVE`, `deletedAt == null` (`404 STORE_NOT_FOUND`).
  - Kiểm tra chống tự nhắn tin (`409 CONFLICT`):
    - `USER` ↔ chính `USER` đó → `CANNOT_CHAT_SELF`.
    - `STORE` ↔ chính `STORE` đó → `CANNOT_CHAT_SELF`.
    - `USER` (Seller) ↔ `STORE` do chính Seller đó sở hữu → `CANNOT_CHAT_OWN_STORE`.
  - Chống race condition khi tạo đồng thời: dùng `REQUIRES_NEW` + bắt `DataIntegrityViolationException` theo `uk_conversations_pair_key` (tương tự cơ chế hiện tại ở `ChatService.java#L96-L118`) để trả về `200 OK` với hội thoại đã tồn tại.

### 6.2. `GET /api/v1/conversations` — Danh sách hội thoại

- **Authorization:** `CUSTOMER`, `SELLER`, `ADMIN`.
- **Response (`ConversationResponse`):**
  ```json
  {
    "id": 10,
    "status": "OPEN",
    "myParticipant": {
      "identityType": "STORE",
      "userId": 5,
      "storeId": 2,
      "displayName": "SmartShop Flagship",
      "avatarUrl": "https://..."
    },
    "counterparty": {
      "identityType": "USER",
      "userId": 18,
      "storeId": null,
      "displayName": "Nguyễn Văn A",
      "avatarUrl": "https://..."
    },
    "lastMessageContent": "Xin chào",
    "lastMessageAt": "2026-12-03T15:00:00",
    "createdAt": "...",
    "updatedAt": "...",
    "customerId": 18,
    "customerName": "Nguyễn Văn A",
    "customerAvatarUrl": "https://...",
    "storeId": 2,
    "storeName": "SmartShop Flagship",
    "storeLogoUrl": "https://..."
  }
  ```
- **Tương thích ngược:** Các trường legacy (`customerId`, `customerName`, `customerAvatarUrl`, `storeId`, `storeName`, `storeLogoUrl`) được giữ lại khi hội thoại là cặp `USER ↔ STORE` (hoặc trả `null` nếu là `USER ↔ USER` / `STORE ↔ STORE`).

### 6.3. `GET /api/v1/conversations/targets` — Tìm kiếm đối tượng để bắt đầu chat

- **Authorization:** `CUSTOMER`, `SELLER`, `ADMIN`.
- **Query Params:** `keyword` (optional, trim), `type` (`ALL` | `USER` | `STORE`, default `ALL`), `senderIdentityType` (`USER` | `STORE`, default `USER` — dùng để loại trừ chính mình và Store của mình khi cần), `page` (default `0`), `size` (default `10`, max `30`).
- **Response Item (`ChatTargetResponse`):**
  - Chỉ trả về: `identityType` (`USER` | `STORE`), `targetId` (`userId` hoặc `storeId`), `displayName` (`fullName` hoặc `storeName`), `avatarUrl` (`avatarUrl` hoặc `logoUrl`), `badgeLabel` (`Thành viên` | `Cửa hàng` | `Quản trị viên`).
  - **Bảo mật dữ liệu:** Tuyệt đối **không** trả về `email`, `phone`, `passwordHash` hoặc thông tin cá nhân nhạy cảm khác.
  - Chỉ trả về User `ACTIVE` (`deletedAt IS NULL`) và Store `ACTIVE` (`deletedAt IS NULL`).

### 6.4. `GET /api/v1/conversations/{id}/messages` & `POST /api/v1/conversations/{id}/messages`

- **Authorization:** `CUSTOMER`, `SELLER`, `ADMIN` — kiểm tra `conversation_participants` có bản ghi thuộc `currentUserId` (nếu là `STORE` participant, kiểm tra `store.deletedAt == null`). Nếu không → `403 ACCESS_DENIED`.
- **Xác định danh tính người gửi khi `POST`:** Vì mỗi hội thoại gắn cố định đúng 2 participant (và không cho tự chat), `currentUserId` chỉ khớp tối đa **1** participant trong hội thoại đó → Backend tự xác định `senderIdentityType` và `senderStoreId` từ participant tương ứng trong DB (client không cần và không được tự truyền `senderIdentityType` giả mạo khi gửi tin).
- **`MessageResponse`:** Bổ sung `senderIdentityType`, `senderStoreId`, `senderDisplayName`, `senderAvatarUrl` (lấy live từ `Store` nếu `STORE`, từ `User` nếu `USER`), giữ nguyên các trường cũ (`id`, `conversationId`, `senderId`, `senderName`, `senderAvatarUrl`, `content`, `messageType`, `createdAt`).

---

## 7. Frontend Architecture (MSG-02)

1. **Routing & Navigation:**
   - [AppRouter.jsx](file:///c:/Projects/SmartShop/frontend/src/routes/AppRouter.jsx#L66-L70): mở route `/messages` cho `allowedRoles={['CUSTOMER', 'SELLER', 'ADMIN']}`.
   - [navigationConfig.js](file:///c:/Projects/SmartShop/frontend/src/components/layout/navigationConfig.js): hiển thị mục `Tin nhắn` cho `ADMIN` ở cả Desktop primary bar và Mobile drawer (`LIÊN LẠC`).
2. **Bắt đầu hội thoại mới & Chọn danh tính cho Seller:**
   - Thêm nút **"Tin nhắn mới"** trong `ConversationList.jsx` mở `NewConversationDialog`:
     - Nếu người dùng là `SELLER` có Store `ACTIVE` (lấy từ `storeApi.getMyStore()` hoặc trạng thái store), hiển thị bộ chọn danh tính gửi: **Cá nhân (`USER`)** hoặc **Cửa hàng (`STORE`)**.
     - Ô tìm kiếm gọi `GET /api/v1/conversations/targets` (debounce) hiển thị kết quả phân biệt rõ badge `Cửa hàng` / `Cá nhân` / `Quản trị viên`.
     - Chọn đối tượng → gọi `POST /api/v1/conversations` với `{ senderIdentityType, targetIdentityType, targetId }` và điều hướng tới `/messages?conversationId=...`.
3. **Hiển thị danh sách hội thoại & Header (`ConversationList.jsx`, `ChatThread.jsx`):**
   - Ưu tiên đọc `conv.counterparty` và `conv.myParticipant` từ API mới; fallback về `isCustomerSide` nếu gặp dữ liệu legacy.
   - Hiển thị badge danh tính rõ ràng:
     - Trên mỗi item của `ConversationList`: badge danh tính của đối phương (`Shop` / `Cá nhân`) và (nếu user hiện tại là Seller có cả hội thoại cá nhân lẫn Shop) badge nhỏ thể hiện **"Với tư cách: Shop"** hoặc **"Với tư cách: Cá nhân"** để tránh nhầm lẫn.
     - Trên header của `ChatThread`: hiển thị avatar/logo + tên `counterparty`, badge `Shop` / `Cá nhân`, link tới `/stores/{storeId}` nếu đối phương là `STORE`, và dòng phụ ghi rõ bạn đang nhắn bằng danh tính nào.
   - Giữ nguyên trải nghiệm `Chat với Shop` từ `ProductDetailPage.jsx` và `StoreDetailPage.jsx` (`storeId` legacy contract vẫn hoạt động bình thường).

---

## 8. Media Lifecycle (MSG-03 & MSG-04 — Future Scope)

> **Lưu ý:** Không triển khai trong MSG-02. Giữ nguyên thiết kế định hướng:
- Upload `CHAT_MEDIA` (`PENDING_ATTACH`, TTL 24h) → `attachMedia` vào `MediaEntityType.MESSAGE` khi gửi tin.
- Xóa phía mình: không detach `MediaLink`.
- Thu hồi với mọi người: detach `MediaLink` → `MediaDeleteOutbox` dọn file trên R2 nếu không còn tham chiếu.

---

## 9. Security & Authorization (MSG-02)

1. **Chống giả danh Store:** Khi tạo hội thoại với `senderIdentityType = STORE`, Backend lấy Store từ `storeRepository.findByUserId(currentUserId)`, kiểm tra `status == ACTIVE && deletedAt == null`. Không nhận `storeId` người gửi từ client.
2. **Chống IDOR:** Mọi thao tác đọc/gửi tin nhắn trên `/api/v1/conversations/{id}/**` **bắt buộc** kiểm tra membership dựa trên bảng `conversation_participants` (`user_id == currentUserId` và nếu `identity_type == 'STORE'` thì `store.deletedAt == null`), **không** dựa vào các trường legacy `conversations.customer_id` hoặc `conversations.store_id`.
3. **Chống lộ PII:** `GET /api/v1/conversations/targets` và `ConversationResponse` không bao giờ trả về `email`, `phone` hay `passwordHash`.
4. **Chống tự nhắn tin:** Enforce ở tầng Service (`CANNOT_CHAT_SELF`, `CANNOT_CHAT_OWN_STORE`) trước khi ghi DB.

---

## 10. Migration Strategy (MSG-02 — Safe Production Rollout)

### 10.1. Preflight Audit & Ghi nhận Baseline trước khi Migration (Bắt buộc)

Trước khi thực hiện bất kỳ thay đổi DDL nào, DBA/kỹ thuật viên vận hành **bắt buộc** chạy các truy vấn dưới đây trên dữ liệu hiện có (`conversations`, `messages`, `stores`, `users`) và lưu kết quả làm **Migration Preflight Baseline Report** (lưu dưới dạng log/artifact vận hành ngoài Database — **không** tạo thêm bảng hay cột mới trong DB chỉ để lưu baseline).

> **Nguyên tắc JOIN:** Luôn dùng **`LEFT JOIN`** thay vì `INNER JOIN` để không bỏ sót các bản ghi thiếu liên kết hoặc bất thường dữ liệu (ngay cả khi schema có Foreign Key).

```sql
-- 1. Baseline tổng số conversations & kiểm tra tính nhất quán legacy của conversations
SELECT
  COUNT(*) AS total_conversations,
  SUM(CASE WHEN cu.id IS NULL OR s.id IS NULL OR su.id IS NULL THEN 1 ELSE 0 END) AS broken_link_conversations,
  SUM(CASE WHEN cu.id IS NOT NULL AND s.id IS NOT NULL AND su.id IS NOT NULL AND c.customer_id = s.user_id THEN 1 ELSE 0 END) AS self_chat_conversations
FROM conversations c
LEFT JOIN users cu ON cu.id = c.customer_id
LEFT JOIN stores s ON s.id = c.store_id
LEFT JOIN users su ON su.id = s.user_id;

-- 2. Baseline messages theo message_type
SELECT
  m.message_type,
  COUNT(*) AS message_count
FROM messages m
GROUP BY m.message_type;

-- 3. Baseline & phân loại messages theo 6 nhóm loại trừ lẫn nhau (tổng 6 nhóm = COUNT(*))
SELECT
  COUNT(*) AS total_messages,
  SUM(CASE
        WHEN c.id IS NULL OR s.id IS NULL OR cu.id IS NULL OR su.id IS NULL OR u.id IS NULL THEN 1
        ELSE 0
      END) AS missing_link_messages,
  SUM(CASE
        WHEN c.id IS NOT NULL AND s.id IS NOT NULL AND cu.id IS NOT NULL AND su.id IS NOT NULL AND u.id IS NOT NULL
         AND m.message_type = 'SYSTEM' THEN 1
        ELSE 0
      END) AS system_messages,
  SUM(CASE
        WHEN c.id IS NOT NULL AND s.id IS NOT NULL AND cu.id IS NOT NULL AND su.id IS NOT NULL AND u.id IS NOT NULL
         AND m.message_type <> 'SYSTEM'
         AND c.customer_id = s.user_id THEN 1
        ELSE 0
      END) AS ambiguous_self_chat_messages,
  SUM(CASE
        WHEN c.id IS NOT NULL AND s.id IS NOT NULL AND cu.id IS NOT NULL AND su.id IS NOT NULL AND u.id IS NOT NULL
         AND m.message_type <> 'SYSTEM'
         AND c.customer_id <> s.user_id
         AND m.sender_id = c.customer_id THEN 1
        ELSE 0
      END) AS customer_user_messages,
  SUM(CASE
        WHEN c.id IS NOT NULL AND s.id IS NOT NULL AND cu.id IS NOT NULL AND su.id IS NOT NULL AND u.id IS NOT NULL
         AND m.message_type <> 'SYSTEM'
         AND c.customer_id <> s.user_id
         AND m.sender_id = s.user_id THEN 1
        ELSE 0
      END) AS seller_store_messages,
  SUM(CASE
        WHEN c.id IS NOT NULL AND s.id IS NOT NULL AND cu.id IS NOT NULL AND su.id IS NOT NULL AND u.id IS NOT NULL
         AND m.message_type <> 'SYSTEM'
         AND c.customer_id <> s.user_id
         AND m.sender_id NOT IN (c.customer_id, s.user_id) THEN 1
        ELSE 0
      END) AS invalid_sender_messages
FROM messages m
LEFT JOIN conversations c ON c.id = m.conversation_id
LEFT JOIN stores s ON s.id = c.store_id
LEFT JOIN users u ON u.id = m.sender_id
LEFT JOIN users cu ON cu.id = c.customer_id
LEFT JOIN users su ON su.id = s.user_id;

-- 4. Liệt kê chi tiết các conversations bất thường
SELECT
  c.id AS conversation_id,
  c.customer_id,
  c.store_id,
  s.user_id AS store_owner_user_id,
  CASE
    WHEN cu.id IS NULL THEN 'MISSING_CUSTOMER_USER'
    WHEN s.id IS NULL THEN 'MISSING_STORE'
    WHEN su.id IS NULL THEN 'MISSING_STORE_OWNER_USER'
    WHEN c.customer_id = s.user_id THEN 'SELF_CHAT_CONVERSATION'
    ELSE 'OK'
  END AS anomaly_reason
FROM conversations c
LEFT JOIN users cu ON cu.id = c.customer_id
LEFT JOIN stores s ON s.id = c.store_id
LEFT JOIN users su ON su.id = s.user_id
WHERE cu.id IS NULL
   OR s.id IS NULL
   OR su.id IS NULL
   OR c.customer_id = s.user_id;

-- 5. Liệt kê chi tiết các messages bất thường hoặc unresolved/ambiguous
SELECT
  m.id AS message_id,
  m.conversation_id,
  m.sender_id,
  m.message_type,
  c.customer_id,
  c.store_id,
  s.user_id AS store_owner_user_id,
  CASE
    WHEN c.id IS NULL THEN 'MISSING_CONVERSATION'
    WHEN s.id IS NULL THEN 'MISSING_STORE'
    WHEN cu.id IS NULL THEN 'MISSING_CUSTOMER_USER'
    WHEN su.id IS NULL THEN 'MISSING_STORE_OWNER_USER'
    WHEN u.id IS NULL THEN 'MISSING_SENDER_USER'
    WHEN c.customer_id = s.user_id THEN 'AMBIGUOUS_SELF_CHAT'
    ELSE 'INVALID_SENDER_NOT_IN_CONVERSATION'
  END AS anomaly_reason,
  m.created_at
FROM messages m
LEFT JOIN conversations c ON c.id = m.conversation_id
LEFT JOIN stores s ON s.id = c.store_id
LEFT JOIN users u ON u.id = m.sender_id
LEFT JOIN users cu ON cu.id = c.customer_id
LEFT JOIN users su ON su.id = s.user_id
WHERE c.id IS NULL
   OR s.id IS NULL
   OR cu.id IS NULL
   OR su.id IS NULL
   OR u.id IS NULL
   OR (m.message_type <> 'SYSTEM' AND c.customer_id = s.user_id)
   OR (m.message_type <> 'SYSTEM' AND m.sender_id NOT IN (c.customer_id, s.user_id));
```

### 10.2. Quy tắc xử lý dữ liệu bất thường & `SYSTEM` messages

- **Không tự động gán `'USER'` cho sender không xác định:** Tuyệt đối không dùng `DEFAULT 'USER'` để fallback, không tự suy đoán danh tính từ dữ liệu không đủ căn cứ, và không âm thầm bỏ qua bản ghi bất thường.
- **Cơ chế Fail-Fast:** Nếu bước Preflight Audit phát hiện bất kỳ nhóm bất thường nào `> 0` (`broken_link_conversations`, `self_chat_conversations`, `missing_link_messages`, `ambiguous_self_chat_messages`, hoặc `invalid_sender_messages`), quá trình migration **phải dừng ngay lập tức** trước khi thực hiện các thay đổi không thể đảo ngược. Phải báo cáo rõ số lượng và danh sách `message_id` / `conversation_id` để chủ dự án quyết định phương án xử lý thủ công trước khi áp dụng migration chính thức (không tự ý tạo bảng exception mới khi chưa được phê duyệt).
- **Xử lý `SYSTEM` messages (`message_type = 'SYSTEM'`):** Biểu diễn riêng với `sender_identity_type = 'SYSTEM'` và `sender_store_id = NULL`, **không** gán là `'USER'` hoặc `'STORE'`. *(Giới hạn schema hiện tại: `messages.sender_id` đang là `BIGINT NOT NULL` có `FK -> users(id)`, nên bản ghi `SYSTEM` vẫn giữ `sender_id` hiện có).*

### 10.3. Thứ tự thực hiện Migration (khi đã pass Preflight Audit & được phê duyệt)

1. **Bước 1 — Additive Schema Changes:**
   - Tạo bảng `conversation_participants` (có `uk_conv_participant_slot`, `uk_conv_participant_key`, `idx_conv_participants_user`, `idx_conv_participants_store`, `chk_conv_participant_slot`, `chk_conv_participant_identity_store`).
   - Thêm cột `participant_pair_key VARCHAR(128) NULL` vào `conversations`.
   - Cho phép `conversations.customer_id` và `conversations.store_id` `NULL` (`MODIFY COLUMN`).
   - Thêm `sender_identity_type VARCHAR(20) NULL` (chưa có `DEFAULT`, chưa `NOT NULL`) và `sender_store_id BIGINT NULL` vào `messages` (kèm `CONSTRAINT fk_messages_sender_store FOREIGN KEY (sender_store_id) REFERENCES stores(id)`).
2. **Bước 2 — Backfill dữ liệu hiện có:**
   - Backfill `conversation_participants` từ `conversations c JOIN stores s ON s.id = c.store_id` (không lọc `s.deleted_at IS NULL` để không làm mất participant lịch sử):
     - Slot 1 (`USER`): `(c.id, 1, 'USER', c.customer_id, NULL, CONCAT('USER:', c.customer_id), c.created_at)`.
     - Slot 2 (`STORE`): `(c.id, 2, 'STORE', s.user_id, c.store_id, CONCAT('STORE:', c.store_id), c.created_at)`.
   - Backfill `conversations.participant_pair_key`:
     ```sql
     UPDATE conversations
     SET participant_pair_key = CONCAT(
       LEAST(CONCAT('USER:', customer_id), CONCAT('STORE:', store_id)),
       '|',
       GREATEST(CONCAT('USER:', customer_id), CONCAT('STORE:', store_id))
     )
     WHERE participant_pair_key IS NULL;
     ```
   - Backfill `messages.sender_identity_type` & `messages.sender_store_id` (chỉ cập nhật theo điều kiện khớp tường minh, không fallback):
     ```sql
     -- 1. Tin nhắn SYSTEM
     UPDATE messages
     SET sender_identity_type = 'SYSTEM',
         sender_store_id = NULL
     WHERE message_type = 'SYSTEM';

     -- 2. Tin nhắn của Customer (USER identity)
     UPDATE messages m
     JOIN conversations c ON c.id = m.conversation_id
     JOIN stores s ON s.id = c.store_id
     SET m.sender_identity_type = 'USER',
         m.sender_store_id = NULL
     WHERE m.message_type <> 'SYSTEM'
       AND c.customer_id <> s.user_id
       AND m.sender_id = c.customer_id;

     -- 3. Tin nhắn của Seller đại diện Store (STORE identity)
     UPDATE messages m
     JOIN conversations c ON c.id = m.conversation_id
     JOIN stores s ON s.id = c.store_id
     SET m.sender_identity_type = 'STORE',
         m.sender_store_id = c.store_id
     WHERE m.message_type <> 'SYSTEM'
       AND c.customer_id <> s.user_id
       AND m.sender_id = s.user_id;
     ```

### 10.4. Post-Migration Validation & Đối chiếu Baseline (Bắt buộc trước khi khóa Constraint)

Chạy toàn bộ các truy vấn dưới đây sau Bước 2. **Điều kiện nghiệm thu bắt buộc: tất cả truy vấn validation (`A1`, `A2`, `B1`, `B2`, `C`, `D`) phải không còn bất kỳ lỗi nào (`B1 = 0`, `C = 0`, và `A1`, `A2`, `B2`, `D` trả về `0` dòng) và các chỉ số đối chiếu (`E`) phải khớp 100% với Baseline Report trước khi thực hiện Bước 4 (khóa `NOT NULL` và `UNIQUE` constraint).**

```sql
-- A1. Kiểm tra mỗi conversation có đúng 2 participants với slot = {1, 2} và 2 identity phân biệt (kỳ vọng 0 dòng)
SELECT
  c.id AS conversation_id,
  COUNT(cp.id) AS total_participants,
  SUM(CASE WHEN cp.participant_slot = 1 THEN 1 ELSE 0 END) AS slot_1_count,
  SUM(CASE WHEN cp.participant_slot = 2 THEN 1 ELSE 0 END) AS slot_2_count,
  COUNT(DISTINCT cp.participant_key) AS distinct_identity_keys,
  COUNT(DISTINCT CASE
    WHEN cp.identity_type = 'USER' THEN CONCAT('USER:', cp.user_id)
    WHEN cp.identity_type = 'STORE' THEN CONCAT('STORE:', cp.store_id)
    ELSE CONCAT('INVALID:', cp.id)
  END) AS distinct_computed_identities
FROM conversations c
LEFT JOIN conversation_participants cp ON cp.conversation_id = c.id
GROUP BY c.id
HAVING COUNT(cp.id) <> 2
    OR SUM(CASE WHEN cp.participant_slot = 1 THEN 1 ELSE 0 END) <> 1
    OR SUM(CASE WHEN cp.participant_slot = 2 THEN 1 ELSE 0 END) <> 1
    OR COUNT(DISTINCT cp.participant_key) <> 2
    OR COUNT(DISTINCT CASE
         WHEN cp.identity_type = 'USER' THEN CONCAT('USER:', cp.user_id)
         WHEN cp.identity_type = 'STORE' THEN CONCAT('STORE:', cp.store_id)
         ELSE CONCAT('INVALID:', cp.id)
       END) <> 2;

-- A2. Liệt kê chi tiết participant vi phạm cấu trúc, sai chủ sở hữu Store hoặc trùng identity (kỳ vọng 0 dòng)
SELECT
  cp.conversation_id,
  cp.id AS participant_id,
  cp.participant_slot,
  cp.identity_type,
  cp.user_id,
  cp.store_id,
  CASE
    WHEN cp.participant_slot IS NULL OR cp.participant_slot NOT IN (1, 2)
      THEN 'INVALID_PARTICIPANT_SLOT'
    WHEN cp.identity_type IS NULL OR cp.identity_type NOT IN ('USER', 'STORE')
      THEN 'INVALID_IDENTITY_TYPE'
    WHEN cp.identity_type = 'USER' AND cp.store_id IS NOT NULL
      THEN 'USER_PARTICIPANT_HAS_STORE_ID'
    WHEN cp.identity_type = 'USER' AND u.id IS NULL
      THEN 'USER_NOT_FOUND'
    WHEN cp.identity_type = 'USER' AND cp.participant_key <> CONCAT('USER:', cp.user_id)
      THEN 'INVALID_USER_PARTICIPANT_KEY'
    WHEN cp.identity_type = 'STORE' AND cp.store_id IS NULL
      THEN 'STORE_PARTICIPANT_MISSING_STORE_ID'
    WHEN cp.identity_type = 'STORE' AND s.id IS NULL
      THEN 'STORE_NOT_FOUND'
    WHEN cp.identity_type = 'STORE' AND cp.user_id <> s.user_id
      THEN 'STORE_OWNER_USER_MISMATCH'
    WHEN cp.identity_type = 'STORE' AND cp.participant_key <> CONCAT('STORE:', cp.store_id)
      THEN 'INVALID_STORE_PARTICIPANT_KEY'
    WHEN COALESCE(dup.identity_count, 0) > 1
      THEN 'DUPLICATE_IDENTITY_IN_CONVERSATION'
    ELSE 'UNKNOWN_PARTICIPANT_ERROR'
  END AS error_reason
FROM conversation_participants cp
LEFT JOIN users u ON u.id = cp.user_id
LEFT JOIN stores s ON s.id = cp.store_id
LEFT JOIN (
  SELECT
    conversation_id,
    identity_type,
    user_id,
    COALESCE(store_id, -1) AS norm_store_id,
    COUNT(*) AS identity_count
  FROM conversation_participants
  GROUP BY conversation_id, identity_type, user_id, COALESCE(store_id, -1)
) dup
  ON dup.conversation_id = cp.conversation_id
 AND dup.identity_type = cp.identity_type
 AND dup.user_id = cp.user_id
 AND dup.norm_store_id = COALESCE(cp.store_id, -1)
WHERE cp.participant_slot IS NULL
   OR cp.participant_slot NOT IN (1, 2)
   OR cp.identity_type IS NULL
   OR cp.identity_type NOT IN ('USER', 'STORE')
   OR (cp.identity_type = 'USER' AND (cp.store_id IS NOT NULL OR u.id IS NULL OR cp.participant_key <> CONCAT('USER:', cp.user_id)))
   OR (cp.identity_type = 'STORE' AND (cp.store_id IS NULL OR s.id IS NULL OR cp.user_id <> s.user_id OR cp.participant_key <> CONCAT('STORE:', cp.store_id)))
   OR COALESCE(dup.identity_count, 0) > 1;

-- B1. Kiểm tra participant_pair_key NULL (kỳ vọng null_pair_keys = 0)
SELECT COUNT(*) AS null_pair_keys
FROM conversations
WHERE participant_pair_key IS NULL;

-- B2. Kiểm tra participant_pair_key bị trùng (kỳ vọng trả về 0 dòng trước khi enforce UNIQUE)
SELECT
  participant_pair_key,
  COUNT(*) AS duplicate_count,
  GROUP_CONCAT(id ORDER BY id SEPARATOR ',') AS conversation_ids
FROM conversations
WHERE participant_pair_key IS NOT NULL
GROUP BY participant_pair_key
HAVING COUNT(*) > 1;

-- C. Thống kê số lượng từng nhóm lỗi sender identity (kỳ vọng tất cả = 0)
SELECT
  SUM(CASE WHEN m.sender_identity_type IS NULL OR m.sender_identity_type NOT IN ('USER', 'STORE', 'SYSTEM') THEN 1 ELSE 0 END) AS unclassified_messages,
  SUM(CASE WHEN (m.message_type = 'SYSTEM' AND (m.sender_identity_type <> 'SYSTEM' OR m.sender_store_id IS NOT NULL))
             OR (m.sender_identity_type = 'SYSTEM' AND (m.message_type <> 'SYSTEM' OR m.sender_store_id IS NOT NULL))
           THEN 1 ELSE 0 END) AS system_inconsistent_messages,
  SUM(CASE WHEN m.sender_identity_type = 'USER' AND m.message_type <> 'SYSTEM'
            AND (m.sender_store_id IS NOT NULL OR COALESCE(cp_match.match_count, 0) <> 1)
           THEN 1 ELSE 0 END) AS invalid_user_messages,
  SUM(CASE WHEN m.sender_identity_type = 'STORE' AND m.message_type <> 'SYSTEM'
            AND (m.sender_store_id IS NULL OR COALESCE(cp_match.match_count, 0) <> 1)
           THEN 1 ELSE 0 END) AS invalid_store_messages
FROM messages m
LEFT JOIN (
  SELECT
    m2.id AS message_id,
    COUNT(cp.id) AS match_count
  FROM messages m2
  JOIN conversation_participants cp
    ON cp.conversation_id = m2.conversation_id
   AND cp.identity_type = m2.sender_identity_type
   AND cp.user_id = m2.sender_id
   AND (
     (m2.sender_identity_type = 'USER' AND cp.store_id IS NULL)
     OR (m2.sender_identity_type = 'STORE' AND cp.store_id = m2.sender_store_id)
   )
  GROUP BY m2.id
) cp_match ON cp_match.message_id = m.id;

-- D. Liệt kê chi tiết các message lỗi quan hệ sender identity / participant (kỳ vọng 0 dòng)
SELECT
  m.id AS message_id,
  m.conversation_id,
  m.sender_id,
  m.message_type,
  m.sender_identity_type,
  m.sender_store_id,
  CASE
    WHEN m.sender_identity_type IS NULL OR m.sender_identity_type NOT IN ('USER', 'STORE', 'SYSTEM')
      THEN 'UNCLASSIFIED_SENDER_IDENTITY'
    WHEN (m.message_type = 'SYSTEM' AND (m.sender_identity_type <> 'SYSTEM' OR m.sender_store_id IS NOT NULL))
      OR (m.sender_identity_type = 'SYSTEM' AND (m.message_type <> 'SYSTEM' OR m.sender_store_id IS NOT NULL))
      THEN 'INCONSISTENT_SYSTEM_MESSAGE'
    WHEN m.sender_identity_type = 'USER' AND m.sender_store_id IS NOT NULL
      THEN 'USER_MESSAGE_HAS_STORE_ID'
    WHEN m.sender_identity_type = 'STORE' AND m.sender_store_id IS NULL
      THEN 'STORE_MESSAGE_MISSING_STORE_ID'
    WHEN COALESCE(cp_match.match_count, 0) = 0
      THEN 'NO_MATCHING_PARTICIPANT_IN_CONVERSATION'
    WHEN cp_match.match_count > 1
      THEN 'MULTIPLE_MATCHING_PARTICIPANTS'
    ELSE 'UNKNOWN_ERROR'
  END AS error_reason
FROM messages m
LEFT JOIN (
  SELECT
    m2.id AS message_id,
    COUNT(cp.id) AS match_count
  FROM messages m2
  JOIN conversation_participants cp
    ON cp.conversation_id = m2.conversation_id
   AND cp.identity_type = m2.sender_identity_type
   AND cp.user_id = m2.sender_id
   AND (
     (m2.sender_identity_type = 'USER' AND cp.store_id IS NULL)
     OR (m2.sender_identity_type = 'STORE' AND cp.store_id = m2.sender_store_id)
   )
  GROUP BY m2.id
) cp_match ON cp_match.message_id = m.id
WHERE m.sender_identity_type IS NULL
   OR m.sender_identity_type NOT IN ('USER', 'STORE', 'SYSTEM')
   OR (m.message_type = 'SYSTEM' AND (m.sender_identity_type <> 'SYSTEM' OR m.sender_store_id IS NOT NULL))
   OR (m.sender_identity_type = 'SYSTEM' AND (m.message_type <> 'SYSTEM' OR m.sender_store_id IS NOT NULL))
   OR (m.sender_identity_type = 'USER' AND (m.sender_store_id IS NOT NULL OR COALESCE(cp_match.match_count, 0) <> 1))
   OR (m.sender_identity_type = 'STORE' AND (m.sender_store_id IS NULL OR COALESCE(cp_match.match_count, 0) <> 1));

-- E. Thống kê sau migration để đối chiếu với Baseline Report
SELECT COUNT(*) AS total_conversations_after FROM conversations;

SELECT message_type, COUNT(*) AS message_count_after
FROM messages
GROUP BY message_type;

SELECT
  COUNT(*) AS total_messages_after,
  SUM(CASE WHEN sender_identity_type = 'USER' THEN 1 ELSE 0 END) AS total_user_after,
  SUM(CASE WHEN sender_identity_type = 'STORE' THEN 1 ELSE 0 END) AS total_store_after,
  SUM(CASE WHEN sender_identity_type = 'SYSTEM' THEN 1 ELSE 0 END) AS total_system_after
FROM messages;
```

**Quy trình đối chiếu Baseline & Điều kiện nghiệm thu Migration:**
- Vì Baseline Report được lưu ngoài Database (không tạo bảng/cột baseline trong DB), không thực hiện phép so sánh tự động chỉ bằng một câu SQL đơn lẻ trong DB; kỹ thuật viên/script triển khai phải đối chiếu trực tiếp kết quả Truy vấn `E` với kết quả Baseline tại Mục `10.1`:
  1. `total_conversations_after == total_conversations` (Mục 10.1 #1).
  2. `total_messages_after == total_messages` (Mục 10.1 #3).
  3. Số lượng theo từng `message_type` (`TEXT`, `IMAGE`, `SYSTEM`) trước và sau phải khớp nhau 100%.
  4. `total_user_after == customer_user_messages`, `total_store_after == seller_store_messages`, `total_system_after == system_messages`.
- **Không được xem migration thành công** nếu có bất kỳ chênh lệch nào chưa giải thích được hoặc bất kỳ truy vấn `A1`, `A2`, `B1`, `B2`, `C`, `D` nào có lỗi (`B1 > 0`, `C > 0`, hoặc `A1`/`A2`/`B2`/`D` có dữ liệu trả về).

**Bước 4 — Enforce Constraints sau khi Post-Migration Validation & Đối chiếu Baseline đạt 100%:**
- `ALTER TABLE conversations MODIFY COLUMN participant_pair_key VARCHAR(128) NOT NULL;`
- `ALTER TABLE conversations ADD UNIQUE KEY uk_conversations_pair_key (participant_pair_key);`
- `ALTER TABLE messages MODIFY COLUMN sender_identity_type VARCHAR(20) NOT NULL;`

### 10.5. Giới hạn Rollback

- **Trước khi phát sinh hội thoại mới (`USER ↔ USER`, `STORE ↔ STORE`):** Có thể rollback code và giữ nguyên bảng/cột mở rộng hoặc hạ cấp nếu cần.
- **Sau khi đã phát sinh hội thoại mới (`customer_id IS NULL` hoặc `store_id IS NULL`):** **Không thể rollback tự động** về schema `NOT NULL` cũ mà không mất hoặc hỏng dữ liệu hội thoại mới. Cần backup DB trước khi chạy migration trên production.

---

## 11. Phased Implementation Roadmap

| Giai đoạn | Trạng thái | Mục tiêu | Phạm vi chính |
|---|---|---|---|
| **MSG-01** | **Completed / Accepted** | Sửa đồng bộ Avatar (Zero DB change) | `ConversationResponse.customerAvatarUrl`, `MessageResponse.senderAvatarUrl`, `ConversationAvatar`, `ParticipantAvatar`, invalidate cache chat. |
| **MSG-02** | **Approved Rules / Design Ready** | Hội thoại Participant Identity & Chat tự do | `conversation_participants`, `participant_pair_key`, `messages.sender_identity_type`, `ADMIN` chat, Seller chọn `USER`/`STORE`, `GET /conversations/targets`. |
| **MSG-03** | Proposal | Gửi Ảnh & Video qua Media/R2 | `MediaPurpose.CHAT_MEDIA`, `MediaEntityType.MESSAGE`, `MessageType.VIDEO`. |
| **MSG-04** | Proposal | Xóa phía mình & Thu hồi | `message_user_deletions`, `recalled_at`, detach MediaLink & Outbox. |
| **MSG-05** | Proposal | Realtime, Đã đọc & Cursor Pagination | `unreadCount`, `PUT /read`, cursor pagination, WebSocket/STOMP (nếu duyệt). |

---

## 12. Test Strategy & Acceptance Criteria (MSG-02)

### 12.1. Backend Integration Tests (`ChatIntegrationTest` mở rộng)

1. **Đủ các cặp danh tính hợp lệ:**
   - `CUSTOMER (USER) ↔ CUSTOMER (USER)`
   - `CUSTOMER (USER) ↔ SELLER (USER)`
   - `CUSTOMER (USER) ↔ STORE`
   - `SELLER (USER) ↔ SELLER (USER)`
   - `SELLER (USER) ↔ STORE`
   - `STORE ↔ STORE`
   - `ADMIN (USER) ↔ CUSTOMER / SELLER / STORE`
2. **Seller dùng 2 danh tính độc lập:**
   - Seller A dùng `USER` identity nhắn với `STORE B`, sau đó dùng `STORE A` nhắn với `STORE B` → tạo ra **2 `conversationId` độc lập**, lịch sử tin nhắn không bị trộn lẫn, `senderIdentityType` và `senderAvatarUrl` của mỗi hội thoại hiển thị đúng (`User.avatarUrl` vs `Store.logoUrl`).
3. **Bảo mật & Chống giả danh / Tự chat:**
   - Seller không thể tạo hội thoại `STORE` bằng Store của người khác hoặc khi Store không `ACTIVE` (`403`/`404`).
   - Chặn `USER ↔ chính USER` (`409 CANNOT_CHAT_SELF`).
   - Chặn `STORE ↔ chính STORE` (`409 CANNOT_CHAT_SELF`).
   - Chặn Seller dùng `USER` identity nhắn với chính Store mình sở hữu (`409 CANNOT_CHAT_OWN_STORE`).
   - IDOR: User ngoài cuộc hội thoại gọi `GET/POST .../messages` nhận `403 ACCESS_DENIED`.
4. **Concurrency & Backward Compatibility:**
   - Tạo đồng thời cùng một cặp danh tính trên nhiều thread → chỉ tạo 1 conversation duy nhất theo `uk_conversations_pair_key`, không lỗi rollback.
   - Client cũ gửi `POST /api/v1/conversations` với `{ storeId }` vẫn hoạt động đúng (`201`/`200`).
   - Dữ liệu lịch sử `Customer ↔ Store` sau backfill đọc/gửi tiếp bình thường, đúng `myParticipant` / `counterparty`.
5. **Targets API:** `GET /api/v1/conversations/targets` trả về đúng danh sách hợp lệ và **không** chứa `email`/`phone`.

### 12.2. Frontend Verification

- `oxlint` (0 errors), `vite build` pass.
- Kiểm thử UI Desktop/Mobile: `ADMIN` truy cập `/messages`, Seller chọn danh tính khi tạo hội thoại mới, phân biệt badge Cá nhân / Shop trong danh sách và header, luồng `Chat với Shop` từ trang sản phẩm hoạt động bình thường.

---

## 13. Open Questions / Decisions Required

Các câu hỏi nghiệp vụ của **MSG-02** đã được chủ dự án phê duyệt toàn bộ. Các điểm sau chỉ còn chờ xác nhận cho **MSG-03 / MSG-04 / MSG-05** (hoặc chi tiết UX nhỏ của MSG-02 khi triển khai):

1. **(MSG-02 UX):** Trong `GET /api/v1/conversations/targets`, khi `CUSTOMER` hoặc `ADMIN` tìm kiếm người dùng để chat, có cần ẩn/hiện vai trò (`Khách hàng`, `Người bán`, `Quản trị viên`) không, hay hiển thị chung là `Thành viên` / `Quản trị viên`?
2. **(MSG-03):** Quyền hiển thị Media trong Chat dùng `MediaVisibility.PRIVATE` + signed URL (`MediaAccessService`) hay `PUBLIC`? Và tối đa bao nhiêu file mỗi tin nhắn?
3. **(MSG-04):** Tin nhắn có bị giới hạn thời gian thu hồi (ví dụ 15 phút / 24 giờ) hay được thu hồi bất kỳ lúc nào?
4. **(MSG-05):** Giữ REST polling nâng cao (`unreadCount` + cursor) hay phê duyệt bổ sung `spring-boot-starter-websocket` (STOMP/SockJS)?

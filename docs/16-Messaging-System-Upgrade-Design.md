# MSG-01: Audit hệ thống Tin nhắn SmartShop & Thiết kế nâng cấp

> **Trạng thái tài liệu:** Draft / Proposal — Chỉ phục vụ Audit và Thiết kế.  
> **Lưu ý tuân thủ:** Tài liệu này chưa sửa source code, chưa tạo Flyway migration và chưa thay đổi Database/API. Các quyết định chưa được phê duyệt được liệt kê tại **Mục 13 (Open Questions / Decisions Required)**.

---

## 1. Executive Summary

Hệ thống Tin nhắn hiện tại của SmartShop được xây dựng theo mô hình MVP **Customer ↔ Store** (1-1 cố định), sử dụng **REST polling** (`8s` cho danh sách hội thoại, `4s` cho luồng tin nhắn), chỉ hỗ trợ tin nhắn văn bản (`TEXT`) và chưa có cơ chế xóa/thu hồi, media (ảnh/video), trạng thái đã đọc hoặc chat tự do giữa các vai trò.

Kết quả audit chỉ ra:
1. **Nguyên nhân gốc rễ lỗi đồng bộ avatar:** `ConversationResponse` chỉ trả về `storeLogoUrl` mà thiếu hoàn toàn `customerAvatarUrl`; `MessageResponse` thiếu `senderAvatarUrl`; phía Frontend chỉ render ảnh cho phía `Store` (`isCustomerSide && conv.storeLogoUrl`) và luôn hiển thị chữ cái viết tắt hoặc icon `<User />` cho phía còn lại.
2. **Ràng buộc mô hình cũ:** Bảng `conversations` khóa cứng `customer_id -> users(id)` và `store_id -> stores(id)` với `UNIQUE (customer_id, store_id)`, đồng thời `SecurityConfig` giới hạn `POST /api/v1/conversations` cho `CUSTOMER` và `/api/v1/conversations/**` cho `CUSTOMER`/`SELLER`.
3. **Khả năng tái sử dụng hạ tầng:** Hạ tầng Media/Cloudflare R2 (`media_files`, `media_links`, `media_delete_outbox`, `MediaValidationService`, `MediaLinkService`) đã dùng `VARCHAR(40)` cho `purpose` và `entity_type`, hỗ trợ sẵn ảnh (JPG/PNG/WebP ≤ 5 MB) và video (MP4/WebM ≤ 50 MB), rất thuận lợi để mở rộng cho tin nhắn mà không cần thay đổi cấu trúc bảng Media.

Tài liệu này đề xuất lộ trình nâng cấp gồm 5 giai đoạn (**MSG-01 → MSG-05**) chuyển sang mô hình **Identity-aware Conversation (Participant Model)**, hỗ trợ đầy đủ **User Identity** và **Store Identity**, giữ tương thích ngược với dữ liệu hội thoại hiện có.

---

## 2. Current Architecture & Audit Findings

### 2.1. Backend & Database

| Thành phần | Vị trí mã nguồn | Hiện trạng & Giới hạn |
|---|---|---|
| Bảng `conversations` | `backend/src/main/resources/db/migration/V1__init_schema.sql#L328-L339` | Chỉ có `customer_id` (`FK -> users.id`) và `store_id` (`FK -> stores.id`), `UNIQUE KEY uk_conversation_customer_store(customer_id, store_id)`. Không hỗ trợ User↔User, Store↔Store, Admin, hay tách danh tính Seller. |
| Bảng `messages` | `backend/src/main/resources/db/migration/V1__init_schema.sql#L341-L352` | Chỉ có `sender_id` (`FK -> users.id`), `content TEXT NOT NULL`, `message_type ENUM('TEXT','IMAGE','SYSTEM')`, `read_at DATETIME(3)`, `created_at`. Thiếu `VIDEO`, thiếu danh tính người gửi (`USER` vs `STORE`), thiếu trạng thái thu hồi/xóa phía mình. |
| Entity `Conversation`, `Message` | `backend/src/main/java/com/smartshop/modules/chat/entity/Conversation.java`, `Message.java` | Khớp DDL v2.1; `MessageType` hiện chỉ có `TEXT`, `IMAGE`, `SYSTEM`. |
| Repository | `ConversationRepository.java#L17-L37`, `MessageRepository.java#L15-L26` | Dùng `@EntityGraph(attributePaths = {"customer", "store", "store.user"})` và `findLatestByConversationIdIn` (batch query, không bị N+1 cho danh sách hội thoại). |
| Service | `ChatService.java#L71-L222` | `openOrCreateConversation` chỉ nhận `storeId`, chặn `store.getUser().getId().equals(customerId)` (`CANNOT_CHAT_OWN_STORE`). `sendMessage` ép cứng `MessageType.TEXT`. Chưa có API đánh dấu đã đọc, xóa/thu hồi, hay gắn Media. |
| Authorization & IDOR | `ChatService.java#L201-L213`, `SecurityConfig.java#L95-L96` | `verifyMembership` kiểm tra `customer.id == userId` hoặc `store.user.id == userId && store.deletedAt == null` → chặn tốt IDOR trên mô hình cũ. Tuy nhiên `SecurityConfig` chặn `ADMIN` (`hasAnyRole("CUSTOMER", "SELLER")`) và chỉ `CUSTOMER` được tạo hội thoại (`POST /api/v1/conversations`). |

### 2.2. Frontend

| Thành phần | Vị trí mã nguồn | Hiện trạng & Giới hạn |
|---|---|---|
| API & Hooks | `frontend/src/features/chat/api/chatApi.js`, `useChat.js` | Dùng React Query polling (`8000ms` cho conversations, `4000ms` cho messages, `refetchIntervalInBackground: false`). |
| Trang chính & Routing | `frontend/src/features/chat/pages/MessagesPage.jsx`, `frontend/src/routes/AppRouter.jsx#L66-L70` | `/messages` giới hạn `allowedRoles={['CUSTOMER', 'SELLER']}`. `MessagesPage` đọc `location.state?.initialConversation` nếu danh sách chưa kịp refetch. |
| Danh sách hội thoại | `frontend/src/features/chat/components/ConversationList.jsx#L54-L61,L162-L220` | Gắn cứng `const isCustomerSide = conv.customerId === currentUserId`. Phân biệt nhãn `Shop` / `Khách` dựa trên nhị phân Customer–Store. |
| Luồng chat | `frontend/src/features/chat/components/ChatThread.jsx#L78-L143,L194-L262,L337-L380` | Phân trang `page=0, size=30` (`createdAt,desc,id,desc`) rồi đảo mảng ở client; dùng `nextOlderPage` (offset pagination, có nguy cơ trùng/lệch phần tử nếu có tin mới chèn vào trang 0). Composer chỉ có `<textarea>` văn bản. |

### 2.3. Media Infrastructure

| Thành phần | Vị trí mã nguồn | Đánh giá tái sử dụng |
|---|---|---|
| Schema Media | `V6__add_media_management.sql#L7-L68` | `media_files.purpose` và `media_links.entity_type` là `VARCHAR(40)` (không phải SQL `ENUM`), nên mở rộng thêm `CHAT_MEDIA` / `MESSAGE` ở Java không đòi hỏi sửa bảng `media_*`. |
| Validation | `MediaValidationService.java#L29-L200`, `MediaUploadProperties.java` | Đã kiểm tra magic bytes + MIME: hỗ trợ `IMAGE` (JPG, PNG, WebP ≤ 5 MB) và `VIDEO` (MP4, WebM ≤ 50 MB). |
| Link & Outbox | `MediaLinkService.java#L120-L303` | `attachMedia` khóa target entity trước rồi khóa `media_files` theo ID tăng dần; `detachMedia` tự động đưa vào `media_delete_outbox` (`PENDING_DELETE`) nếu không còn `MediaLink` nào tham chiếu. |
| Access URL | `MediaAccessService.java#L83-L90` | Hiện chỉ hỗ trợ signed URL cho `RETURN_EVIDENCE`. Nếu chat media dùng `MediaVisibility.PRIVATE` (khuyến nghị), cần bổ sung hàm cấp signed URL theo quyền thành viên hội thoại. |

### 2.4. Realtime & Hiệu năng

- **Cơ chế hiện tại:** 100% REST polling (`useChat.js#L16,L26`). Trong `backend/pom.xml` chưa có `spring-boot-starter-websocket`.
- **Trạng thái đã đọc:** Cột `messages.read_at` có trong DB (`V1__init_schema.sql#L347`) nhưng chưa được đọc/cập nhật trong `ChatService` và chưa có trong `MessageResponse`.
- **Truy vấn & N+1:** Danh sách hội thoại và tin nhắn hiện tại không bị N+1 nhờ `@EntityGraph` và `findLatestByConversationIdIn`, nhưng cần lưu ý khi mở rộng sang bảng `conversation_participants` và `media_links` phải tiếp tục dùng batch query theo `conversationIds` / `messageIds`.

---

## 3. Root Cause: Avatar Synchronization

Tại sao khi người dùng đổi avatar ở trang Tài khoản (`PUT /api/v1/users/me/avatar`) hoặc Seller đổi logo ở trang Cửa hàng (`PUT /api/v1/seller/stores/me/logo`), giao diện Tin nhắn không hiển thị hoặc không đồng bộ đúng?

1. **Nguyên nhân 1 (Backend DTO thiếu dữ liệu User Avatar):**
   - `ConversationResponse.java#L15-L41` chỉ ánh xạ `customerId`, `customerName`, `storeId`, `storeName`, `storeLogoUrl`. Trường `customer.getAvatarUrl()` **không tồn tại** trong DTO.
   - `MessageResponse.java#L12-L32` chỉ trả về `senderId`, `senderName`. Trường `sender.getAvatarUrl()` **không tồn tại** trong DTO.
2. **Nguyên nhân 2 (Frontend chỉ render ảnh cho `Store`):**
   - `ConversationList.jsx#L178-L194`: Điều kiện render `<img>` là `isCustomerSide && conv.storeLogoUrl`. Khi Seller xem hội thoại với Khách (`!isCustomerSide`), UI luôn rơi vào nhánh fallback `getInitials(title)`.
   - `ChatThread.jsx#L217-L231`: Header luồng chat cũng kiểm tra `isCustomerSide && conversation.storeLogoUrl`; phía Seller luôn hiển thị icon `<User />`.
   - `ChatThread.jsx#L354-L379`: Từng bong bóng tin nhắn không hiển thị avatar người gửi, và cũng chưa có thông tin danh tính (`USER` vs `STORE`) để biết tin nhắn đó đại diện cho User hay Store.
3. **Nguyên nhân 3 (React Query Cache & Navigation State phía Frontend):**
   - Khi cập nhật avatar ở `AccountPage.jsx` hoặc logo ở `SellerStorePage.jsx`, cache `['chat', 'conversations']` (`CONVERSATIONS_QUERY_KEY`) và `['chat', 'messages', ...]` không bị invalidate, dẫn đến dữ liệu cũ còn lưu trong cache hoặc trong `location.state?.initialConversation` (`MessagesPage.jsx#L17,L37-L43`).

**Kết luận quan trọng:** Bảng `conversations` và `messages` **không** lưu snapshot `avatar_url`/`logo_url`, mà join trực tiếp `users` và `stores`. Do đó, chỉ cần Backend trả về avatar/logo live từ `users`/`stores` theo đúng danh tính tham gia và Frontend cập nhật hiển thị + invalidate cache khi đổi avatar/logo, lịch sử chat sẽ tự động đồng bộ 100%.

---

## 4. Proposed Business Model

### 4.1. Khái niệm Danh tính (Chat Identity)

Mỗi bên tham gia hội thoại (Participant) được định danh bởi cặp **(IdentityType, IdentityRef)**:
- **`USER` identity:** Đại diện bằng `user_id` → hiển thị `users.full_name` và `users.avatar_url`.
  - Áp dụng cho `CUSTOMER`, `ADMIN`, và `SELLER` khi nhắn với tư cách cá nhân.
- **`STORE` identity:** Đại diện bằng `store_id` (thuộc quyền sở hữu của `stores.user_id`) → hiển thị `stores.store_name` và `stores.logo_url`.
  - Áp dụng cho `SELLER` sở hữu Store `ACTIVE` (chưa bị xóa) khi nhắn với tư cách Cửa hàng.

### 4.2. Ma trận phạm vi hội thoại hỗ trợ

| Bên A | Bên B | Hợp lệ? | Ghi chú |
|---|---|---|---|
| `USER` (Customer/Seller/Admin) | `USER` (Customer/Seller/Admin) | Có | Chặn tự chat với chính mình (`userA == userB`). |
| `USER` (Customer/Seller/Admin) | `STORE` | Có | Chặn nếu `userA` chính là chủ sở hữu `storeB` (hoặc cho phép? — xem Mục 13, đề xuất giữ quy tắc chặn chat với chính Store của mình để tránh nhầm lẫn danh tính). |
| `STORE` | `STORE` | Có | Chặn tự chat cùng một `store_id`. |

> Không yêu cầu đơn hàng/mua hàng trước khi tạo hội thoại.

### 4.3. Quy tắc Seller chọn & chuyển đổi danh tính

- **Khi tạo/mở hội thoại mới:** Nếu người dùng hiện tại có Store `ACTIVE`, giao diện cho phép chọn danh tính gửi là **Cá nhân (`USER`)** hoặc **Cửa hàng (`STORE`)**, và chọn đối tượng nhận (`targetType`: `USER` | `STORE`, `targetId`).
- **Trong một hội thoại đã tồn tại:**
  - Nếu một `SELLER` tham gia hội thoại với tư cách `USER` (ví dụ: mua hàng từ một Shop khác) hoặc với tư cách `STORE` (ví dụ: tư vấn khách hàng), hội thoại đó gắn chặt cặp participant `(participant_1, participant_2)`.
  - **Đề xuất quy tắc:** Mỗi hội thoại là một kênh giữa **đúng 2 danh tính cố định** (`USER A ↔ STORE B` là một hội thoại riêng, `STORE A ↔ STORE B` là một hội thoại riêng khác). Khi Seller muốn đổi tư cách nói chuyện với cùng đối tác (từ Cá nhân sang Shop hoặc ngược lại), hệ thống mở/tạo hội thoại tương ứng với cặp danh tính mới thay vì trộn 2 danh tính vào cùng một luồng chat — giúp tránh nhầm lẫn ngữ cảnh mua hàng và bán hàng. *(Xem thêm Mục 13 để chủ dự án xác nhận).*

### 4.4. Quy tắc hiển thị lịch sử khi đổi Avatar / Logo

- **Avatar & Tên hiển thị:** Luôn đọc live từ `users` (cho `USER` identity) và `stores` (cho `STORE` identity) tại thời điểm truy vấn. Khi User đổi `avatarUrl` hoặc Store đổi `logoUrl`, cả danh sách hội thoại, header và tin nhắn cũ đều tự động cập nhật theo ảnh mới.

---

## 5. Proposed Database Design

### 5.1. Mở rộng `conversations` & Thêm `conversation_participants` (MSG-02)

Thay vì xóa bỏ cột `customer_id`/`store_id` ngay lập tức (gây rủi ro gãy code), đề xuất nâng cấp theo hướng an toàn:

1. **Bảng `conversations` (mở rộng):**
   - Cho phép `customer_id` và `store_id` nullable (`NULL`) đối với hội thoại mới không phải mô hình Customer–Store cũ, hoặc giữ lại làm cột tham chiếu tương thích ngược trong giai đoạn chuyển tiếp.
   - Bổ sung `participant_pair_key VARCHAR(100) NULL` với `UNIQUE KEY uk_conversations_pair_key (participant_pair_key)` để chống tạo trùng hội thoại song song giữa cùng 2 danh tính (ví dụ chuẩn hóa theo thứ tự từ điển: `"STORE:12|USER:45"`).
   - Bổ sung `last_message_id BIGINT NULL` (tối ưu truy vấn danh sách hội thoại) nếu cần, hoặc giữ batch query `MAX(id)`.
2. **Bảng mới `conversation_participants`:**
   - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `conversation_id BIGINT NOT NULL` (`FK -> conversations.id`)
   - `identity_type VARCHAR(20) NOT NULL` (`'USER'` | `'STORE'`)
   - `user_id BIGINT NOT NULL` (`FK -> users.id` — luôn lưu user thực tế sở hữu danh tính đó để truy vấn nhanh theo `user_id`!)
   - `store_id BIGINT NULL` (`FK -> stores.id` — có giá trị khi `identity_type = 'STORE'`)
   - `last_read_message_id BIGINT NULL` (con trỏ đã đọc theo từng participant, chính xác hơn `messages.read_at` đơn lẻ)
   - `last_read_at DATETIME(3) NULL`
   - `created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - **Indexes & Constraints:**
     - `UNIQUE KEY uk_conv_participant_identity (conversation_id, identity_type, user_id, store_id)` (hoặc `participant_key VARCHAR(50)` để `UNIQUE(conversation_id, participant_key)` vì `store_id` có thể `NULL` trong MySQL/MariaDB).
     - `KEY idx_conv_participants_user (user_id, conversation_id)` — phục vụ truy vấn danh sách hội thoại của một tài khoản (`USER` lẫn `STORE` thuộc user đó) cực nhanh.

### 5.2. Mở rộng bảng `messages` & Thêm `message_user_deletions` (MSG-03, MSG-04)

1. **Bảng `messages`:**
   - Thay `message_type ENUM('TEXT','IMAGE','SYSTEM')` thành `ENUM('TEXT','IMAGE','VIDEO','SYSTEM')` (hoặc `VARCHAR(20)`).
   - Cho phép `content TEXT NULL` (vì tin nhắn chỉ gửi ảnh/video có thể không kèm text).
   - Bổ sung `sender_identity_type VARCHAR(20) NOT NULL DEFAULT 'USER'` (`'USER'` | `'STORE'`).
   - Bổ sung `sender_store_id BIGINT NULL` (`FK -> stores.id`) để biết chính xác tin nhắn được gửi dưới danh nghĩa Store nào.
   - Bổ sung `recalled_at DATETIME(3) NULL` và `recalled_by_user_id BIGINT NULL` cho tính năng **Thu hồi với mọi người**.
2. **Bảng mới `message_user_deletions` (Xóa phía mình — MSG-04):**
   - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
   - `message_id BIGINT NOT NULL` (`FK -> messages.id`)
   - `user_id BIGINT NOT NULL` (`FK -> users.id`)
   - `deleted_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`
   - `UNIQUE KEY uk_msg_user_deletion (message_id, user_id)`
   - `KEY idx_msg_user_deletion_user (user_id, message_id)`

### 5.3. Tích hợp Media (`media_files` / `media_links`)

- Không cần tạo migration sửa bảng `media_files` hay `media_links` (vì `purpose` và `entity_type` đã là `VARCHAR(40)` ở `V6__add_media_management.sql`).
- Chỉ cần bổ sung enum Java:
  - `MediaPurpose.CHAT_MEDIA` (hỗ trợ cả `IMAGE` và `VIDEO`, `MediaVisibility.PRIVATE` hoặc `PUBLIC` theo quyết định tại Mục 13).
  - `MediaEntityType.MESSAGE`.

---

## 6. Proposed API Design

Tất cả endpoint mới giữ prefix `/api/v1/conversations` và chuẩn `ApiResponse<T>`:

1. **Mở / Tạo hội thoại (`POST /api/v1/conversations`):**
   - Request hỗ trợ cả contract cũ (`storeId`) và contract mới:
     ```json
     {
       "senderIdentityType": "USER | STORE",
       "targetIdentityType": "USER | STORE",
       "targetId": 123
     }
     ```
     *(Nếu Client chỉ gửi `storeId`, Backend tự hiểu `senderIdentityType = USER`, `targetIdentityType = STORE`, `targetId = storeId` → 100% backward compatible).*
2. **Danh sách hội thoại (`GET /api/v1/conversations`):**
   - Bổ sung vào `ConversationResponse`:
     - `myParticipant`: `{ identityType, userId, storeId, displayName, avatarUrl }`
     - `counterparty`: `{ identityType, userId, storeId, displayName, avatarUrl }`
     - `unreadCount`: `Long`
     - Giữ tạm `customerId`, `customerName`, `customerAvatarUrl`, `storeId`, `storeName`, `storeLogoUrl` trong giai đoạn chuyển tiếp để không làm gãy các caller cũ.
3. **Gửi tin nhắn (`POST /api/v1/conversations/{id}/messages`):**
   - Request: `{ content (nullable nếu có media), messageType ('TEXT'|'IMAGE'|'VIDEO'), mediaIds: [Long] }`.
   - `MessageResponse` bổ sung: `senderIdentityType`, `senderStoreId`, `senderDisplayName`, `senderAvatarUrl`, `attachments: [{ mediaId, mediaType, mimeType, accessUrl/publicUrl }]`, `recalledAt`, `isRecalled`, `readAt`.
4. **Đánh dấu đã đọc (`PUT /api/v1/conversations/{id}/read`):**
   - Request: `{ lastReadMessageId }` (hoặc mặc định lấy tin mới nhất của hội thoại).
5. **Xóa phía mình (`DELETE /api/v1/conversations/{id}/messages/{messageId}/me`):**
   - Chèn bản ghi vào `message_user_deletions` cho `currentUserId`.
6. **Thu hồi với mọi người (`PUT /api/v1/conversations/{id}/messages/{messageId}/recall`):**
   - Chỉ `sender` mới được thu hồi (trong giới hạn thời gian cấu hình, ví dụ 15–30 phút hoặc không giới hạn tùy quyết định ở Mục 13).
7. **Tìm kiếm đối tượng để bắt đầu chat (`GET /api/v1/conversations/targets?keyword=...`):**
   - Trả về danh sách User/Store hợp lệ (chỉ thông tin công khai tối thiểu: `identityType`, `id`, `displayName`, `avatarUrl`, `roleLabel`), tránh lộ email/SĐT cá nhân.

---

## 7. Frontend Architecture

1. **MSG-01 (Sửa đồng bộ Avatar):**
   - Cập nhật `ConversationList.jsx` và `ChatThread.jsx` dùng `counterparty.avatarUrl` (hoặc `customerAvatarUrl` / `storeLogoUrl`) kèm `onError` fallback về initials/`<Store />`/`<User />`.
   - Thêm avatar nhỏ bên cạnh tin nhắn của đối phương trong `ChatThread.jsx`.
   - Invalidate `CONVERSATIONS_QUERY_KEY` và `['chat', 'messages']` khi `AccountPage` cập nhật avatar hoặc `SellerStorePage` cập nhật logo.
2. **MSG-02 (Hội thoại tự do & Chọn danh tính):**
   - Mở quyền `/messages` trong `AppRouter.jsx` cho cả `ADMIN` (`allowedRoles={['CUSTOMER', 'SELLER', 'ADMIN']}`) và hiển thị menu `Tin nhắn` cho `ADMIN` trong `navigationConfig.js`.
   - Thêm nút **"Tin nhắn mới"** trên `MessagesPage.jsx` / `ConversationList.jsx`: nếu user là `SELLER` có Store `ACTIVE`, hiển thị bộ chọn danh tính gửi (**Cá nhân** vs **Cửa hàng**) trước khi tìm/chọn người nhận.
   - Hiển thị badge phân biệt rõ ràng danh tính (`Cá nhân`, `Shop`, `Quản trị`) trên danh sách hội thoại và header.
3. **MSG-03 & MSG-04 (Media + Xóa/Thu hồi):**
   - Bổ sung nút chọn ảnh/video trong Composer (`ChatThread.jsx`) tái sử dụng `mediaApi.uploadMedia(file, 'CHAT_MEDIA', { onUploadProgress })` + `mediaValidation.js`.
   - Hiển thị thumbnail ảnh (click mở lightbox) và video player gọn trong bong bóng chat.
   - Menu thao tác trên từng tin nhắn (`...`): `Xóa ở phía tôi` (mọi tin nhắn trong hội thoại) và `Thu hồi` (chỉ tin của mình).
4. **MSG-05 (Realtime & Trạng thái đã đọc):**
   - Chuyển dần từ offset pagination sang cursor pagination (`beforeMessageId`) để tránh trùng/nhảy tin nhắn khi có tin mới.
   - Hiển thị badge `unreadCount` trên danh sách hội thoại và `Đã xem` ở tin nhắn cuối cùng của mình.

---

## 8. Media Lifecycle

- **Upload:** Frontend upload file qua `POST /api/v1/media/upload` với `purpose = CHAT_MEDIA` → tạo `MediaFile` trạng thái `PENDING_ATTACH` (TTL 24h nếu user không bấm gửi).
- **Gửi tin nhắn (`sendMessage`):** Backend gọi `MediaLinkService.attachMedia(userId, MediaEntityType.MESSAGE, message.getId(), items)` trong cùng transaction lưu `Message` → `MediaFile` chuyển sang `ATTACHED`, `expires_at = null`.
- **Xóa phía mình:** Chỉ ẩn tin nhắn với `currentUserId` qua `message_user_deletions`. **Không detach `MediaLink`**, đảm bảo người còn lại vẫn xem được ảnh/video.
- **Thu hồi với mọi người:**
  - Cập nhật `messages.recalled_at = now`, `messages.content = ''` (hoặc giữ nguyên trạng thái thu hồi, API không trả về `content`/`attachments` nữa).
  - Gọi `MediaLinkService.detachMedia(userId, MediaEntityType.MESSAGE, messageId, mediaIds)`.
  - Nếu `MediaFile` không còn `MediaLink` nào khác và không `snapshotProtected`, `MediaLinkService` tự chuyển sang `PENDING_DELETE` và đẩy vào `media_delete_outbox` để worker xóa file trên Cloudflare R2.

---

## 9. Security & Authorization

1. **IDOR Prevention:** Mọi API `GET/POST/PUT/DELETE /api/v1/conversations/{id}/...` đều phải xác thực `currentUserId` từ `CustomUserDetails` (tuyệt đối không nhận `userId` từ client) và kiểm tra `conversation_participants` có tồn tại bản ghi khớp `user_id = currentUserId` (và nếu là `STORE` participant, kiểm tra `store.user.id == currentUserId && store.deletedAt == null`).
2. **Quyền chọn danh tính `STORE`:** Khi `senderIdentityType = STORE`, Backend phải truy vấn Store thuộc `currentUserId` (`storeRepository.findByUserId(currentUserId)`), kiểm tra `StoreStatus.ACTIVE` và `deletedAt == null` — không tin `senderStoreId` từ client.
3. **Quyền Media:** `MediaLinkService.attachMedia` đã kiểm tra `media.getOwner().getId().equals(actorUserId)` và `purpose == CHAT_MEDIA` tương thích `MediaEntityType.MESSAGE`. Nếu dùng `MediaVisibility.PRIVATE`, `MediaAccessService` chỉ cấp signed URL khi `actorUserId` là thành viên của `conversation` chứa `message` đó.
4. **Quyền Xóa / Thu hồi:**
   - Xóa phía mình: thành viên hợp lệ của hội thoại.
   - Thu hồi với mọi người: chỉ người gửi thực sự (`message.sender.id.equals(currentUserId)`), và chặn thu hồi tin `SYSTEM`.
5. **Bảo vệ thông tin nhạy cảm:** API tìm kiếm đối tượng chat và DTO hội thoại chỉ trả về `id`, `displayName`, `avatarUrl`/`logoUrl`, `identityType` — không lộ `email`, `phone` hay `passwordHash`.

---

## 10. Migration Strategy (Backward Compatibility)

1. **Flyway Migration (mới, chỉ tạo khi được phê duyệt):**
   - Bước 1 (Additive): Thêm cột `participant_pair_key` (nullable) vào `conversations`, tạo bảng `conversation_participants`, thêm cột vào `messages`, tạo bảng `message_user_deletions`.
   - Bước 2 (Backfill SQL): Với mỗi dòng `conversations(id, customer_id, store_id)` hiện có:
     - Chèn 2 dòng vào `conversation_participants`: `(conv_id, 'USER', customer_id, NULL)` và `(conv_id, 'STORE', store.user_id, store_id)`.
     - Cập nhật `participant_pair_key = CONCAT('STORE:', LEAST/..., ...)` (chuẩn hóa thứ tự cặp `(USER:customer_id, STORE:store_id)`).
     - Cập nhật `messages.sender_identity_type = 'STORE'`, `messages.sender_store_id = c.store_id` cho các tin nhắn có `sender_id == store.user_id`, và `'USER'` cho các tin nhắn của `customer_id`.
   - Bước 3 (Nới lỏng `conversations`): Cho phép `customer_id` và `store_id` nullable để các hội thoại `USER ↔ USER` hoặc `STORE ↔ STORE` mới không bị vướng constraint `NOT NULL` cũ (giữ `uk_conversations_pair_key` làm ràng buộc duy nhất mới).

---

## 11. Phased Implementation Roadmap

| Giai đoạn | Mục tiêu | Backend | Frontend | Tiêu chí nghiệm thu chính |
|---|---|---|---|---|
| **MSG-01** | Sửa đồng bộ Avatar (Zero DB change) | Thêm `customerAvatarUrl` vào `ConversationResponse`; thêm `senderAvatarUrl` vào `MessageResponse`. | Render avatar live cho cả Customer & Store ở list, header, message; invalidate chat cache khi đổi avatar/logo. | Đổi avatar User hoặc logo Store → F5 hoặc quay lại `/messages` thấy ảnh mới ngay lập tức. |
| **MSG-02** | Chat tự do & 2 danh tính | Migration `conversation_participants`, `participant_pair_key`; mở `SecurityConfig` cho `ADMIN`; cập nhật `ChatService` hỗ trợ `USER`/`STORE` identity; API tìm đối tượng chat. | Mở `/messages` cho `ADMIN`; UI chọn danh tính Cá nhân/Shop khi tạo hội thoại mới; badge phân biệt danh tính. | Tạo được đủ 6 cặp chat theo yêu cầu; chặn IDOR và chặn giả danh Store người khác. |
| **MSG-03** | Gửi Ảnh & Video qua Media/R2 | Thêm `MediaPurpose.CHAT_MEDIA`, `MediaEntityType.MESSAGE`, `MessageType.VIDEO`; cập nhật `sendMessage` attach media; hỗ trợ signed URL nếu `PRIVATE`. | Nút đính kèm ảnh/video, progress upload, preview ảnh/video trong luồng chat. | Gửi ảnh (≤5MB) & video (≤50MB) thành công; từ chối file sai định dạng/quá dung lượng. |
| **MSG-04** | Xóa phía mình & Thu hồi | Bảng `message_user_deletions`, cột `recalled_at`; API delete-for-me & recall; `recall` gọi `MediaLinkService.detachMedia`. | Menu thao tác tin nhắn (`Xóa ở phía tôi`, `Thu hồi`); UI hiển thị "Tin nhắn đã được thu hồi". | Xóa phía mình chỉ ẩn với người xóa & giữ media cho người kia; thu hồi ẩn với cả 2 & enqueue `MediaDeleteOutbox`. |
| **MSG-05** | Realtime, Đã đọc & Cursor Pagination | API `PUT /read`, `unreadCount`; cursor pagination (`beforeId`); WebSocket/STOMP (nếu được phê duyệt) hoặc tối ưu polling. | Badge `unreadCount`, trạng thái `Đã xem`, cuộn tải tin cũ mượt không trùng lặp. | Tin nhắn mới tự đẩy xuống cuối; đọc tin cập nhật `unreadCount` về 0. |

---

## 12. Test Strategy & Acceptance Criteria

- **Backend Integration Tests (`ChatIntegrationTest` mở rộng):**
  - Avatar sync: cập nhật `User.avatarUrl` / `Store.logoUrl` → `GET /conversations` và `GET /conversations/{id}/messages` trả về URL mới.
  - Identity & Scope: kiểm tra đủ 6 cặp hội thoại hợp lệ; chặn User không sở hữu Store gửi danh nghĩa `STORE` (`403`); chặn truy cập hội thoại người khác (`403`); chống tạo trùng hội thoại song song (`participant_pair_key`).
  - Media: attach `CHAT_MEDIA` thành công; từ chối media của user khác hoặc sai purpose; xóa phía mình giữ nguyên `MediaLink`; thu hồi gỡ `MediaLink` và tạo `MediaDeleteOutbox`.
  - Read status: cập nhật `last_read_message_id` chỉ cho phép đối với thành viên hội thoại.
- **Frontend Verification:**
  - `oxlint` (0 errors), `vite build` pass, kiểm thử thủ công trên Desktop và Mobile responsive cho từng giai đoạn.

---

## 13. Open Questions / Decisions Required

Chủ dự án cần phê duyệt các điểm sau trước khi bắt đầu **MSG-01 / MSG-02**:

1. **Giới hạn thời gian Thu hồi tin nhắn (MSG-04):** Tin nhắn có bị giới hạn thời gian thu hồi (ví dụ: chỉ trong vòng **15 phút** / **24 giờ** sau khi gửi) hay được thu hồi **bất kỳ lúc nào**?
2. **Quyền hiển thị Media trong Chat (`PRIVATE` vs `PUBLIC` — MSG-03):**
   - *Đề xuất:* Dùng `MediaVisibility.PRIVATE` + signed URL (`MediaAccessService`) để ảnh/video riêng tư giữa 2 người không bị truy cập công khai qua URL R2. Bạn có đồng ý `PRIVATE` không?
3. **Số lượng file mỗi tin nhắn & dung lượng (MSG-03):** Một tin nhắn được gửi tối đa bao nhiêu ảnh/video cùng lúc (ví dụ: tối đa 5 ảnh hoặc 1 video), và giữ giới hạn hiện tại của `MediaUploadProperties` (ảnh ≤ 5 MB, video ≤ 50 MB) chứ?
4. **Quy tắc Seller chuyển danh tính với cùng một đối tác (MSG-02):**
   - Nếu `Seller A` đã có hội thoại `USER A ↔ STORE B`, sau đó muốn nhắn dưới danh nghĩa `STORE A ↔ STORE B`, hệ thống tạo **2 hội thoại tách biệt** theo từng cặp danh tính (khuyến nghị) hay gộp chung 1 hội thoại?
   - Có cho phép Seller dùng tài khoản cá nhân nhắn vào **chính Store của mình** không, hay giữ quy tắc chặn `CANNOT_CHAT_OWN_STORE`?
5. **Cơ chế Realtime cho MSG-05:** Bạn muốn giữ REST polling nâng cao (cursor + `unreadCount`, ít rủi ro hạ tầng) hay phê duyệt bổ sung `spring-boot-starter-websocket` (STOMP/SockJS) cho MSG-05?
6. **Gói triển khai đầu tiên:** Bạn có phê duyệt triển khai **MSG-01 (Sửa đồng bộ Avatar)** trước thành một Slice độc lập (không cần migration DB) ngay sau khi duyệt tài liệu này không?

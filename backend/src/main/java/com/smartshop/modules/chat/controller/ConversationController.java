package com.smartshop.modules.chat.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.chat.dto.ChatTargetResponse;
import com.smartshop.modules.chat.dto.ConversationResponse;
import com.smartshop.modules.chat.dto.CreateConversationRequest;
import com.smartshop.modules.chat.dto.MarkReadRequest;
import com.smartshop.modules.chat.dto.MarkReadResponse;
import com.smartshop.modules.chat.dto.MessageResponse;
import com.smartshop.modules.chat.dto.SendMessageRequest;
import com.smartshop.modules.chat.dto.UnreadCountResponse;
import com.smartshop.modules.chat.entity.ChatIdentityType;
import com.smartshop.modules.chat.service.ChatService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationController {

    private final ChatService chatService;

    public ConversationController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<ConversationResponse>>> getMyConversations(
        @AuthenticationPrincipal CustomUserDetails currentUser,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        Page<ConversationResponse> page = chatService.getMyConversations(
            currentUser.getUserId(), pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Conversations retrieved", page));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> getTotalUnreadCount(
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        UnreadCountResponse response = chatService.getTotalUnreadCount(currentUser.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("Total unread count retrieved", response));
    }

    @GetMapping("/targets")
    public ResponseEntity<ApiResponse<Page<ChatTargetResponse>>> searchTargets(
        @AuthenticationPrincipal CustomUserDetails currentUser,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "ALL") String type,
        @RequestParam(defaultValue = "USER") ChatIdentityType senderIdentityType,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        Page<ChatTargetResponse> page = chatService.searchTargets(
            currentUser.getUserId(),
            keyword,
            type,
            senderIdentityType,
            pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Chat targets retrieved", page));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ConversationResponse>> openOrCreateConversation(
        @Valid @RequestBody CreateConversationRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ChatService.ConversationOpenResult result = chatService.openOrCreateConversation(
            currentUser.getUserId(),
            currentUser.getRoleNames() != null ? Set.copyOf(currentUser.getRoleNames()) : Set.of(),
            request
        );
        if (result.created()) {
            return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Conversation created", result.conversation()));
        }
        return ResponseEntity.ok(ApiResponse.ok("Conversation retrieved", result.conversation()));
    }

    @GetMapping("/{id}/messages")
    public ResponseEntity<ApiResponse<Page<MessageResponse>>> getMessages(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser,
        @PageableDefault(size = 20) Pageable pageable
    ) {
        Page<MessageResponse> page = chatService.getConversationMessages(
            currentUser.getUserId(), id, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Messages retrieved", page));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<ApiResponse<MessageResponse>> sendMessage(
        @PathVariable Long id,
        @Valid @RequestBody SendMessageRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        MessageResponse message = chatService.sendMessage(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Message sent", message));
    }

    @DeleteMapping("/{conversationId}/messages/{messageId}")
    public ResponseEntity<ApiResponse<Void>> deleteMessageForMe(
        @PathVariable Long conversationId,
        @PathVariable Long messageId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        chatService.deleteMessageForMe(currentUser.getUserId(), conversationId, messageId);
        return ResponseEntity.ok(ApiResponse.ok("Message deleted for current user", null));
    }

    @PostMapping("/{conversationId}/messages/{messageId}/recall")
    public ResponseEntity<ApiResponse<MessageResponse>> recallMessage(
        @PathVariable Long conversationId,
        @PathVariable Long messageId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        MessageResponse recalled = chatService.recallMessage(
            currentUser.getUserId(), conversationId, messageId
        );
        return ResponseEntity.ok(ApiResponse.ok("Message recalled", recalled));
    }

    @DeleteMapping("/{conversationId}")
    public ResponseEntity<ApiResponse<Void>> deleteConversation(
        @PathVariable Long conversationId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        chatService.deleteConversation(currentUser.getUserId(), conversationId);
        return ResponseEntity.ok(ApiResponse.ok("Conversation deleted", null));
    }

    @PostMapping("/{conversationId}/read")
    public ResponseEntity<ApiResponse<MarkReadResponse>> markConversationAsRead(
        @PathVariable Long conversationId,
        @RequestBody(required = false) MarkReadRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        MarkReadResponse response = chatService.markConversationAsRead(
            currentUser.getUserId(),
            conversationId,
            request
        );
        return ResponseEntity.ok(ApiResponse.ok("Messages marked as read", response));
    }
}

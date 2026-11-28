package com.smartshop.modules.chat.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.chat.dto.ConversationResponse;
import com.smartshop.modules.chat.dto.CreateConversationRequest;
import com.smartshop.modules.chat.dto.MessageResponse;
import com.smartshop.modules.chat.dto.SendMessageRequest;
import com.smartshop.modules.chat.entity.Conversation;
import com.smartshop.modules.chat.entity.ConversationStatus;
import com.smartshop.modules.chat.entity.Message;
import com.smartshop.modules.chat.entity.MessageType;
import com.smartshop.modules.chat.repository.ConversationRepository;
import com.smartshop.modules.chat.repository.MessageRepository;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ChatService {

    public record ConversationOpenResult(ConversationResponse conversation, boolean created) {}

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate requiresNewWriteTx;
    private final TransactionTemplate readOnlyTx;

    public ChatService(
        ConversationRepository conversationRepository,
        MessageRepository messageRepository,
        StoreRepository storeRepository,
        UserRepository userRepository,
        PlatformTransactionManager transactionManager
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.storeRepository = storeRepository;
        this.userRepository = userRepository;

        this.requiresNewWriteTx = new TransactionTemplate(transactionManager);
        this.requiresNewWriteTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        this.readOnlyTx = new TransactionTemplate(transactionManager);
        this.readOnlyTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.readOnlyTx.setReadOnly(true);
    }

    public ConversationOpenResult openOrCreateConversation(
        Long customerId,
        CreateConversationRequest request
    ) {
        ConversationOpenResult preCheck = readOnlyTx.execute(status -> {
            Store store = storeRepository.findByIdAndStatusAndDeletedAtIsNull(
                    request.getStoreId(), StoreStatus.ACTIVE
                )
                .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Active store not found"));

            if (store.getUser().getId().equals(customerId)) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "CANNOT_CHAT_OWN_STORE",
                    "Cannot start a conversation with your own store"
                );
            }

            return findExistingConversationResult(customerId, store.getId()).orElse(null);
        });

        if (preCheck != null) {
            return preCheck;
        }

        try {
            return requiresNewWriteTx.execute(status -> {
                Store store = storeRepository.findByIdAndStatusAndDeletedAtIsNull(
                        request.getStoreId(), StoreStatus.ACTIVE
                    )
                    .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Active store not found"));
                User customer = userRepository.findById(customerId)
                    .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Customer not found"));

                Conversation newConv = Conversation.builder()
                    .customer(customer)
                    .store(store)
                    .status(ConversationStatus.OPEN)
                    .build();
                Conversation saved = conversationRepository.saveAndFlush(newConv);
                return new ConversationOpenResult(ConversationResponse.from(saved, null), true);
            });
        } catch (DataIntegrityViolationException ex) {
            // Only treat as concurrent duplicate creation if the (customerId, storeId) row now exists;
            // otherwise rethrow so unrelated DB errors are never swallowed.
            return readOnlyTx.execute(status -> findExistingConversationResult(customerId, request.getStoreId()))
                .orElseThrow(() -> ex);
        }
    }

    private Optional<ConversationOpenResult> findExistingConversationResult(Long customerId, Long storeId) {
        return conversationRepository
            .findWithParticipantsByCustomerIdAndStoreId(customerId, storeId)
            .map(conv -> {
                Message lastMsg = findLatestMessageMap(List.of(conv.getId())).get(conv.getId());
                return new ConversationOpenResult(ConversationResponse.from(conv, lastMsg), false);
            });
    }

    @Transactional(readOnly = true)
    public Page<ConversationResponse> getMyConversations(Long userId, Pageable pageable) {
        Pageable effectivePageable = pageable.getSort().isUnsorted()
            ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "updatedAt", "id"))
            : pageable;

        Page<Conversation> page = conversationRepository.findByMemberUserId(userId, effectivePageable);
        if (page.isEmpty()) {
            return page.map(c -> ConversationResponse.from(c, null));
        }

        List<Long> ids = page.getContent().stream().map(Conversation::getId).toList();
        Map<Long, Message> latestMap = findLatestMessageMap(ids);

        return page.map(c -> ConversationResponse.from(c, latestMap.get(c.getId())));
    }

    @Transactional(readOnly = true)
    public Page<MessageResponse> getConversationMessages(
        Long userId,
        Long conversationId,
        Pageable pageable
    ) {
        Conversation conversation = findConversationOrThrow(conversationId);
        verifyMembership(conversation, userId);

        Pageable effectivePageable = pageable.getSort().isUnsorted()
            ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.ASC, "createdAt", "id"))
            : pageable;

        return messageRepository.findWithSenderByConversationId(conversationId, effectivePageable)
            .map(MessageResponse::from);
    }

    @Transactional
    public MessageResponse sendMessage(
        Long userId,
        Long conversationId,
        SendMessageRequest request
    ) {
        Conversation conversation = findConversationOrThrow(conversationId);
        verifyMembership(conversation, userId);

        if (conversation.getStatus() != ConversationStatus.OPEN) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CONVERSATION_CLOSED",
                "Cannot send messages to a closed conversation"
            );
        }

        User sender = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        Message message = Message.builder()
            .conversation(conversation)
            .sender(sender)
            .content(request.getContent().trim())
            .messageType(MessageType.TEXT)
            .build();

        Message saved = messageRepository.saveAndFlush(message);
        conversationRepository.touchUpdatedAt(conversationId, LocalDateTime.now());
        return MessageResponse.from(saved);
    }

    private Conversation findConversationOrThrow(Long conversationId) {
        return conversationRepository.findWithParticipantsById(conversationId)
            .orElseThrow(() -> new ResourceNotFoundException("CONVERSATION_NOT_FOUND", "Conversation not found"));
    }

    private void verifyMembership(Conversation conversation, Long userId) {
        boolean isCustomerMember = conversation.getCustomer().getId().equals(userId);
        boolean isSellerMember = conversation.getStore().getUser().getId().equals(userId)
            && conversation.getStore().getDeletedAt() == null;

        if (!isCustomerMember && !isSellerMember) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You are not a member of this conversation"
            );
        }
    }

    private Map<Long, Message> findLatestMessageMap(List<Long> conversationIds) {
        if (conversationIds == null || conversationIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return messageRepository.findLatestByConversationIdIn(conversationIds)
            .stream()
            .collect(Collectors.toMap(m -> m.getConversation().getId(), m -> m, (a, b) -> a));
    }
}

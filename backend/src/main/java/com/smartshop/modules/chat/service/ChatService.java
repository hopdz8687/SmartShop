package com.smartshop.modules.chat.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.chat.dto.ChatMediaItemDto;
import com.smartshop.modules.chat.dto.ChatTargetResponse;
import com.smartshop.modules.chat.dto.ConversationResponse;
import com.smartshop.modules.chat.dto.CreateConversationRequest;
import com.smartshop.modules.chat.dto.MarkReadRequest;
import com.smartshop.modules.chat.dto.MarkReadResponse;
import com.smartshop.modules.chat.dto.MessageResponse;
import com.smartshop.modules.chat.dto.SendMessageRequest;
import com.smartshop.modules.chat.dto.UnreadCountResponse;
import com.smartshop.modules.chat.entity.ChatIdentityType;
import com.smartshop.modules.chat.entity.Conversation;
import com.smartshop.modules.chat.entity.ConversationParticipant;
import com.smartshop.modules.chat.entity.ConversationStatus;
import com.smartshop.modules.chat.entity.Message;
import com.smartshop.modules.chat.entity.MessageSenderIdentityType;
import com.smartshop.modules.chat.entity.MessageType;
import com.smartshop.modules.chat.entity.MessageUserDeletion;
import com.smartshop.modules.chat.repository.ConversationParticipantRepository;
import com.smartshop.modules.chat.repository.ConversationRepository;
import com.smartshop.modules.chat.repository.MessageRepository;
import com.smartshop.modules.chat.repository.MessageUserDeletionRepository;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ChatService {

    public record ConversationOpenResult(ConversationResponse conversation, boolean created) {}

    private record ResolvedOpenSpec(
        ChatIdentityType senderIdentityType,
        ChatIdentityType targetIdentityType,
        Long targetId
    ) {}

    private record ResolvedIdentities(
        ChatIdentityType senderIdentityType,
        User senderUser,
        Store senderStore,
        ChatIdentityType targetIdentityType,
        User targetUser,
        Store targetStore,
        String senderKey,
        String targetKey,
        String pairKey
    ) {}

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final MessageRepository messageRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final MediaLinkService mediaLinkService;
    private final MediaLinkRepository mediaLinkRepository;
    private final MessageUserDeletionRepository messageUserDeletionRepository;
    private final TransactionTemplate requiresNewWriteTx;
    private final TransactionTemplate readOnlyTx;

    public ChatService(
        ConversationRepository conversationRepository,
        ConversationParticipantRepository participantRepository,
        MessageRepository messageRepository,
        StoreRepository storeRepository,
        UserRepository userRepository,
        UserRoleRepository userRoleRepository,
        MediaLinkService mediaLinkService,
        MediaLinkRepository mediaLinkRepository,
        MessageUserDeletionRepository messageUserDeletionRepository,
        PlatformTransactionManager transactionManager
    ) {
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.messageRepository = messageRepository;
        this.storeRepository = storeRepository;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.mediaLinkService = mediaLinkService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.messageUserDeletionRepository = messageUserDeletionRepository;

        this.requiresNewWriteTx = new TransactionTemplate(transactionManager);
        this.requiresNewWriteTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        this.readOnlyTx = new TransactionTemplate(transactionManager);
        this.readOnlyTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.readOnlyTx.setReadOnly(true);
    }

    public ConversationOpenResult openOrCreateConversation(
        Long actorUserId,
        CreateConversationRequest request
    ) {
        return openOrCreateConversation(actorUserId, null, request);
    }

    public ConversationOpenResult openOrCreateConversation(
        Long actorUserId,
        Set<String> actorRoles,
        CreateConversationRequest request
    ) {
        ResolvedOpenSpec spec = normalizeOpenRequest(request);

        ConversationOpenResult preCheck = readOnlyTx.execute(status -> {
            ResolvedIdentities identities = resolveAndValidateIdentities(actorUserId, actorRoles, spec);
            return findExistingByPairKey(identities.pairKey(), actorUserId, false).orElse(null);
        });

        if (preCheck != null) {
            return preCheck;
        }

        String pairKeyForCatch;
        try {
            return requiresNewWriteTx.execute(status -> {
                ResolvedIdentities identities = resolveAndValidateIdentities(actorUserId, actorRoles, spec);
                Optional<ConversationOpenResult> existing = findExistingByPairKey(identities.pairKey(), actorUserId, true);
                if (existing.isPresent()) {
                    return existing.get();
                }

                User legacyCustomer = resolveLegacyCustomer(identities);
                Store legacyStore = resolveLegacyStore(identities);

                Conversation newConv = Conversation.builder()
                    .customer(legacyCustomer)
                    .store(legacyStore)
                    .participantPairKey(identities.pairKey())
                    .status(ConversationStatus.OPEN)
                    .build();
                Conversation savedConv = conversationRepository.saveAndFlush(newConv);

                ConversationParticipant p1 = ConversationParticipant.builder()
                    .conversation(savedConv)
                    .participantSlot(1)
                    .identityType(identities.senderIdentityType())
                    .user(identities.senderUser())
                    .store(identities.senderStore())
                    .participantKey(identities.senderKey())
                    .build();

                ConversationParticipant p2 = ConversationParticipant.builder()
                    .conversation(savedConv)
                    .participantSlot(2)
                    .identityType(identities.targetIdentityType())
                    .user(identities.targetUser())
                    .store(identities.targetStore())
                    .participantKey(identities.targetKey())
                    .build();

                List<ConversationParticipant> savedParticipants = participantRepository.saveAllAndFlush(List.of(p1, p2));
                if (savedParticipants.size() != 2) {
                    throw new BusinessException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "CONVERSATION_PARTICIPANTS_INVALID",
                        "Conversation must have exactly two participants"
                    );
                }

                return new ConversationOpenResult(
                    ConversationResponse.from(savedConv, savedParticipants, actorUserId, null),
                    true
                );
            });
        } catch (DataIntegrityViolationException | CannotAcquireLockException ex) {
            pairKeyForCatch = readOnlyTx.execute(status ->
                resolveAndValidateIdentities(actorUserId, actorRoles, spec).pairKey()
            );
            return requiresNewWriteTx.execute(status -> findExistingByPairKey(pairKeyForCatch, actorUserId, true))
                .orElseThrow(() -> ex);
        }
    }

    @Transactional(readOnly = true)
    public Page<ConversationResponse> getMyConversations(Long userId, Pageable pageable) {
        Pageable effectivePageable = PageRequest.of(
            pageable.getPageNumber(),
            pageable.getPageSize()
        );

        Page<Long> idPage = participantRepository.findMemberConversationIds(userId, effectivePageable);
        if (idPage.isEmpty()) {
            return new PageImpl<>(List.of(), effectivePageable, idPage.getTotalElements());
        }

        List<Long> ids = idPage.getContent();
        Map<Long, Conversation> convMap = conversationRepository.findByIdIn(ids).stream()
            .collect(Collectors.toMap(Conversation::getId, c -> c));

        Map<Long, List<ConversationParticipant>> participantsByConv = participantRepository
            .findWithIdentitiesByConversationIdInOrderByConversationIdAscParticipantSlotAsc(ids)
            .stream()
            .collect(Collectors.groupingBy(p -> p.getConversation().getId()));

        Map<Long, Message> latestMap = findLatestMessageMap(userId, ids);
        Map<Long, Long> unreadCountMap = findUnreadCountMap(userId, ids);

        List<ConversationResponse> content = ids.stream()
            .map(id -> ConversationResponse.from(
                convMap.get(id),
                participantsByConv.getOrDefault(id, List.of()),
                userId,
                latestMap.get(id),
                unreadCountMap.getOrDefault(id, 0L)
            ))
            .toList();

        return new PageImpl<>(content, effectivePageable, idPage.getTotalElements());
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getTotalUnreadCount(Long userId) {
        long total = messageRepository.countTotalUnreadByUserId(userId);
        return UnreadCountResponse.builder()
            .totalUnreadCount(total)
            .build();
    }

    @Transactional
    public MarkReadResponse markConversationAsRead(
        Long userId,
        Long conversationId,
        MarkReadRequest request
    ) {
        findConversationOrThrow(conversationId);
        ConversationParticipant actorParticipant = requireMemberParticipant(conversationId, userId);

        if (actorParticipant.getDeletedAt() != null) {
            return MarkReadResponse.builder()
                .conversationId(conversationId)
                .markedCount(0)
                .readAt(null)
                .build();
        }

        Long maxMessageId = request != null ? request.getLastReadMessageId() : null;
        if (maxMessageId != null) {
            if (maxMessageId <= 0) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_LAST_READ_MESSAGE",
                    "lastReadMessageId must be positive"
                );
            }
            Message targetMessage = messageRepository.findById(maxMessageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
            if (!targetMessage.getConversation().getId().equals(conversationId)) {
                throw new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found");
            }
            if (actorParticipant.getClearedBeforeMessageId() != null
                && maxMessageId <= actorParticipant.getClearedBeforeMessageId()) {
                throw new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found");
            }
            if (messageUserDeletionRepository.existsByMessageIdAndUserId(maxMessageId, userId)) {
                throw new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found");
            }
            if (targetMessage.getMessageType() == MessageType.SYSTEM) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_LAST_READ_MESSAGE",
                    "Cannot use a system message as lastReadMessageId"
                );
            }
            if (targetMessage.getSender().getId().equals(userId)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_LAST_READ_MESSAGE",
                    "Cannot use your own message as lastReadMessageId"
                );
            }
            if (targetMessage.getRecalledAt() != null) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_LAST_READ_MESSAGE",
                    "Cannot use a recalled message as lastReadMessageId"
                );
            }
        }

        LocalDateTime now = LocalDateTime.now();
        int markedCount = messageRepository.markConversationMessagesAsRead(
            conversationId,
            userId,
            now,
            maxMessageId,
            actorParticipant.getClearedBeforeMessageId()
        );

        return MarkReadResponse.builder()
            .conversationId(conversationId)
            .markedCount(markedCount)
            .readAt(markedCount > 0 ? now : null)
            .build();
    }

    @Transactional(readOnly = true)
    public Page<MessageResponse> getConversationMessages(
        Long userId,
        Long conversationId,
        Pageable pageable
    ) {
        findConversationOrThrow(conversationId);
        ConversationParticipant actorParticipant = requireMemberParticipant(conversationId, userId);

        Pageable effectivePageable = pageable.getSort().isUnsorted()
            ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.ASC, "createdAt", "id"))
            : pageable;

        Page<Message> messagePage = messageRepository.findVisibleWithSenderByConversationId(
            conversationId,
            userId,
            actorParticipant.getClearedBeforeMessageId(),
            effectivePageable
        );
        if (messagePage.isEmpty()) {
            return messagePage.map(MessageResponse::from);
        }

        List<Long> nonRecalledMessageIds = messagePage.getContent().stream()
            .filter(msg -> msg.getRecalledAt() == null)
            .map(Message::getId)
            .toList();

        Map<Long, List<ChatMediaItemDto>> mediaByMessageId = nonRecalledMessageIds.isEmpty()
            ? Map.of()
            : mediaLinkRepository
                .findEntityMediaLinksByEntityIds(
                    MediaEntityType.MESSAGE,
                    nonRecalledMessageIds,
                    MediaVisibility.PRIVATE,
                    MediaPurpose.CHAT_MEDIA,
                    MediaStatus.ATTACHED
                )
                .stream()
                .collect(Collectors.groupingBy(
                    MediaLink::getEntityId,
                    Collectors.mapping(ChatMediaItemDto::from, Collectors.toList())
                ));

        return messagePage.map(msg -> MessageResponse.from(
            msg,
            msg.getRecalledAt() != null
                ? List.of()
                : mediaByMessageId.getOrDefault(msg.getId(), List.of())
        ));
    }

    @Transactional
    public MessageResponse sendMessage(
        Long userId,
        Long conversationId,
        SendMessageRequest request
    ) {
        String cleanContent = request != null ? trimToNull(request.getContent()) : null;
        List<Long> mediaIds = request != null && request.getMediaIds() != null
            ? request.getMediaIds()
            : List.of();

        if (cleanContent == null && mediaIds.isEmpty()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_MESSAGE_PAYLOAD",
                "Message must contain text content or at least one media attachment"
            );
        }
        if (mediaIds.size() > 5) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_ATTACHMENT_LIMIT_EXCEEDED",
                "At most 5 media attachments are allowed per message"
            );
        }

        Conversation conversation = conversationRepository.lockByIdForUpdate(conversationId)
            .orElseThrow(() -> new ResourceNotFoundException("CONVERSATION_NOT_FOUND", "Conversation not found"));
        List<ConversationParticipant> lockedParticipants = participantRepository
            .lockByConversationIdOrderBySlotAsc(conversationId);
        ConversationParticipant senderParticipant = validateMemberFromParticipants(lockedParticipants, userId);

        if (conversation.getStatus() != ConversationStatus.OPEN) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CONVERSATION_CLOSED",
                "Cannot send messages to a closed conversation"
            );
        }

        User sender = userRepository.findById(userId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Active user not found"));

        boolean isStoreIdentity = senderParticipant.getIdentityType() == ChatIdentityType.STORE;
        Store senderStore = isStoreIdentity ? senderParticipant.getStore() : null;
        if (isStoreIdentity) {
            if (senderStore == null || senderStore.getDeletedAt() != null) {
                throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "ACCESS_DENIED",
                    "Store identity is no longer available for this conversation"
                );
            }
            if (senderStore.getStatus() != StoreStatus.ACTIVE) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "STORE_NOT_ACTIVE",
                    "Your store must be active to send messages with store identity"
                );
            }
        }

        // Reactivate any participant who previously deleted this conversation, keeping clearedBeforeMessageId intact
        List<ConversationParticipant> reactivated = new ArrayList<>();
        for (ConversationParticipant p : lockedParticipants) {
            if (p.getDeletedAt() != null) {
                p.setDeletedAt(null);
                reactivated.add(p);
            }
        }
        if (!reactivated.isEmpty()) {
            participantRepository.saveAllAndFlush(reactivated);
        }

        Message message = Message.builder()
            .conversation(conversation)
            .sender(sender)
            .senderIdentityType(
                isStoreIdentity ? MessageSenderIdentityType.STORE : MessageSenderIdentityType.USER
            )
            .senderStore(senderStore)
            .content(cleanContent)
            .messageType(MessageType.TEXT)
            .build();

        Message saved = messageRepository.saveAndFlush(message);
        List<ChatMediaItemDto> mediaDtos = List.of();

        if (!mediaIds.isEmpty()) {
            List<MediaAttachItem> attachItems = new ArrayList<>(mediaIds.size());
            for (int i = 0; i < mediaIds.size(); i++) {
                attachItems.add(new MediaAttachItem(mediaIds.get(i), i));
            }
            List<MediaLink> attachedLinks = mediaLinkService.attachMedia(
                userId,
                MediaEntityType.MESSAGE,
                saved.getId(),
                attachItems
            );

            boolean hasImage = attachedLinks.stream()
                .anyMatch(link -> link.getMedia().getMediaType() == MediaType.IMAGE);
            boolean hasVideo = attachedLinks.stream()
                .anyMatch(link -> link.getMedia().getMediaType() == MediaType.VIDEO);
            MessageType resolvedType = (hasImage && hasVideo)
                ? MessageType.MEDIA
                : (hasVideo ? MessageType.VIDEO : MessageType.IMAGE);
            saved.setMessageType(resolvedType);
            saved = messageRepository.saveAndFlush(saved);

            mediaDtos = attachedLinks.stream()
                .map(ChatMediaItemDto::from)
                .toList();
        }

        conversationRepository.touchUpdatedAt(conversationId, LocalDateTime.now());
        return MessageResponse.from(saved, mediaDtos);
    }

    @Transactional
    public void deleteMessageForMe(Long userId, Long conversationId, Long messageId) {
        findConversationOrThrow(conversationId);
        ConversationParticipant actorParticipant = requireMemberParticipant(conversationId, userId);

        Message message = messageRepository.findById(messageId)
            .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));

        if (!message.getConversation().getId().equals(conversationId)
            || (actorParticipant.getClearedBeforeMessageId() != null
                && message.getId() <= actorParticipant.getClearedBeforeMessageId())) {
            throw new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found");
        }

        if (messageUserDeletionRepository.existsByMessageIdAndUserId(messageId, userId)) {
            return;
        }

        userRepository.findById(userId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Active user not found"));

        messageUserDeletionRepository.insertIgnore(messageId, userId, LocalDateTime.now());
    }

    @Transactional
    public MessageResponse recallMessage(Long userId, Long conversationId, Long messageId) {
        conversationRepository.lockByIdForUpdate(conversationId)
            .orElseThrow(() -> new ResourceNotFoundException("CONVERSATION_NOT_FOUND", "Conversation not found"));

        List<ConversationParticipant> lockedParticipants = participantRepository
            .lockByConversationIdOrderBySlotAsc(conversationId);
        ConversationParticipant actorParticipant = validateMemberFromParticipants(lockedParticipants, userId);

        Message message = messageRepository.lockByIdForUpdate(messageId)
            .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));

        if (!message.getConversation().getId().equals(conversationId)
            || (actorParticipant.getClearedBeforeMessageId() != null
                && message.getId() <= actorParticipant.getClearedBeforeMessageId())) {
            throw new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found");
        }

        if (message.getMessageType() == MessageType.SYSTEM) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "CANNOT_RECALL_SYSTEM_MESSAGE",
                "System messages cannot be recalled"
            );
        }

        if (!message.getSender().getId().equals(userId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "Only the original sender can recall this message"
            );
        }

        boolean senderIsStore = message.getSenderIdentityType() == MessageSenderIdentityType.STORE;
        boolean actorIsStore = actorParticipant.getIdentityType() == ChatIdentityType.STORE;
        if (senderIsStore != actorIsStore) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "Sender identity does not match your participant identity in this conversation"
            );
        }
        if (senderIsStore) {
            Long msgStoreId = message.getSenderStore() != null ? message.getSenderStore().getId() : null;
            Long partStoreId = actorParticipant.getStore() != null ? actorParticipant.getStore().getId() : null;
            if (msgStoreId == null || !msgStoreId.equals(partStoreId)) {
                throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "ACCESS_DENIED",
                    "Store identity does not match message sender store"
                );
            }
        }

        if (message.getRecalledAt() != null) {
            return MessageResponse.from(message);
        }

        LocalDateTime now = LocalDateTime.now();
        message.setRecalledAt(now);
        message.setRecalledByUser(actorParticipant.getUser());
        message.setContent(null);
        Message saved = messageRepository.saveAndFlush(message);

        List<MediaLink> links = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.MESSAGE,
            messageId
        );
        if (!links.isEmpty()) {
            List<Long> mediaIds = links.stream()
                .map(link -> link.getMedia().getId())
                .toList();
            mediaLinkService.detachMedia(userId, MediaEntityType.MESSAGE, messageId, mediaIds);
        }

        MessageResponse response = MessageResponse.from(saved);
        conversationRepository.touchUpdatedAt(conversationId, now);
        return response;
    }

    @Transactional
    public void deleteConversation(Long userId, Long conversationId) {
        conversationRepository.lockByIdForUpdate(conversationId)
            .orElseThrow(() -> new ResourceNotFoundException("CONVERSATION_NOT_FOUND", "Conversation not found"));

        List<ConversationParticipant> lockedParticipants = participantRepository
            .lockByConversationIdOrderBySlotAsc(conversationId);
        ConversationParticipant actorParticipant = validateMemberFromParticipants(lockedParticipants, userId);

        if (actorParticipant.getDeletedAt() == null) {
            Long maxMessageId = messageRepository.findMaxIdByConversationId(conversationId).orElse(null);
            actorParticipant.setDeletedAt(LocalDateTime.now());
            actorParticipant.setClearedBeforeMessageId(maxMessageId);
            participantRepository.saveAndFlush(actorParticipant);
        }

        boolean bothDeleted = lockedParticipants.stream().allMatch(p -> p.getDeletedAt() != null);
        if (bothDeleted) {
            List<Long> mediaMessageIds = mediaLinkRepository.findChatMediaMessageIdsByConversationId(conversationId);
            if (!mediaMessageIds.isEmpty()) {
                messageRepository.lockAllByIdInOrderByIdAsc(mediaMessageIds);
                mediaLinkService.detachAllMediaForConversationCleanup(mediaMessageIds);
            }
        }
    }

    @Transactional(readOnly = true)
    public Page<ChatTargetResponse> searchTargets(
        Long actorUserId,
        String keyword,
        String type,
        ChatIdentityType senderIdentityType,
        Pageable pageable
    ) {
        String cleanKeyword = trimToNull(keyword);
        String cleanType = type == null || type.isBlank() ? "ALL" : type.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("ALL", "USER", "STORE").contains(cleanType)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_TARGET_TYPE", "Target type must be ALL, USER, or STORE");
        }

        ChatIdentityType effectiveSenderType = senderIdentityType != null ? senderIdentityType : ChatIdentityType.USER;
        Long excludeStoreId = null;
        if (effectiveSenderType == ChatIdentityType.STORE) {
            Store ownStore = storeRepository.findByUserId(actorUserId)
                .filter(s -> s.getDeletedAt() == null && s.getStatus() == StoreStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "STORE_IDENTITY_FORBIDDEN",
                    "You do not own an active store"
                ));
            excludeStoreId = ownStore.getId();
        }

        int size = Math.min(Math.max(1, pageable.getPageSize()), 30);
        int page = Math.max(0, pageable.getPageNumber());
        int fetchLimit = (page + 1) * size;
        Pageable fetchPageable = PageRequest.of(0, fetchLimit);

        List<ChatTargetResponse> combined = new ArrayList<>();

        if ("ALL".equals(cleanType) || "STORE".equals(cleanType)) {
            List<Store> stores = storeRepository.searchActiveChatTargets(
                cleanKeyword,
                actorUserId,
                excludeStoreId,
                fetchPageable
            );
            for (Store store : stores) {
                combined.add(ChatTargetResponse.builder()
                    .identityType(ChatIdentityType.STORE)
                    .targetId(store.getId())
                    .displayName(store.getStoreName())
                    .avatarUrl(store.getLogoUrl())
                    .identityLabel("Cửa hàng")
                    .roleLabel("Người bán")
                    .build());
            }
        }

        if ("ALL".equals(cleanType) || "USER".equals(cleanType)) {
            List<User> users = userRepository.searchActiveChatTargets(
                cleanKeyword,
                actorUserId,
                fetchPageable
            );
            Map<Long, List<String>> rolesByUserId = loadRolesByUserIds(users.stream().map(User::getId).toList());
            for (User user : users) {
                combined.add(ChatTargetResponse.builder()
                    .identityType(ChatIdentityType.USER)
                    .targetId(user.getId())
                    .displayName(user.getFullName())
                    .avatarUrl(user.getAvatarUrl())
                    .identityLabel("Cá nhân")
                    .roleLabel(resolveAccountRoleLabel(rolesByUserId.getOrDefault(user.getId(), List.of())))
                    .build());
            }
        }

        combined.sort(Comparator.comparing(
            ChatTargetResponse::getDisplayName,
            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
        ));

        int fromIndex = Math.min(page * size, combined.size());
        int toIndex = Math.min(fromIndex + size, combined.size());
        List<ChatTargetResponse> slice = combined.subList(fromIndex, toIndex);
        return new PageImpl<>(slice, PageRequest.of(page, size), combined.size());
    }

    private ResolvedOpenSpec normalizeOpenRequest(CreateConversationRequest request) {
        if (request == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_CHAT_REQUEST", "Request body is required");
        }
        boolean hasNewFields = request.getSenderIdentityType() != null
            || request.getTargetIdentityType() != null
            || request.getTargetId() != null;

        if (!hasNewFields && request.getStoreId() != null) {
            return new ResolvedOpenSpec(ChatIdentityType.USER, ChatIdentityType.STORE, request.getStoreId());
        }
        if (request.getSenderIdentityType() == null
            || request.getTargetIdentityType() == null
            || request.getTargetId() == null) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_CHAT_REQUEST",
                "senderIdentityType, targetIdentityType, and targetId are required"
            );
        }
        return new ResolvedOpenSpec(
            request.getSenderIdentityType(),
            request.getTargetIdentityType(),
            request.getTargetId()
        );
    }

    private ResolvedIdentities resolveAndValidateIdentities(
        Long actorUserId,
        Set<String> actorRoles,
        ResolvedOpenSpec spec
    ) {
        User actorUser = userRepository.findById(actorUserId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Active user not found"));

        Store senderStore = null;
        if (spec.senderIdentityType() == ChatIdentityType.STORE) {
            Set<String> effectiveRoles = actorRoles != null
                ? actorRoles
                : userRoleRepository.findWithRoleByUserId(actorUserId).stream()
                    .map(ur -> ur.getRole().getName())
                    .collect(Collectors.toSet());

            if (!effectiveRoles.contains("SELLER")) {
                throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "STORE_IDENTITY_FORBIDDEN",
                    "Only seller accounts can message with a store identity"
                );
            }

            Store ownStore = storeRepository.findByUserId(actorUserId)
                .filter(s -> s.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));

            if (ownStore.getStatus() != StoreStatus.ACTIVE) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "STORE_NOT_ACTIVE",
                    "Your store must be active to message as a store"
                );
            }
            senderStore = ownStore;
        }

        User targetUser;
        Store targetStore = null;
        if (spec.targetIdentityType() == ChatIdentityType.USER) {
            targetUser = userRepository.findById(spec.targetId())
                .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Active target user not found"));
        } else {
            targetStore = storeRepository.findByIdAndStatusAndDeletedAtIsNull(spec.targetId(), StoreStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Active store not found"));
            targetUser = targetStore.getUser();
            if (targetUser == null || targetUser.getDeletedAt() != null || targetUser.getStatus() != UserStatus.ACTIVE) {
                throw new ResourceNotFoundException("STORE_NOT_FOUND", "Active store owner not found");
            }
        }

        // Prevent all forms of self-chat
        if (spec.senderIdentityType() == ChatIdentityType.USER
            && spec.targetIdentityType() == ChatIdentityType.USER
            && actorUser.getId().equals(targetUser.getId())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CANNOT_CHAT_SELF",
                "Cannot start a conversation with yourself"
            );
        }
        if (spec.senderIdentityType() == ChatIdentityType.STORE
            && spec.targetIdentityType() == ChatIdentityType.STORE
            && senderStore.getId().equals(targetStore.getId())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CANNOT_CHAT_SELF",
                "Cannot start a conversation with your own store"
            );
        }
        if (spec.senderIdentityType() == ChatIdentityType.USER
            && spec.targetIdentityType() == ChatIdentityType.STORE
            && targetStore.getUser().getId().equals(actorUser.getId())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CANNOT_CHAT_OWN_STORE",
                "Cannot start a conversation with your own store"
            );
        }
        if (spec.senderIdentityType() == ChatIdentityType.STORE
            && spec.targetIdentityType() == ChatIdentityType.USER
            && senderStore.getUser().getId().equals(targetUser.getId())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CANNOT_CHAT_OWN_STORE",
                "Cannot start a conversation between your store and your personal account"
            );
        }

        String senderKey = ConversationParticipant.buildParticipantKey(
            spec.senderIdentityType(),
            actorUser.getId(),
            senderStore != null ? senderStore.getId() : null
        );
        String targetKey = ConversationParticipant.buildParticipantKey(
            spec.targetIdentityType(),
            targetUser.getId(),
            targetStore != null ? targetStore.getId() : null
        );
        String pairKey = Conversation.buildParticipantPairKey(senderKey, targetKey);

        return new ResolvedIdentities(
            spec.senderIdentityType(),
            actorUser,
            senderStore,
            spec.targetIdentityType(),
            targetUser,
            targetStore,
            senderKey,
            targetKey,
            pairKey
        );
    }

    private Optional<ConversationOpenResult> findExistingByPairKey(
        String pairKey,
        Long actorUserId,
        boolean reactivateIfDeleted
    ) {
        if (!reactivateIfDeleted) {
            return conversationRepository.findByParticipantPairKey(pairKey)
                .flatMap(conv -> {
                    List<ConversationParticipant> participants = participantRepository
                        .findWithIdentitiesByConversationIdOrderByParticipantSlotAsc(conv.getId());
                    for (ConversationParticipant p : participants) {
                        if (p.getUser().getId().equals(actorUserId) && p.getDeletedAt() != null) {
                            return Optional.empty();
                        }
                    }
                    Message lastMsg = findLatestMessageMap(actorUserId, List.of(conv.getId())).get(conv.getId());
                    return Optional.of(new ConversationOpenResult(
                        ConversationResponse.from(conv, participants, actorUserId, lastMsg),
                        false
                    ));
                });
        }

        return conversationRepository.findByParticipantPairKey(pairKey)
            .map(existing -> {
                Conversation conv = conversationRepository.lockByIdForUpdate(existing.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("CONVERSATION_NOT_FOUND", "Conversation not found"));
                List<ConversationParticipant> lockedParticipants = participantRepository
                    .lockByConversationIdOrderBySlotAsc(conv.getId());
                ConversationParticipant actorParticipant = validateMemberFromParticipants(lockedParticipants, actorUserId);

                if (actorParticipant.getDeletedAt() != null) {
                    actorParticipant.setDeletedAt(null);
                    participantRepository.saveAndFlush(actorParticipant);
                }

                List<ConversationParticipant> hydratedParticipants = participantRepository
                    .findWithIdentitiesByConversationIdOrderByParticipantSlotAsc(conv.getId());
                Message lastMsg = findLatestMessageMap(actorUserId, List.of(conv.getId())).get(conv.getId());
                return new ConversationOpenResult(
                    ConversationResponse.from(conv, hydratedParticipants, actorUserId, lastMsg),
                    false
                );
            });
    }

    private User resolveLegacyCustomer(ResolvedIdentities identities) {
        if (identities.senderIdentityType() == ChatIdentityType.USER
            && identities.targetIdentityType() == ChatIdentityType.STORE) {
            return identities.senderUser();
        }
        if (identities.senderIdentityType() == ChatIdentityType.STORE
            && identities.targetIdentityType() == ChatIdentityType.USER) {
            return identities.targetUser();
        }
        return null;
    }

    private Store resolveLegacyStore(ResolvedIdentities identities) {
        if (identities.senderIdentityType() == ChatIdentityType.USER
            && identities.targetIdentityType() == ChatIdentityType.STORE) {
            return identities.targetStore();
        }
        if (identities.senderIdentityType() == ChatIdentityType.STORE
            && identities.targetIdentityType() == ChatIdentityType.USER) {
            return identities.senderStore();
        }
        return null;
    }

    private Conversation findConversationOrThrow(Long conversationId) {
        return conversationRepository.findById(conversationId)
            .orElseThrow(() -> new ResourceNotFoundException("CONVERSATION_NOT_FOUND", "Conversation not found"));
    }

    private ConversationParticipant requireMemberParticipant(Long conversationId, Long userId) {
        List<ConversationParticipant> participants = participantRepository
            .findWithIdentitiesByConversationIdOrderByParticipantSlotAsc(conversationId);
        return validateMemberFromParticipants(participants, userId);
    }

    private ConversationParticipant validateMemberFromParticipants(
        List<ConversationParticipant> participants,
        Long userId
    ) {
        if (participants.size() != 2) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CONVERSATION_PARTICIPANTS_INVALID",
                "Conversation participant state is invalid"
            );
        }

        for (ConversationParticipant participant : participants) {
            if (participant.getUser().getId().equals(userId)) {
                if (participant.getIdentityType() == ChatIdentityType.STORE) {
                    Store store = participant.getStore();
                    if (store == null || store.getDeletedAt() != null) {
                        throw new BusinessException(
                            HttpStatus.FORBIDDEN,
                            "ACCESS_DENIED",
                            "Store is no longer available for this conversation"
                        );
                    }
                }
                return participant;
            }
        }

        throw new BusinessException(
            HttpStatus.FORBIDDEN,
            "ACCESS_DENIED",
            "You are not a member of this conversation"
        );
    }

    private Map<Long, Message> findLatestMessageMap(Long userId, List<Long> conversationIds) {
        if (conversationIds == null || conversationIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return messageRepository.findLatestVisibleByConversationIdIn(userId, conversationIds)
            .stream()
            .collect(Collectors.toMap(m -> m.getConversation().getId(), m -> m, (a, b) -> a));
    }

    private Map<Long, Long> findUnreadCountMap(Long userId, List<Long> conversationIds) {
        if (conversationIds == null || conversationIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : messageRepository.countUnreadByConversationIdIn(userId, conversationIds)) {
            Long convId = (Long) row[0];
            Long count = ((Number) row[1]).longValue();
            counts.put(convId, count);
        }
        return counts;
    }

    private Map<Long, List<String>> loadRolesByUserIds(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<String>> roles = new HashMap<>();
        for (UserRole ur : userRoleRepository.findWithRoleByUserIdIn(userIds)) {
            roles.computeIfAbsent(ur.getId().getUserId(), k -> new ArrayList<>())
                .add(ur.getRole().getName());
        }
        return roles;
    }

    private String resolveAccountRoleLabel(List<String> roleNames) {
        if (roleNames.contains("ADMIN")) {
            return "Quản trị viên";
        }
        if (roleNames.contains("SELLER")) {
            return "Người bán";
        }
        return "Khách hàng";
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

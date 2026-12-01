package com.smartshop.modules.media.service;

import com.smartshop.modules.media.config.MediaUploadProperties;
import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.storage.MediaStorageException;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.media.storage.StoragePutRequest;
import com.smartshop.modules.media.storage.StoragePutResult;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaServiceCleanupFailSafeTest {

    @Mock
    private StorageProvider storageProvider;

    @Mock
    private MediaFileRepository mediaFileRepository;

    @Mock
    private MediaDeleteOutboxRepository outboxRepository;

    @Mock
    private UserRepository userRepository;

    private MediaService mediaService;
    private User owner;
    private byte[] jpegBytes;

    @BeforeEach
    void setUp() {
        MediaUploadProperties props = new MediaUploadProperties();
        MediaValidationService validationService = new MediaValidationService(props);
        TransactionTemplate txTemplate = new InlineTransactionTemplate();
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));

        mediaService = new MediaService(
            validationService,
            props,
            storageProvider,
            mediaFileRepository,
            outboxRepository,
            userRepository,
            txTemplate,
            fixedClock
        );

        owner = User.builder().id(1L).email("u@smartshop.local").fullName("User").passwordHash("x").build();
        jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x01, 0x02};

        when(userRepository.lockByIdForUpdate(1L)).thenReturn(Optional.of(owner));
        when(mediaFileRepository.countByOwnerIdAndStatusIn(anyLong(), any())).thenReturn(0L);
        when(mediaFileRepository.sumSizeBytesByOwnerIdAndStatusIn(anyLong(), any())).thenReturn(0L);
        when(mediaFileRepository.save(any(MediaFile.class))).thenAnswer(inv -> {
            MediaFile mf = inv.getArgument(0);
            mf.setId(42L);
            return mf;
        });
    }

    @Test
    void persistsOutboxBeforeCallingR2DeleteSoCrashBeforeR2IsRecoverable() {
        when(storageProvider.putObject(any(StoragePutRequest.class)))
            .thenThrow(new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_UPLOAD_FAILED", "R2 timeout"));
        when(mediaFileRepository.markPendingDeleteIfUploading(anyLong(), anyString(), any())).thenReturn(1);
        when(mediaFileRepository.getReferenceById(42L)).thenReturn(MediaFile.builder().id(42L).build());
        when(outboxRepository.existsByMediaId(42L)).thenReturn(false);
        when(outboxRepository.save(any(MediaDeleteOutbox.class))).thenAnswer(inv -> {
            MediaDeleteOutbox ob = inv.getArgument(0);
            assertThat(ob.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
            ob.setId(77L);
            return ob;
        });

        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", jpegBytes);
        assertThatThrownBy(() -> mediaService.uploadMedia(1L, file, MediaPurpose.PRODUCT_IMAGE))
            .isInstanceOf(MediaStorageException.class);

        InOrder order = inOrder(mediaFileRepository, outboxRepository, storageProvider);
        order.verify(mediaFileRepository).markPendingDeleteIfUploading(anyLong(), anyString(), any());
        order.verify(outboxRepository).save(any(MediaDeleteOutbox.class));
        order.verify(storageProvider).deleteObject(any(), anyString());
        order.verify(outboxRepository).markDoneIfPending(anyLong(), any());
    }

    @Test
    void skipsR2DeleteFailClosedWhenClaimOrOutboxPersistenceFails() {
        when(storageProvider.putObject(any(StoragePutRequest.class))).thenAnswer(inv -> {
            StoragePutRequest req = inv.getArgument(0);
            req.getInputStream().readAllBytes();
            return new StoragePutResult("smartshop-public", req.getStorageKey(), "\"etag\"");
        });
        when(mediaFileRepository.markPendingAttachIfUploading(anyLong(), anyString(), anyString(), anyLong(), anyString(), any(), any()))
            .thenThrow(new DataAccessResourceFailureException("DB down in Phase 2"));
        when(mediaFileRepository.markPendingDeleteIfUploading(anyLong(), anyString(), any())).thenReturn(1);
        when(mediaFileRepository.getReferenceById(42L)).thenReturn(MediaFile.builder().id(42L).build());
        when(outboxRepository.existsByMediaId(42L)).thenReturn(false);
        when(outboxRepository.save(any(MediaDeleteOutbox.class)))
            .thenThrow(new DataAccessResourceFailureException("Outbox insert failed"));

        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", jpegBytes);
        assertThatThrownBy(() -> mediaService.uploadMedia(1L, file, MediaPurpose.PRODUCT_IMAGE))
            .isInstanceOf(DataAccessResourceFailureException.class)
            .satisfies(ex -> assertThat(ex.getSuppressed()).hasSize(1));

        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void cleanupAfterTransferFailureDoesNotDeleteAttachedOrRetainedMedia() {
        for (MediaStatus protectedStatus : new MediaStatus[]{MediaStatus.ATTACHED, MediaStatus.RETAINED}) {
            when(storageProvider.putObject(any(StoragePutRequest.class)))
                .thenThrow(new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_UPLOAD_FAILED", "R2 timeout"));
            when(mediaFileRepository.markPendingDeleteIfUploading(anyLong(), anyString(), any())).thenReturn(0);
            when(mediaFileRepository.findById(42L)).thenReturn(Optional.of(MediaFile.builder()
                .id(42L)
                .owner(owner)
                .visibility(MediaVisibility.PUBLIC)
                .purpose(MediaPurpose.PRODUCT_IMAGE)
                .mediaType(MediaType.IMAGE)
                .storageKey("public/product-image/x.jpg")
                .originalFilename("a.jpg")
                .mimeType("image/jpeg")
                .sizeBytes(6L)
                .status(protectedStatus)
                .build()));

            MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", jpegBytes);
            assertThatThrownBy(() -> mediaService.uploadMedia(1L, file, MediaPurpose.PRODUCT_IMAGE))
                .isInstanceOf(MediaStorageException.class);

            verify(storageProvider, never()).deleteObject(any(), anyString());
            verify(mediaFileRepository, never()).markDeletedIfPendingDelete(anyLong(), any());
            verify(outboxRepository, never()).save(any());
        }
    }

    @Test
    void leavesRecoverablePendingOutboxWhenDbFinalizationFailsAfterSuccessfulR2Delete() {
        when(storageProvider.putObject(any(StoragePutRequest.class))).thenAnswer(inv -> {
            StoragePutRequest req = inv.getArgument(0);
            req.getInputStream().readAllBytes();
            return new StoragePutResult("smartshop-public", req.getStorageKey(), "\"etag\"");
        });
        when(mediaFileRepository.markPendingAttachIfUploading(anyLong(), anyString(), anyString(), anyLong(), anyString(), any(), any()))
            .thenReturn(0);
        when(mediaFileRepository.markPendingDeleteIfUploading(anyLong(), anyString(), any())).thenReturn(1);
        when(mediaFileRepository.getReferenceById(42L)).thenReturn(MediaFile.builder().id(42L).build());
        when(outboxRepository.existsByMediaId(42L)).thenReturn(false);
        when(outboxRepository.save(any(MediaDeleteOutbox.class))).thenAnswer(inv -> {
            MediaDeleteOutbox ob = inv.getArgument(0);
            ob.setId(88L);
            return ob;
        });
        when(mediaFileRepository.markDeletedIfPendingDelete(anyLong(), any()))
            .thenThrow(new DataAccessResourceFailureException("DB write failed after R2 delete"));

        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", jpegBytes);
        assertThatThrownBy(() -> mediaService.uploadMedia(1L, file, MediaPurpose.PRODUCT_IMAGE))
            .satisfies(ex -> {
                assertThat(ex).hasMessageContaining("UPLOADING");
                assertThat(ex.getSuppressed()).hasSize(1);
                assertThat(ex.getSuppressed()[0]).isInstanceOf(DataAccessResourceFailureException.class);
            });

        verify(outboxRepository).save(any(MediaDeleteOutbox.class));
        verify(storageProvider).deleteObject(any(), anyString());
        verify(outboxRepository, never()).markDoneIfPending(anyLong(), any());
    }

    private static final class InlineTransactionTemplate extends TransactionTemplate {
        @Override
        public <T> T execute(TransactionCallback<T> action) {
            return action.doInTransaction(org.mockito.Mockito.mock(TransactionStatus.class));
        }

        @Override
        public void executeWithoutResult(Consumer<TransactionStatus> action) {
            action.accept(org.mockito.Mockito.mock(TransactionStatus.class));
        }
    }
}

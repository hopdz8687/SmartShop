package com.smartshop.modules.media;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.storage.MediaStorageException;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.media.storage.StoragePutRequest;
import com.smartshop.modules.media.storage.StoragePutResult;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MediaUploadIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @MockitoSpyBean
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private User testUser;
    private String bearerToken;

    @BeforeEach
    void setUp() {
        Role customerRole = roleRepository.findByName("CUSTOMER")
            .orElseGet(() -> roleRepository.save(Role.builder().name("CUSTOMER").description("Customer").build()));

        testUser = userRepository.save(User.builder()
            .email("media-upload-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Media Upload Tester")
            .status(UserStatus.ACTIVE)
            .build());

        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(testUser.getId(), customerRole.getId()))
            .user(testUser)
            .role(customerRole)
            .build());

        bearerToken = "Bearer " + jwtService.generateToken(testUser.getId(), testUser.getEmail(), java.util.List.of("CUSTOMER"));

        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.vn/" + inv.getArgument(0, String.class));
    }

    @Test
    void uploadValidImageSucceedsWithoutActiveDbTransactionDuringStorageCall() throws Exception {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x01, 0x02, 0x03, 0x04};
        String expectedSha = sha256(jpegBytes);

        AtomicBoolean txActiveDuringPut = new AtomicBoolean(true);
        when(storageProvider.putObject(any(StoragePutRequest.class))).thenAnswer(inv -> {
            txActiveDuringPut.set(TransactionSynchronizationManager.isActualTransactionActive());
            StoragePutRequest req = inv.getArgument(0);
            req.getInputStream().readAllBytes();
            return new StoragePutResult("smartshop-public", req.getStorageKey(), "\"etag-img\"");
        });

        MockMultipartFile file = new MockMultipartFile("file", "../avatar.jpg", "image/jpeg", jpegBytes);

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(file)
                .param("purpose", MediaPurpose.USER_AVATAR.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.visibility").value("PUBLIC"))
            .andExpect(jsonPath("$.data.purpose").value("USER_AVATAR"))
            .andExpect(jsonPath("$.data.mediaType").value("IMAGE"))
            .andExpect(jsonPath("$.data.mimeType").value("image/jpeg"))
            .andExpect(jsonPath("$.data.sizeBytes").value(jpegBytes.length))
            .andExpect(jsonPath("$.data.checksumSha256").value(expectedSha))
            .andExpect(jsonPath("$.data.status").value("PENDING_ATTACH"))
            .andExpect(jsonPath("$.data.publicUrl").isNotEmpty());

        assertThat(txActiveDuringPut.get()).isFalse();
    }

    @Test
    void uploadValidVideoSucceedsForPrivateReturnEvidence() throws Exception {
        byte[] mp4Bytes = new byte[]{0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0x01, 0x02};
        when(storageProvider.putObject(any(StoragePutRequest.class))).thenAnswer(inv -> {
            StoragePutRequest req = inv.getArgument(0);
            req.getInputStream().readAllBytes();
            return new StoragePutResult("smartshop-private", req.getStorageKey(), "\"etag-vid\"");
        });

        MockMultipartFile file = new MockMultipartFile("file", "unbox.mp4", "video/mp4", mp4Bytes);

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(file)
                .param("purpose", MediaPurpose.RETURN_EVIDENCE.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.visibility").value("PRIVATE"))
            .andExpect(jsonPath("$.data.mediaType").value("VIDEO"))
            .andExpect(jsonPath("$.data.mimeType").value("video/mp4"))
            .andExpect(jsonPath("$.data.status").value("PENDING_ATTACH"))
            .andExpect(jsonPath("$.data.publicUrl").doesNotExist());
    }

    @Test
    void rejectsUnauthenticatedEmptyUnsupportedMimeMismatchAndOversize() throws Exception {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x01};
        MockMultipartFile validFile = new MockMultipartFile("file", "ok.jpg", "image/jpeg", jpegBytes);

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(validFile)
                .param("purpose", MediaPurpose.USER_AVATAR.name()))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]))
                .param("purpose", MediaPurpose.USER_AVATAR.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_EMPTY_FILE"));

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "bad.txt", "text/plain", "abc".getBytes()))
                .param("purpose", MediaPurpose.USER_AVATAR.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_UNSUPPORTED_FORMAT"));

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "spoof.png", "image/png", jpegBytes))
                .param("purpose", MediaPurpose.USER_AVATAR.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_MIME_MISMATCH"));

        byte[] over5Mb = new byte[5_242_881];
        over5Mb[0] = (byte) 0xFF;
        over5Mb[1] = (byte) 0xD8;
        over5Mb[2] = (byte) 0xFF;
        over5Mb[3] = (byte) 0xE0;
        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "huge.jpg", "image/jpeg", over5Mb))
                .param("purpose", MediaPurpose.PRODUCT_IMAGE.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_FILE_TOO_LARGE"));

        verify(storageProvider, never()).putObject(any());
    }

    @Test
    void rejectsWhenUserExceedsTempFileCountOrBytesQuota() throws Exception {
        for (int i = 0; i < 20; i++) {
            mediaFileRepository.save(MediaFile.builder()
                .owner(testUser)
                .storageProvider(StorageProviderType.CLOUDFLARE_R2)
                .visibility(MediaVisibility.PUBLIC)
                .purpose(MediaPurpose.PRODUCT_IMAGE)
                .mediaType(MediaType.IMAGE)
                .storageKey("public/quota-count-" + UUID.randomUUID() + ".jpg")
                .originalFilename("q.jpg")
                .mimeType("image/jpeg")
                .sizeBytes(1024L)
                .snapshotProtected(false)
                .status(MediaStatus.PENDING_ATTACH)
                .expiresAt(LocalDateTime.now().plusHours(24))
                .build());
        }

        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x01};
        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "21st.jpg", "image/jpeg", jpegBytes))
                .param("purpose", MediaPurpose.PRODUCT_IMAGE.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_QUOTA_EXCEEDED"));

        User byteQuotaUser = userRepository.save(User.builder()
            .email("media-bytes-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Byte Quota Tester")
            .status(UserStatus.ACTIVE)
            .build());
        Role customerRole = roleRepository.findByName("CUSTOMER").orElseThrow();
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(byteQuotaUser.getId(), customerRole.getId()))
            .user(byteQuotaUser)
            .role(customerRole)
            .build());
        mediaFileRepository.save(MediaFile.builder()
            .owner(byteQuotaUser)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(MediaPurpose.PRODUCT_IMAGE)
            .mediaType(MediaType.VIDEO)
            .storageKey("public/quota-bytes-" + UUID.randomUUID() + ".mp4")
            .originalFilename("big.mp4")
            .mimeType("video/mp4")
            .sizeBytes(157_286_400L)
            .snapshotProtected(false)
            .status(MediaStatus.UPLOADING)
            .uploadToken("tok-" + UUID.randomUUID())
            .expiresAt(LocalDateTime.now().plusMinutes(15))
            .build());
        String byteToken = "Bearer " + jwtService.generateToken(
            byteQuotaUser.getId(), byteQuotaUser.getEmail(), java.util.List.of("CUSTOMER")
        );

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "extra.jpg", "image/jpeg", jpegBytes))
                .param("purpose", MediaPurpose.PRODUCT_IMAGE.name())
                .header("Authorization", byteToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_QUOTA_EXCEEDED"));
    }

    @Test
    void handlesR2UploadFailureSafelyWithoutLeavingUploadingRecord() throws Exception {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x01};
        when(storageProvider.putObject(any(StoragePutRequest.class)))
            .thenThrow(new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_UPLOAD_FAILED", "R2 down"));

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "fail.jpg", "image/jpeg", jpegBytes))
                .param("purpose", MediaPurpose.USER_AVATAR.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isBadGateway())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_STORAGE_UPLOAD_FAILED"));

        verify(storageProvider).deleteObject(eq(MediaVisibility.PUBLIC), anyString());

        long uploadingCount = mediaFileRepository.countByOwnerIdAndStatusIn(
            testUser.getId(),
            java.util.List.of(MediaStatus.UPLOADING)
        );
        assertThat(uploadingCount).isZero();

        long pendingDeleteCount = mediaFileRepository.countByOwnerIdAndStatusIn(
            testUser.getId(),
            java.util.List.of(MediaStatus.PENDING_DELETE)
        );
        assertThat(pendingDeleteCount).isZero();

        MediaFile saved = mediaFileRepository.findAll().stream()
            .filter(m -> m.getOwner().getId().equals(testUser.getId()))
            .findFirst()
            .orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(MediaStatus.DELETED);
        assertThat(saved.getDeletedAt()).isNotNull();
        MediaDeleteOutbox outbox = outboxRepository.findByMediaId(saved.getId()).orElseThrow();
        assertThat(outbox.getStatus()).isEqualTo(MediaDeleteOutboxStatus.DONE);
    }

    @Test
    void rollsBackCleanupClaimWhenOutboxPersistenceFailsAndNeverCallsR2Delete() throws Exception {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x09, 0x0A};
        AtomicReference<String> capturedKey = new AtomicReference<>();

        doAnswer(inv -> {
            StoragePutRequest req = inv.getArgument(0);
            capturedKey.set(req.getStorageKey());
            throw new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_UPLOAD_FAILED", "Simulated R2 failure");
        }).when(storageProvider).putObject(any(StoragePutRequest.class));

        doThrow(new DataAccessResourceFailureException("Simulated outbox persistence failure"))
            .when(outboxRepository).save(any(MediaDeleteOutbox.class));

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "rollback.jpg", "image/jpeg", jpegBytes))
                .param("purpose", MediaPurpose.USER_AVATAR.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isBadGateway())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_STORAGE_UPLOAD_FAILED"));

        verify(outboxRepository).save(any(MediaDeleteOutbox.class));
        verify(storageProvider, never()).deleteObject(any(), anyString());

        String storageKey = capturedKey.get();
        assertThat(storageKey).isNotBlank();
        MediaFile persisted = mediaFileRepository.findByStorageKey(storageKey).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(MediaStatus.UPLOADING);
        assertThat(persisted.getUploadToken()).isNotBlank();
        assertThat(outboxRepository.existsByMediaId(persisted.getId())).isFalse();
    }

    @Test
    void rejectsVideoForImageOnlyPurposesAndInvalidOrMissingPurposeParamsWith400() throws Exception {
        byte[] mp4Bytes = new byte[]{0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0x01};
        MockMultipartFile video = new MockMultipartFile("file", "clip.mp4", "video/mp4", mp4Bytes);

        for (MediaPurpose imageOnly : new MediaPurpose[]{
            MediaPurpose.USER_AVATAR,
            MediaPurpose.STORE_LOGO,
            MediaPurpose.PRODUCT_IMAGE
        }) {
            mockMvc.perform(multipart("/api/v1/media/upload")
                    .file(video)
                    .param("purpose", imageOnly.name())
                    .header("Authorization", bearerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_TYPE_MISMATCH"));
        }

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(video)
                .param("purpose", "UNKNOWN_PURPOSE")
                .header("Authorization", bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST_PARAMETER"));

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(video)
                .header("Authorization", bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MISSING_REQUEST_PARAMETER"));

        verify(storageProvider, never()).putObject(any());
    }

    @Test
    void doesNotDeleteAttachedOrRetainedMediaWhenPhase2EncountersBusinessState() throws Exception {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x07, 0x08};

        for (MediaStatus protectedStatus : new MediaStatus[]{MediaStatus.ATTACHED, MediaStatus.RETAINED}) {
            doAnswer(inv -> {
                StoragePutRequest req = inv.getArgument(0);
                req.getInputStream().readAllBytes();
                MediaFile record = mediaFileRepository.findByStorageKey(req.getStorageKey()).orElseThrow();
                record.setStatus(protectedStatus);
                record.setUploadToken(null);
                mediaFileRepository.saveAndFlush(record);
                return new StoragePutResult("smartshop-public", req.getStorageKey(), "\"etag-prot\"");
            }).when(storageProvider).putObject(any(StoragePutRequest.class));

            mockMvc.perform(multipart("/api/v1/media/upload")
                    .file(new MockMultipartFile("file", "prot.jpg", "image/jpeg", jpegBytes))
                    .param("purpose", MediaPurpose.PRODUCT_IMAGE.name())
                    .header("Authorization", bearerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("MEDIA_UPLOAD_STATE_CONFLICT"));

            verify(storageProvider, never()).deleteObject(any(), anyString());

            MediaFile saved = mediaFileRepository.findAll().stream()
                .filter(m -> m.getOwner().getId().equals(testUser.getId()) && m.getStatus() == protectedStatus)
                .findFirst()
                .orElseThrow();
            assertThat(outboxRepository.existsByMediaId(saved.getId())).isFalse();
        }
    }

    @Test
    void handlesPhase2ConflictByBestEffortDeletingR2ObjectAndEnqueuingOutboxIfDeleteFails() throws Exception {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x05, 0x06};

        doAnswer(inv -> {
            StoragePutRequest req = inv.getArgument(0);
            req.getInputStream().readAllBytes();
            // Simulate concurrent cleanup/expiration changing status before Phase 2 commits
            MediaFile record = mediaFileRepository.findByStorageKey(req.getStorageKey()).orElseThrow();
            record.setStatus(MediaStatus.PENDING_DELETE);
            record.setUploadToken(null);
            mediaFileRepository.saveAndFlush(record);
            return new StoragePutResult("smartshop-public", req.getStorageKey(), "\"etag-race\"");
        }).when(storageProvider).putObject(any(StoragePutRequest.class));

        doThrow(new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_DELETE_FAILED", "R2 delete timeout"))
            .when(storageProvider).deleteObject(eq(MediaVisibility.PUBLIC), anyString());

        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "race.jpg", "image/jpeg", jpegBytes))
                .param("purpose", MediaPurpose.PRODUCT_IMAGE.name())
                .header("Authorization", bearerToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_UPLOAD_STATE_CONFLICT"));

        verify(storageProvider).deleteObject(eq(MediaVisibility.PUBLIC), anyString());

        MediaFile saved = mediaFileRepository.findAll().stream()
            .filter(m -> m.getOwner().getId().equals(testUser.getId()))
            .findFirst()
            .orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        MediaDeleteOutbox outbox = outboxRepository.findByMediaId(saved.getId()).orElseThrow();
        assertThat(outbox.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
    }

    private static String sha256(byte[] data) throws Exception {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(data));
        } catch (Exception ex) {
            throw new IOException(ex);
        }
    }
}

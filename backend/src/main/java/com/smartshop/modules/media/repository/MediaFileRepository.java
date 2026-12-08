package com.smartshop.modules.media.repository;

import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MediaFileRepository extends JpaRepository<MediaFile, Long> {

    Optional<MediaFile> findByStorageKey(String storageKey);

    List<MediaFile> findByStorageKeyIn(Collection<String> storageKeys);

    @Query(
        value = "SELECT * FROM media_files WHERE id IN (:ids) ORDER BY id ASC FOR UPDATE",
        nativeQuery = true
    )
    List<MediaFile> findAllByIdInForUpdateOrderByIdAsc(@Param("ids") Collection<Long> ids);

    long countByOwnerIdAndStatusIn(Long ownerId, Collection<MediaStatus> statuses);

    @Query("SELECT COALESCE(SUM(m.sizeBytes), 0) FROM MediaFile m WHERE m.owner.id = :ownerId AND m.status IN :statuses")
    long sumSizeBytesByOwnerIdAndStatusIn(
        @Param("ownerId") Long ownerId,
        @Param("statuses") Collection<MediaStatus> statuses
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_files
        SET status = 'PENDING_ATTACH',
            checksum_sha256 = :checksumSha256,
            size_bytes = :sizeBytes,
            mime_type = :mimeType,
            expires_at = :expiresAt,
            upload_token = NULL,
            updated_at = :now
        WHERE id = :id
          AND status = 'UPLOADING'
          AND upload_token = :uploadToken
        """, nativeQuery = true)
    int markPendingAttachIfUploading(
        @Param("id") Long id,
        @Param("uploadToken") String uploadToken,
        @Param("checksumSha256") String checksumSha256,
        @Param("sizeBytes") long sizeBytes,
        @Param("mimeType") String mimeType,
        @Param("expiresAt") LocalDateTime expiresAt,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_files
        SET status = 'PENDING_DELETE',
            upload_token = NULL,
            expires_at = NULL,
            updated_at = :now
        WHERE id = :id
          AND status = 'UPLOADING'
          AND upload_token = :uploadToken
        """, nativeQuery = true)
    int markPendingDeleteIfUploading(
        @Param("id") Long id,
        @Param("uploadToken") String uploadToken,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_files
        SET status = 'DELETED',
            deleted_at = :now,
            upload_token = NULL,
            expires_at = NULL,
            updated_at = :now
        WHERE id = :id
          AND status = 'UPLOADING'
          AND upload_token = :uploadToken
        """, nativeQuery = true)
    int markDeletedIfUploading(
        @Param("id") Long id,
        @Param("uploadToken") String uploadToken,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_files
        SET status = 'DELETED',
            deleted_at = :now,
            upload_token = NULL,
            expires_at = NULL,
            updated_at = :now
        WHERE id = :id
          AND status = 'PENDING_DELETE'
        """, nativeQuery = true)
    int markDeletedIfPendingDelete(
        @Param("id") Long id,
        @Param("now") LocalDateTime now
    );

    @Query("""
        SELECT m.id FROM MediaFile m
        WHERE m.status = :status
          AND m.expiresAt IS NOT NULL
          AND m.expiresAt <= :cutoff
        ORDER BY m.expiresAt ASC, m.id ASC
        """)
    List<Long> findExpiredIdsByStatus(
        @Param("status") MediaStatus status,
        @Param("cutoff") LocalDateTime cutoff,
        Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_files
        SET status = 'PENDING_DELETE',
            upload_token = NULL,
            expires_at = NULL,
            updated_at = :now
        WHERE id = :id
          AND status = :expectedStatus
          AND expires_at IS NOT NULL
          AND expires_at <= :cutoff
        """, nativeQuery = true)
    int markPendingDeleteIfExpired(
        @Param("id") Long id,
        @Param("expectedStatus") String expectedStatus,
        @Param("cutoff") LocalDateTime cutoff,
        @Param("now") LocalDateTime now
    );

    @Query("""
        SELECT m.storageKey FROM MediaFile m
        WHERE m.storageKey IN :storageKeys
          AND m.status IN :statuses
        """)
    List<String> findStorageKeysByStorageKeyInAndStatusIn(
        @Param("storageKeys") Collection<String> storageKeys,
        @Param("statuses") Collection<MediaStatus> statuses
    );

    @Query("""
        SELECT m.storageKey FROM MediaFile m
        WHERE m.storageKey IN :storageKeys
          AND m.status = com.smartshop.modules.media.entity.MediaStatus.UPLOADING
          AND m.expiresAt IS NOT NULL
          AND m.expiresAt > :now
        """)
    List<String> findActiveUploadingStorageKeys(
        @Param("storageKeys") Collection<String> storageKeys,
        @Param("now") LocalDateTime now
    );

    @Query("""
        SELECT m.storageKey FROM MediaFile m
        WHERE m.storageKey IN :storageKeys
          AND m.snapshotProtected = true
        """)
    List<String> findSnapshotProtectedStorageKeys(
        @Param("storageKeys") Collection<String> storageKeys
    );
}

package com.smartshop.modules.media.repository;

import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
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

    long countBySnapshotProtectedTrue();

    @Query("""
        SELECT m.status AS status, COUNT(m) AS fileCount, COALESCE(SUM(m.sizeBytes), 0) AS totalBytes
        FROM MediaFile m
        GROUP BY m.status
        """)
    List<StatusStatsProjection> aggregateStatsByStatus();

    @Query("""
        SELECT m.mediaType AS mediaType, COUNT(m) AS fileCount, COALESCE(SUM(m.sizeBytes), 0) AS totalBytes
        FROM MediaFile m
        GROUP BY m.mediaType
        """)
    List<MediaTypeStatsProjection> aggregateStatsByMediaType();

    @Query("""
        SELECT m.purpose AS purpose, COUNT(m) AS fileCount
        FROM MediaFile m
        GROUP BY m.purpose
        """)
    List<PurposeStatsProjection> aggregateStatsByPurpose();

    @EntityGraph(attributePaths = {"owner"})
    @Query(
        value = """
            SELECT m FROM MediaFile m
            WHERE (:status IS NULL OR m.status = :status)
              AND (:purpose IS NULL OR m.purpose = :purpose)
              AND (:mediaType IS NULL OR m.mediaType = :mediaType)
              AND (:visibility IS NULL OR m.visibility = :visibility)
              AND (:snapshotProtected IS NULL OR m.snapshotProtected = :snapshotProtected)
              AND (:ownerUserId IS NULL OR m.owner.id = :ownerUserId)
              AND (
                  :keyword IS NULL
                  OR LOWER(m.originalFilename) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  OR (:keywordId IS NOT NULL AND m.id = :keywordId)
              )
            """,
        countQuery = """
            SELECT COUNT(m) FROM MediaFile m
            WHERE (:status IS NULL OR m.status = :status)
              AND (:purpose IS NULL OR m.purpose = :purpose)
              AND (:mediaType IS NULL OR m.mediaType = :mediaType)
              AND (:visibility IS NULL OR m.visibility = :visibility)
              AND (:snapshotProtected IS NULL OR m.snapshotProtected = :snapshotProtected)
              AND (:ownerUserId IS NULL OR m.owner.id = :ownerUserId)
              AND (
                  :keyword IS NULL
                  OR LOWER(m.originalFilename) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  OR (:keywordId IS NOT NULL AND m.id = :keywordId)
              )
            """
    )
    Page<MediaFile> findForAdmin(
        @Param("status") MediaStatus status,
        @Param("purpose") MediaPurpose purpose,
        @Param("mediaType") MediaType mediaType,
        @Param("visibility") MediaVisibility visibility,
        @Param("snapshotProtected") Boolean snapshotProtected,
        @Param("ownerUserId") Long ownerUserId,
        @Param("keywordId") Long keywordId,
        @Param("keyword") String keyword,
        Pageable pageable
    );

    @Query("SELECT m FROM MediaFile m JOIN FETCH m.owner WHERE m.id = :id")
    Optional<MediaFile> findWithOwnerById(@Param("id") Long id);

    interface StatusStatsProjection {
        MediaStatus getStatus();
        long getFileCount();
        long getTotalBytes();
    }

    interface MediaTypeStatsProjection {
        MediaType getMediaType();
        long getFileCount();
        long getTotalBytes();
    }

    interface PurposeStatsProjection {
        MediaPurpose getPurpose();
        long getFileCount();
    }
}

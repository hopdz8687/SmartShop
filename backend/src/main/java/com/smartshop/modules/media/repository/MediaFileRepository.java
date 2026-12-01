package com.smartshop.modules.media.repository;

import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MediaFileRepository extends JpaRepository<MediaFile, Long> {

    Optional<MediaFile> findByStorageKey(String storageKey);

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
}

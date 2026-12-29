package com.moduDrive.file.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

interface SpringDataFileFavoriteRepository extends JpaRepository<FileFavoriteJpaEntity, UUID> {

    boolean existsByUserIdAndFileId(UUID userId, UUID fileId);

    void deleteByUserIdAndFileId(UUID userId, UUID fileId);

    // A derived deleteByFileId would delete row by row.
    @Modifying
    @Query(value = "delete from file_favorite where file_id = any(:fileIds)", nativeQuery = true)
    void deleteByFileIds(@Param("fileIds") UUID[] fileIds);

    @Query(value = "select v.* from file_favorite v join file f on f.id = v.file_id "
            + "where v.user_id = :userId and f.status = 'UPLOADED' and (v.created_at, v.id) < (:createdAt, :id) "
            + "order by v.created_at desc, v.id desc limit :limit", nativeQuery = true)
    List<FileFavoriteJpaEntity> findPageByUserId(@Param("userId") UUID userId,
                                                 @Param("createdAt") LocalDateTime createdAt,
                                                 @Param("id") UUID id, @Param("limit") int limit);

    @Query(value = "select file_id from file_favorite where user_id = :userId and file_id = any(:fileIds)",
            nativeQuery = true)
    Set<UUID> findFileIdsAmong(@Param("userId") UUID userId, @Param("fileIds") UUID[] fileIds);
}

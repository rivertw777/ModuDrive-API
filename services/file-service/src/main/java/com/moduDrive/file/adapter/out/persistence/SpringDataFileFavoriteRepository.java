package com.moduDrive.file.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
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

    // `id desc` breaks ties: the PK is a UUIDv7.
    @Query("select f from FileFavoriteJpaEntity f where f.userId = :userId "
            + "order by f.createdAt desc, f.id desc")
    List<FileFavoriteJpaEntity> findByUserIdOrderByRecency(@Param("userId") UUID userId);

    @Query("select f.fileId from FileFavoriteJpaEntity f "
            + "where f.userId = :userId and f.fileId in :fileIds")
    Set<UUID> findFileIdsByUserIdAndFileIdIn(@Param("userId") UUID userId, @Param("fileIds") Collection<UUID> fileIds);
}

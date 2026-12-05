package com.moduDrive.file.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataFileShareRepository extends JpaRepository<FileShareJpaEntity, UUID> {

    /** A bulk delete, since deleteById throws when a concurrent revoke already removed the row. */
    @Modifying
    @Query("delete from FileShareJpaEntity f where f.id = :id")
    void deleteByIdBulk(@Param("id") UUID id);

    boolean existsByFileIdAndSharedWithUserId(UUID fileId, UUID sharedWithUserId);

    boolean existsByFileIdAndGranteeEmail(UUID fileId, String granteeEmail);

    Optional<FileShareJpaEntity> findByFileIdAndSharedWithUserId(UUID fileId, UUID sharedWithUserId);

    Optional<FileShareJpaEntity> findByFileIdAndGranteeEmail(UUID fileId, String granteeEmail);

    Optional<FileShareJpaEntity> findByToken(UUID token);

    List<FileShareJpaEntity> findByFileId(UUID fileId);

    boolean existsByFileIdIn(List<UUID> fileIds);

    // A derived deleteByFileId would delete row by row.
    @Modifying
    @Query(value = "delete from file_share where file_id = any(:fileIds)", nativeQuery = true)
    void deleteByFileIds(@Param("fileIds") UUID[] fileIds);

    List<FileShareJpaEntity> findByFileIdInAndSharedWithUserId(Collection<UUID> fileIds, UUID sharedWithUserId);

    List<FileShareJpaEntity> findBySharedWithUserIdOrderByCreatedAtDesc(UUID sharedWithUserId);

    List<FileShareJpaEntity> findByGranteeEmailAndSharedWithUserIdIsNull(String granteeEmail);
}

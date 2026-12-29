package com.moduDrive.file.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataFileShareRepository extends JpaRepository<FileShareJpaEntity, UUID> {

    /** A bulk delete, since deleteById throws when a concurrent revoke already removed the row. */
    @Modifying
    @Query(value = "delete from file_share where id = any(:ids)", nativeQuery = true)
    void deleteByIds(@Param("ids") UUID[] ids);

    boolean existsByFileIdAndSharedWithUserId(UUID fileId, UUID sharedWithUserId);

    boolean existsByFileIdAndGranteeEmail(UUID fileId, String granteeEmail);

    Optional<FileShareJpaEntity> findByToken(UUID token);

    List<FileShareJpaEntity> findByFileId(UUID fileId);

    // Arrays, not IN lists: Postgres caps bind parameters at 65,535.
    @Query(value = "select * from file_share where file_id = any(:fileIds)", nativeQuery = true)
    List<FileShareJpaEntity> findByFileIds(@Param("fileIds") UUID[] fileIds);

    @Query(value = "select * from file_share where file_id = any(:fileIds) and shared_with_user_id = :sharedWithUserId",
            nativeQuery = true)
    List<FileShareJpaEntity> findByFileIdsAndSharedWithUserId(@Param("fileIds") UUID[] fileIds,
                                                              @Param("sharedWithUserId") UUID sharedWithUserId);

    @Query(value = "select exists (select 1 from file f join file_share s on s.file_id = f.id "
            + "where f.namespace_id = :namespaceId "
            + "and (f.path = :prefix or f.path like (:escapedPrefix || '/%') escape '\\'))", nativeQuery = true)
    boolean existsInSubtree(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                            @Param("escapedPrefix") String escapedPrefix);

    // A derived deleteByFileId would delete row by row.
    @Modifying
    @Query(value = "delete from file_share where file_id = any(:fileIds)", nativeQuery = true)
    void deleteByFileIds(@Param("fileIds") UUID[] fileIds);

    @Query(value = "select s.* from file_share s join file f on f.id = s.file_id "
            + "where s.shared_with_user_id = :userId and f.status = 'UPLOADED' and (s.created_at, s.id) < (:createdAt, :id) "
            + "order by s.created_at desc, s.id desc limit :limit", nativeQuery = true)
    List<FileShareJpaEntity> findPageBySharedWithUserId(@Param("userId") UUID userId,
                                                        @Param("createdAt") LocalDateTime createdAt,
                                                        @Param("id") UUID id, @Param("limit") int limit);

    List<FileShareJpaEntity> findByGranteeEmailAndSharedWithUserIdIsNull(String granteeEmail);
}

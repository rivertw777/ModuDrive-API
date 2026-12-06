package com.moduDrive.file.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

interface SpringDataNamespaceRepository extends JpaRepository<NamespaceJpaEntity, UUID> {

    Optional<NamespaceJpaEntity> findByUserId(UUID userId);

    // Check and add in one statement; READ COMMITTED re-evaluates the WHERE after the lock wait.
    // flushAutomatically makes this row the transaction's last lock.
    @Modifying(flushAutomatically = true)
    @Query("update NamespaceJpaEntity n set n.usedBytes = n.usedBytes + :delta " +
            "where n.id = :id and (:delta <= 0 or n.usedBytes + :delta <= n.quotaBytes)")
    int addUsedBytes(@Param("id") UUID id, @Param("delta") long delta);

    // No UPDATE when nothing had a size, so purging an empty folder doesn't lock the drive's row.
    @Modifying(flushAutomatically = true)
    @Query(value = "update namespace n set used_bytes = n.used_bytes - s.total from "
            + "(select namespace_id, sum(file_size) as total from file where id = any(:fileIds) "
            + "and is_directory = false and file_size is not null group by namespace_id) s "
            + "where n.id = s.namespace_id",
            nativeQuery = true)
    int releaseUsedBytesOf(@Param("fileIds") UUID[] fileIds);
}

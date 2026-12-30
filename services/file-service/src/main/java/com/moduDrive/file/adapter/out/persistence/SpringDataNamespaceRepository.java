package com.moduDrive.file.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

interface SpringDataNamespaceRepository extends JpaRepository<NamespaceJpaEntity, UUID> {

    Optional<NamespaceJpaEntity> findByUserId(UUID userId);

    // 확인과 증가를 한 문장으로 하고, 이 행이 트랜잭션의 마지막 잠금이 되도록 먼저 flush한다
    @Modifying(flushAutomatically = true)
    @Query("update NamespaceJpaEntity n set n.usedBytes = n.usedBytes + :delta " +
            "where n.id = :id and (:delta <= 0 or n.usedBytes + :delta <= n.quotaBytes)")
    int addUsedBytes(@Param("id") UUID id, @Param("delta") long delta);

    // 크기가 없으면 UPDATE하지 않아 빈 폴더 삭제가 드라이브 행을 잠그지 않는다
    @Modifying(flushAutomatically = true)
    @Query(value = "update namespace n set used_bytes = n.used_bytes - s.total from "
            + "(select namespace_id, sum(file_size) as total from file where id = any(:fileIds) "
            + "and is_directory = false and file_size is not null group by namespace_id) s "
            + "where n.id = s.namespace_id",
            nativeQuery = true)
    int releaseUsedBytesOf(@Param("fileIds") UUID[] fileIds);
}

package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.file.domain.model.FileStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataFileRepository extends JpaRepository<FileJpaEntity, UUID>, JpaSpecificationExecutor<FileJpaEntity> {

    List<FileJpaEntity> findByNamespaceIdAndPathAndStatusNotIn(
            UUID namespaceId, String path, Collection<FileStatus> statuses);

    @Query("select f.name from FileJpaEntity f where f.namespaceId = :namespaceId and f.path = :path "
            + "and f.status not in :statuses")
    List<String> findNamesByNamespaceIdAndPathAndStatusNotIn(
            @Param("namespaceId") UUID namespaceId, @Param("path") String path,
            @Param("statuses") Collection<FileStatus> statuses);

    Optional<FileJpaEntity> findByNamespaceIdAndPathAndNameAndStatusNotIn(
            UUID namespaceId, String path, String name, Collection<FileStatus> statuses);

    List<FileJpaEntity> findByNamespaceIdAndPathAndNameInAndStatusNotIn(
            UUID namespaceId, String path, Collection<String> names, Collection<FileStatus> statuses);

    // Postgres가 잠금 대기 후 조건을 다시 확인하므로 그사이 휴지통에 간 행은 나오지 않는다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FileJpaEntity f where f.namespaceId = :namespaceId and f.path = :path "
            + "and f.name = :name and f.status not in :statuses")
    Optional<FileJpaEntity> lockByNamespaceIdAndPathAndNameAndStatusNotIn(
            @Param("namespaceId") UUID namespaceId, @Param("path") String path, @Param("name") String name,
            @Param("statuses") Collection<FileStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select f from FileJpaEntity f where f.namespaceId = :namespaceId and f.path = :path "
            + "and f.name = :name and f.status not in :statuses")
    Optional<FileJpaEntity> shareLockByNamespaceIdAndPathAndNameAndStatusNotIn(
            @Param("namespaceId") UUID namespaceId, @Param("path") String path, @Param("name") String name,
            @Param("statuses") Collection<FileStatus> statuses);

    // 활성 슬롯이 이미 차 있으면 아무것도 반환하지 않는다
    @Query(value = "with inserted as (insert into file (id, namespace_id, owner_id, name, path, is_directory, status, "
            + "active_slot_name, access_scope, created_at, created_by, updated_at, updated_by, is_deleted) "
            + "values (uuidv7(), :namespaceId, :ownerId, :name, :path, true, 'UPLOADED', :name, 'RESTRICTED', "
            + ":now, :ownerId, :now, :ownerId, false) "
            + "on conflict (namespace_id, path, active_slot_name) do nothing returning id) select id from inserted",
            nativeQuery = true)
    List<UUID> insertDirectoryIfAbsent(@Param("namespaceId") UUID namespaceId, @Param("path") String path,
                                       @Param("name") String name, @Param("ownerId") UUID ownerId,
                                       @Param("now") LocalDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FileJpaEntity f where f.namespaceId = :namespaceId and f.path = :path "
            + "and f.name in :names and f.status not in :statuses order by f.name")
    List<FileJpaEntity> lockByNamespaceIdAndPathAndNameInAndStatusNotIn(
            @Param("namespaceId") UUID namespaceId, @Param("path") String path, @Param("names") Collection<String> names,
            @Param("statuses") Collection<FileStatus> statuses);

    // 파생 StartingWith는 /foo로 /foo2까지 찾고, concat()은 접두사 인덱스를 쓰지 못한다
    @Query("select f from FileJpaEntity f where f.namespaceId = :namespaceId " +
            "and (f.path = :prefix or f.path like (:escapedPrefix || '/%') escape '\\')")
    List<FileJpaEntity> findSubtreeByNamespaceIdAndPathPrefix(
            @Param("namespaceId") UUID namespaceId,
            @Param("prefix") String prefix,
            @Param("escapedPrefix") String escapedPrefix);

    // 커밋이 폴더를 잠그는 순서(위에서 아래)와 같아야 교착되지 않는다
    @Query(value = "select id from file where namespace_id = :namespaceId "
            + "and (path = :prefix or path like (:escapedPrefix || '/%') escape '\\') order by path, name for update",
            nativeQuery = true)
    List<UUID> lockSubtreeIds(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                              @Param("escapedPrefix") String escapedPrefix);

    // Hibernate는 @DynamicUpdate 엔티티를 JDBC 배치로 묶지 않아 한 문장으로 쓴다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file f set current_version_id = t.version_id, file_size = t.size, "
            + "updated_at = :now, updated_by = :by "
            + "from unnest(cast(:ids as uuid[]), cast(:versionIds as uuid[]), cast(:sizes as bigint[])) "
            + "as t(id, version_id, size) where f.id = t.id",
            nativeQuery = true)
    int markUploaded(@Param("ids") UUID[] ids, @Param("versionIds") UUID[] versionIds,
                     @Param("sizes") Long[] sizes, @Param("now") LocalDateTime now, @Param("by") UUID by);

    // File의 move, softDelete, restore와 같은 변경을 하므로 함께 고쳐야 한다
    // 예전에 같은 이름으로 버린 폴더의 하위 항목은 그 폴더와 떨어지지 않도록 옮기지 않는다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file set path = concat(:newPrefix, substr(path, char_length(:prefix) + 1)), "
            + "updated_at = :now, updated_by = :by where namespace_id = :namespaceId "
            + "and (path = :prefix or path like (:escapedPrefix || '/%') escape '\\') "
            + "and (status <> 'TRASHED' or coalesce(trash_root_id, id) in (select root.id from file root "
            + "where root.namespace_id = :namespaceId "
            + "and (root.path = :prefix or root.path like (:escapedPrefix || '/%') escape '\\')))",
            nativeQuery = true)
    int moveSubtree(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                    @Param("escapedPrefix") String escapedPrefix, @Param("newPrefix") String newPrefix,
                    @Param("now") LocalDateTime now, @Param("by") UUID by);

    // 이미 휴지통에 있거나 영구 삭제된 행은 trashed_at과 trash_root_id를 유지한다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file set status = 'TRASHED', trashed_at = :trashedAt, trash_root_id = :rootId, "
            + "active_slot_name = null, "
            + "updated_at = :now, updated_by = :by where namespace_id = :namespaceId "
            + "and (path = :prefix or path like (:escapedPrefix || '/%') escape '\\') "
            + "and status not in ('TRASHED', 'DELETED')",
            nativeQuery = true)
    int trashSubtree(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                     @Param("escapedPrefix") String escapedPrefix, @Param("trashedAt") LocalDateTime trashedAt,
                     @Param("rootId") UUID rootId, @Param("now") LocalDateTime now, @Param("by") UUID by);

    @Query(value = "select id from file where trash_root_id = :rootId and id <> :rootId and status = 'TRASHED' "
            + "order by path, name for update", nativeQuery = true)
    List<UUID> lockTrashedIdsWith(@Param("rootId") UUID rootId);

    // 루트 행은 File.restore로 따로 되살린다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file set status = 'UPLOADED', trashed_at = null, trash_root_id = null, active_slot_name = name, "
            + "updated_at = :now, updated_by = :by "
            + "where trash_root_id = :rootId and id <> :rootId and status = 'TRASHED'",
            nativeQuery = true)
    int restoreTrashedWith(@Param("rootId") UUID rootId, @Param("now") LocalDateTime now, @Param("by") UUID by);

    // 바꿀 행만 위에서 아래로 잠근다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file set access_scope = 'RESTRICTED', link_role = null, updated_at = :now, updated_by = :by "
            + "where id in (select id from file where namespace_id = :namespaceId "
            + "and (path = :prefix or path like (:escapedPrefix || '/%') escape '\\') and access_scope = 'LINK' "
            + "order by path, name for update)",
            nativeQuery = true)
    int restrictLinkedSubtree(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                              @Param("escapedPrefix") String escapedPrefix, @Param("now") LocalDateTime now,
                              @Param("by") UUID by);

    // 활성 행까지 잠그면 커밋과 교착될 수 있어 TRASHED만 잠근다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FileJpaEntity f where f.trashRootId = :rootId and f.id <> :rootId and f.status = 'TRASHED' "
            + "order by f.path, f.name")
    List<FileJpaEntity> lockTrashedWith(@Param("rootId") UUID rootId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FileJpaEntity f where f.id = :id")
    Optional<FileJpaEntity> lockById(@Param("id") UUID id);

    // 배포 중에 이전 버전이 버린 행은 trash_root_id가 없어 자기 자신을 루트로 본다
    @Query("select f from FileJpaEntity f where f.namespaceId = :namespaceId and f.status = 'TRASHED' "
            + "and (f.trashRootId is null or f.trashRootId = f.id)")
    List<FileJpaEntity> findTrashRoots(@Param("namespaceId") UUID namespaceId);

    @Query("select f from FileJpaEntity f where f.status = 'TRASHED' and f.trashedAt < :cutoff "
            + "and (f.trashRootId is null or f.trashRootId = f.id)")
    List<FileJpaEntity> findExpiredTrashRoots(@Param("cutoff") LocalDateTime cutoff);

    @Query(value = "select id from file where id = any(:ids) and status = 'TRASHED' for update", nativeQuery = true)
    List<UUID> lockTrashedIds(@Param("ids") UUID[] ids);

    // 오래된 엔티티를 읽거나 되돌려 쓰지 않도록 앞에서 flush하고 뒤에서 비운다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    // Postgres의 바인드 파라미터 한도(65,535)를 피하려고 IN 대신 배열을 쓴다
    @Query(value = "update file set deleted_at = :now, is_deleted = true, status = 'DELETED', deleted_by = :deletedBy "
            + "where id = any(:ids) and status = 'TRASHED'", nativeQuery = true)
    int markPurged(@Param("ids") UUID[] ids, @Param("now") LocalDateTime now, @Param("deletedBy") UUID deletedBy);

    // 슬롯 컬럼으로 찾으면 제거된 행이 빠지고 유니크 인덱스를 탄다
    @Query(value = "select f.* from file f "
            + "join unnest(cast(:namespaceIds as uuid[]), cast(:paths as text[]), cast(:names as text[])) "
            + "as t(namespace_id, path, name) "
            + "on f.namespace_id = t.namespace_id and f.path = t.path and f.active_slot_name = t.name "
            + "where f.is_directory", nativeQuery = true)
    List<FileJpaEntity> findActiveDirectoriesAt(@Param("namespaceIds") UUID[] namespaceIds,
                                                @Param("paths") String[] paths,
                                                @Param("names") String[] names);

    @Query(value = "select * from file where id = any(:ids)", nativeQuery = true)
    List<FileJpaEntity> findByIds(@Param("ids") UUID[] ids);

    List<FileJpaEntity> findByNamespaceIdAndNameContainingIgnoreCaseAndStatusNotIn(
            UUID namespaceId, String name, Collection<FileStatus> statuses);

    List<FileJpaEntity> findByNamespaceIdAndDirectoryFalseAndStatusNotIn(
            UUID namespaceId, Collection<FileStatus> statuses);

    /** 현재 트랜잭션에만 적용된다 */
    @Modifying
    @Query(value = "set local statement_timeout = '60s'", nativeQuery = true)
    void extendStatementTimeout();
}

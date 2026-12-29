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

    // Postgres re-checks the status after the lock wait, so a row trashed meanwhile comes back empty.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FileJpaEntity f where f.namespaceId = :namespaceId and f.path = :path "
            + "and f.name = :name and f.status not in :statuses")
    Optional<FileJpaEntity> lockByNamespaceIdAndPathAndNameAndStatusNotIn(
            @Param("namespaceId") UUID namespaceId, @Param("path") String path, @Param("name") String name,
            @Param("statuses") Collection<FileStatus> statuses);

    // Inserts unless the active slot is taken (then returns nothing).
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

    // Not a derived "StartingWith": it wouldn't escape LIKE, and "/foo" would match "/foo2".
    // `||`, not concat(), so the prefix index can be used.
    @Query("select f from FileJpaEntity f where f.namespaceId = :namespaceId " +
            "and (f.path = :prefix or f.path like (:escapedPrefix || '/%') escape '\\')")
    List<FileJpaEntity> findSubtreeByNamespaceIdAndPathPrefix(
            @Param("namespaceId") UUID namespaceId,
            @Param("prefix") String prefix,
            @Param("escapedPrefix") String escapedPrefix);

    // Locked top-down, the order a commit locks folders, so the two can't deadlock.
    @Query(value = "select id from file where namespace_id = :namespaceId "
            + "and (path = :prefix or path like (:escapedPrefix || '/%') escape '\\') order by path, name for update",
            nativeQuery = true)
    List<UUID> lockSubtreeIds(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                              @Param("escapedPrefix") String escapedPrefix);

    // One statement, because Hibernate never JDBC-batches a @DynamicUpdate.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file f set current_version_id = t.version_id, file_size = t.size, "
            + "updated_at = :now, updated_by = :by "
            + "from unnest(cast(:ids as uuid[]), cast(:versionIds as uuid[]), cast(:sizes as bigint[])) "
            + "as t(id, version_id, size) where f.id = t.id",
            nativeQuery = true)
    int markUploaded(@Param("ids") UUID[] ids, @Param("versionIds") UUID[] versionIds,
                     @Param("sizes") Long[] sizes, @Param("now") LocalDateTime now, @Param("by") UUID by);

    // Subtree rewrites mirroring File's move / softDelete / restore, plus active_slot_name and auditing.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file set path = concat(:newPrefix, substr(path, char_length(:prefix) + 1)), "
            + "updated_at = :now, updated_by = :by where namespace_id = :namespaceId "
            + "and (path = :prefix or path like (:escapedPrefix || '/%') escape '\\')",
            nativeQuery = true)
    int moveSubtree(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                    @Param("escapedPrefix") String escapedPrefix, @Param("newPrefix") String newPrefix,
                    @Param("now") LocalDateTime now, @Param("by") UUID by);

    // A row already trashed or purged keeps its trashed_at.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file set status = 'TRASHED', trashed_at = :trashedAt, active_slot_name = null, "
            + "updated_at = :now, updated_by = :by where namespace_id = :namespaceId "
            + "and (path = :prefix or path like (:escapedPrefix || '/%') escape '\\') "
            + "and status not in ('TRASHED', 'DELETED')",
            nativeQuery = true)
    int trashSubtree(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                     @Param("escapedPrefix") String escapedPrefix, @Param("trashedAt") LocalDateTime trashedAt,
                     @Param("now") LocalDateTime now, @Param("by") UUID by);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file set status = 'UPLOADED', trashed_at = null, active_slot_name = name, "
            + "updated_at = :now, updated_by = :by where namespace_id = :namespaceId "
            + "and (path = :prefix or path like (:escapedPrefix || '/%') escape '\\') and status = 'TRASHED'",
            nativeQuery = true)
    int restoreSubtree(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                       @Param("escapedPrefix") String escapedPrefix, @Param("now") LocalDateTime now,
                       @Param("by") UUID by);

    // The subquery locks only the rows it changes, top-down like lockSubtreeIds.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update file set access_scope = 'RESTRICTED', link_role = null, updated_at = :now, updated_by = :by "
            + "where id in (select id from file where namespace_id = :namespaceId "
            + "and (path = :prefix or path like (:escapedPrefix || '/%') escape '\\') and access_scope = 'LINK' "
            + "order by path, name for update)",
            nativeQuery = true)
    int restrictLinkedSubtree(@Param("namespaceId") UUID namespaceId, @Param("prefix") String prefix,
                              @Param("escapedPrefix") String escapedPrefix, @Param("now") LocalDateTime now,
                              @Param("by") UUID by);

    // Only TRASHED rows, since locking live rows here could deadlock with a commit.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FileJpaEntity f where f.namespaceId = :namespaceId and f.status = 'TRASHED' " +
            "and (f.path = :prefix or f.path like (:escapedPrefix || '/%') escape '\\') order by f.path, f.name")
    List<FileJpaEntity> lockTrashedSubtreeByNamespaceIdAndPathPrefix(
            @Param("namespaceId") UUID namespaceId,
            @Param("prefix") String prefix,
            @Param("escapedPrefix") String escapedPrefix);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FileJpaEntity f where f.id = :id")
    Optional<FileJpaEntity> lockById(@Param("id") UUID id);

    List<FileJpaEntity> findByNamespaceIdAndStatus(UUID namespaceId, FileStatus status);

    List<FileJpaEntity> findByStatusAndTrashedAtBefore(FileStatus status, LocalDateTime cutoff);

    @Query(value = "select id from file where id = any(:ids) and status = 'TRASHED' for update", nativeQuery = true)
    List<UUID> lockTrashedIds(@Param("ids") UUID[] ids);

    // Flushed before and cleared after, so no stale entity is written or read back.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    // An array, not an IN list: Postgres caps bind parameters at 65,535.
    @Query(value = "update file set deleted_at = :now, is_deleted = true, status = 'DELETED', deleted_by = :deletedBy "
            + "where id = any(:ids) and status = 'TRASHED'", nativeQuery = true)
    int markPurged(@Param("ids") UUID[] ids, @Param("now") LocalDateTime now, @Param("deletedBy") UUID deletedBy);

    // Matching on the slot column drops removed rows and uses the unique index.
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

    /** For the rest of this transaction only. */
    @Modifying
    @Query(value = "set local statement_timeout = '60s'", nativeQuery = true)
    void extendStatementTimeout();
}

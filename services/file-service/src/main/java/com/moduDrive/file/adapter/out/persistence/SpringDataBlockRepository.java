package com.moduDrive.file.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

interface SpringDataBlockRepository extends JpaRepository<BlockJpaEntity, BlockJpaEntity.Key> {

    // 겹치는 커밋이 교착되지 않도록 해시 순서로 잠근다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BlockJpaEntity b where b.id.ownerId = :ownerId and b.id.hash in :hashes order by b.id.hash")
    List<BlockJpaEntity> lockByOwnerIdAndHashes(@Param("ownerId") UUID ownerId,
                                                @Param("hashes") Collection<String> hashes);

    @Query("select b.id.hash from BlockJpaEntity b where b.id.ownerId = :ownerId and b.id.hash in :hashes")
    List<String> findHashesByOwnerIdAndHashes(@Param("ownerId") UUID ownerId,
                                              @Param("hashes") Collection<String> hashes);

    // 같은 새 블록을 두 커밋이 함께 없다고 볼 수 있어 upsert하며, 해시 순서로 넣는다
    @Modifying
    @Query(value = "insert into block (owner_id, hash, size, ref_count) "
            + "select :ownerId, t.hash, t.size, t.cnt "
            + "from unnest(cast(:hashes as varchar[]), cast(:sizes as int[]), cast(:counts as int[])) as t(hash, size, cnt) "
            + "order by t.hash "
            + "on conflict (owner_id, hash) do update "
            + "set ref_count = block.ref_count + excluded.ref_count, unreferenced_at = null",
            nativeQuery = true)
    void referenceAll(@Param("ownerId") UUID ownerId, @Param("hashes") String[] hashes,
                      @Param("sizes") Integer[] sizes, @Param("counts") Integer[] counts);

    // 해시 순서로 잠근 뒤 줄이며, 행이 없던 해시 수를 반환한다(정상이면 0)
    @Query(value = "with refs as (select t.hash, t.cnt from unnest(cast(:hashes as varchar[]), cast(:counts as int[])) "
            + "as t(hash, cnt)), "
            + "locked as materialized (select b.hash, r.cnt from block b join refs r "
            + "on b.owner_id = :ownerId and b.hash = r.hash order by b.hash for update of b), "
            + "released as (update block b set ref_count = b.ref_count - l.cnt, "
            + "unreferenced_at = case when b.ref_count - l.cnt <= 0 then :now else b.unreferenced_at end "
            + "from locked l where b.owner_id = :ownerId and b.hash = l.hash returning 1) "
            + "select (select count(*) from refs) - (select count(*) from released)",
            nativeQuery = true)
    long releaseAll(@Param("ownerId") UUID ownerId, @Param("hashes") String[] hashes,
                    @Param("counts") Integer[] counts, @Param("now") LocalDateTime now);

    // MATERIALIZED로 잠금 순서를 지키고 UPDATE는 locked만 조인해 nested loop
    // 계획을 피한다. 행이 없던 블록 수를 반환한다(정상이면 0).
    @Query(value = "with refs as (select v.owner_id, vb.hash, count(*) as cnt from file_version v "
            + "join file_version_block vb on vb.version_id = v.id where v.file_id = any(:fileIds) "
            + "group by v.owner_id, vb.hash), "
            + "locked as materialized (select b.owner_id, b.hash, r.cnt from block b join refs r "
            + "on r.owner_id = b.owner_id and r.hash = b.hash order by b.owner_id, b.hash for update of b), "
            + "released as (update block b set ref_count = b.ref_count - l.cnt, "
            + "unreferenced_at = case when b.ref_count - l.cnt <= 0 then :now else b.unreferenced_at end "
            + "from locked l where b.owner_id = l.owner_id and b.hash = l.hash returning 1) "
            + "select (select count(*) from refs) - (select count(*) from released)",
            nativeQuery = true)
    long releaseAllOf(@Param("fileIds") UUID[] fileIds, @Param("now") LocalDateTime now);

    // 커밋이 잡은 행은 곧 다시 참조되므로 건너뛴다
    @Query(value = "select * from block where ref_count = 0 and unreferenced_at < :cutoff "
            + "order by unreferenced_at limit :limit for update skip locked",
            nativeQuery = true)
    List<BlockJpaEntity> lockUnreferencedBefore(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);
}

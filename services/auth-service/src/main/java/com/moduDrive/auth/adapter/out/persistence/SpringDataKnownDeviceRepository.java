package com.moduDrive.auth.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.UUID;

interface SpringDataKnownDeviceRepository extends JpaRepository<KnownDeviceJpaEntity, KnownDeviceJpaEntity.Key> {

    /** By email, not member: asked before the password is checked. */
    @Query("""
            select count(d) > 0 from KnownDeviceJpaEntity d
            where d.email = :email and d.id.deviceHash = :deviceHash and d.lastUsedAt > :cutoff""")
    boolean existsFresh(String email, String deviceHash, Instant cutoff);

    /** Checks and extends in one statement: 1 if known, 0 if not or expired. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update KnownDeviceJpaEntity d set d.lastUsedAt = :now, d.email = :email
            where d.id.memberId = :memberId and d.id.deviceHash = :deviceHash and d.lastUsedAt > :cutoff""")
    int touchIfFresh(UUID memberId, String deviceHash, String email, Instant now, Instant cutoff);

    /** Upsert, so two tabs verifying the same device at once can't trip the primary key. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            insert into known_device (member_id, device_hash, email, created_at, last_used_at)
            values (:memberId, :deviceHash, :email, :now, :now)
            on conflict (member_id, device_hash) do update
            set last_used_at = excluded.last_used_at, email = excluded.email""",
            nativeQuery = true)
    void upsert(UUID memberId, String deviceHash, String email, Instant now);
}

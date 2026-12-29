package com.moduDrive.auth.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.UUID;

interface SpringDataKnownDeviceRepository extends JpaRepository<KnownDeviceJpaEntity, KnownDeviceJpaEntity.Key> {

    /** 비밀번호를 확인하기 전에 조회하므로 회원이 아닌 이메일로 찾는다 */
    @Query("""
            select count(d) > 0 from KnownDeviceJpaEntity d
            where d.email = :email and d.id.deviceHash = :deviceHash and d.lastUsedAt > :cutoff""")
    boolean existsFresh(String email, String deviceHash, Instant cutoff);

    /** 0이면 모르는 기기이거나 만료됐다 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update KnownDeviceJpaEntity d set d.lastUsedAt = :now, d.email = :email
            where d.id.memberId = :memberId and d.id.deviceHash = :deviceHash and d.lastUsedAt > :cutoff""")
    int touchIfFresh(UUID memberId, String deviceHash, String email, Instant now, Instant cutoff);

    /** 두 탭이 같은 기기를 동시에 인증해도 기본 키가 충돌하지 않도록 upsert한다 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            insert into known_device (member_id, device_hash, email, created_at, last_used_at)
            values (:memberId, :deviceHash, :email, :now, :now)
            on conflict (member_id, device_hash) do update
            set last_used_at = excluded.last_used_at, email = excluded.email""",
            nativeQuery = true)
    void upsert(UUID memberId, String deviceHash, String email, Instant now);
}

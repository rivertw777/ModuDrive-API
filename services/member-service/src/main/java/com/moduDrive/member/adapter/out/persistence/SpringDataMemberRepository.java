package com.moduDrive.member.adapter.out.persistence;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataMemberRepository extends JpaRepository<MemberJpaEntity, UUID> {
    boolean existsByEmail(String email);

    Optional<MemberJpaEntity> findByEmail(String email);

    // 조인하지 않으면 회원마다 roles 쿼리가 나간다
    @EntityGraph(attributePaths = "roles")
    List<MemberJpaEntity> findByIdIn(Collection<UUID> ids);
}

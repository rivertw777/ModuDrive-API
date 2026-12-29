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

    // Joins the eager roles, which would otherwise be loaded with one query per member.
    @EntityGraph(attributePaths = "roles")
    List<MemberJpaEntity> findByIdIn(Collection<UUID> ids);
}

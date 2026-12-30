package com.moduDrive.file.adapter.out.client.member;

import com.moduDrive.common.api.dto.member.FindMembersRequest;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.out.FindMemberByEmailPort;
import com.moduDrive.file.application.port.out.FindMemberByIdPort;
import com.moduDrive.file.domain.vo.MemberSummary;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import lombok.val;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
class MemberClientAdapter implements FindMemberByEmailPort, FindMemberByIdPort {

    private final MemberClient memberClient;

    @Override
    public Optional<UUID> findMemberIdByEmail(String email) {
        try {
            val response = memberClient.findMemberByEmail(email).getData();
            return Optional.of(UUID.fromString(response.id()));
        } catch (FeignException e) {
            // 400과 404는 회원이 아니라는 뜻이며 비회원 초대로 이어진다
            if (e.status() == 400 || e.status() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public MemberSummary findMemberByIdOrUnknown(UUID memberId) {
        try {
            val response = memberClient.findMemberById(memberId.toString()).getData();
            return response != null ? new MemberSummary(response.name(), response.email()) : MemberSummary.UNKNOWN;
        } catch (FeignException e) {
            if (e.status() != 400 && e.status() != 404) {
                log.warn("Failed to resolve memberId={}, showing as unknown: HTTP {}", memberId, e.status());
            }
            return MemberSummary.UNKNOWN;
        } catch (BusinessException e) {
            log.warn("Failed to resolve memberId={}, showing as unknown: {}", memberId, e.getExceptionCase());
            return MemberSummary.UNKNOWN;
        } catch (RuntimeException e) {
            log.warn("Failed to resolve memberId={}, showing as unknown", memberId, e);
            return MemberSummary.UNKNOWN;
        }
    }

    @Override
    public Map<UUID, MemberSummary> findMembersByIdsOrUnknown(Set<UUID> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, MemberSummary> summaries = new HashMap<>();
        memberIds.forEach(memberId -> summaries.put(memberId, MemberSummary.UNKNOWN));
        try {
            memberClient.findMembersByIds(new FindMembersRequest(List.copyOf(memberIds))).getData()
                    .forEach(member -> summaries.put(UUID.fromString(member.id()),
                            new MemberSummary(member.name(), member.email())));
        } catch (FeignException e) {
            log.warn("Failed to resolve {} members, showing as unknown: HTTP {}", memberIds.size(), e.status());
        } catch (BusinessException e) {
            log.warn("Failed to resolve {} members, showing as unknown: {}", memberIds.size(), e.getExceptionCase());
        } catch (RuntimeException e) {
            log.warn("Failed to resolve {} members, showing as unknown", memberIds.size(), e);
        }
        return summaries;
    }
}

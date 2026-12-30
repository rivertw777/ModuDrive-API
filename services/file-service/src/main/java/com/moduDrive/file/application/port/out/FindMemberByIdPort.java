package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.vo.MemberSummary;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface FindMemberByIdPort {

    /** 조회에 실패하면 {@link MemberSummary#UNKNOWN}을 반환한다 */
    MemberSummary findMemberByIdOrUnknown(UUID memberId);

    /** 찾지 못한 id에도 {@link MemberSummary#UNKNOWN}이 들어간다 */
    Map<UUID, MemberSummary> findMembersByIdsOrUnknown(Set<UUID> memberIds);
}

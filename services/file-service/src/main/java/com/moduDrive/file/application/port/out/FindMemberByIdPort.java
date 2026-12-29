package com.moduDrive.file.application.port.out;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface FindMemberByIdPort {

    MemberSummary UNKNOWN_MEMBER = new MemberSummary(null, null);

    /** 조회에 실패하면 {@link #UNKNOWN_MEMBER}를 반환한다 */
    MemberSummary findMemberByIdOrUnknown(UUID memberId);

    /** 찾지 못한 id에도 {@link #UNKNOWN_MEMBER}가 들어간다 */
    Map<UUID, MemberSummary> findMembersByIdsOrUnknown(Set<UUID> memberIds);

    record MemberSummary(String name, String email) {}
}

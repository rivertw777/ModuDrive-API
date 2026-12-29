package com.moduDrive.file.application.port.out;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface FindMemberByIdPort {

    MemberSummary UNKNOWN_MEMBER = new MemberSummary(null, null);

    /** A failed lookup degrades to {@link #UNKNOWN_MEMBER}. */
    MemberSummary findMemberByIdOrUnknown(UUID memberId);

    /** Every id has an entry, {@link #UNKNOWN_MEMBER} when the member or the whole lookup is missing. */
    Map<UUID, MemberSummary> findMembersByIdsOrUnknown(Set<UUID> memberIds);

    record MemberSummary(String name, String email) {}
}

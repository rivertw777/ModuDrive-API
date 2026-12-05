package com.moduDrive.file.application.port.out;

import java.util.UUID;

public interface FindMemberByIdPort {

    MemberSummary UNKNOWN_MEMBER = new MemberSummary(null, null);

    /** A failed lookup degrades to {@link #UNKNOWN_MEMBER}. */
    MemberSummary findMemberByIdOrUnknown(UUID memberId);

    record MemberSummary(String name, String email) {}
}

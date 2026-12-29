package com.moduDrive.member.application.port.out;

import com.moduDrive.member.domain.model.Member;
import com.moduDrive.member.domain.model.Member.*;

import java.util.List;

public interface FindMemberPort {
    Member findMemberByEmail(MemberEmail memberEmail);

    Member findMemberById(MemberId memberId);

    /** Unknown ids are left out of the result. */
    List<Member> findMembersByIds(List<MemberId> memberIds);
}

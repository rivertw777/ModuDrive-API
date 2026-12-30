package com.moduDrive.member.application.port.out;

import com.moduDrive.member.domain.model.Member;
import com.moduDrive.member.domain.model.Member.*;

import java.util.List;

public interface FindMemberPort {
    Member findMemberByEmail(MemberEmail memberEmail);

    Member findMemberById(MemberId memberId);

    /** 없는 id는 결과에서 빠진다 */
    List<Member> findMembersByIds(List<MemberId> memberIds);
}

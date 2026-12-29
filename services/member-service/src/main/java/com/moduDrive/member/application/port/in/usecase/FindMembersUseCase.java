package com.moduDrive.member.application.port.in.usecase;

import com.moduDrive.member.application.port.in.command.FindMembersCommand;
import com.moduDrive.member.domain.model.Member;

import java.util.List;

public interface FindMembersUseCase {

    /** Unknown ids are left out of the result. */
    List<Member> findMembers(FindMembersCommand command);
}

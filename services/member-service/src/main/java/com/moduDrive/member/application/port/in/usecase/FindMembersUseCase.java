package com.moduDrive.member.application.port.in.usecase;

import com.moduDrive.member.application.port.in.command.FindMembersCommand;
import com.moduDrive.member.domain.model.Member;

import java.util.List;

public interface FindMembersUseCase {

    /** 없는 id는 결과에서 빠진다 */
    List<Member> findMembers(FindMembersCommand command);
}

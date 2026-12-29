package com.moduDrive.member.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.member.application.port.in.command.FindMembersCommand;
import com.moduDrive.member.application.port.in.usecase.FindMembersUseCase;
import com.moduDrive.member.application.port.out.FindMemberPort;
import com.moduDrive.member.domain.model.Member;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@UseCase
@RequiredArgsConstructor
class FindMembersService implements FindMembersUseCase {

    private final FindMemberPort findMemberPort;

    @Transactional(readOnly = true)
    @Override
    public List<Member> findMembers(FindMembersCommand command) {
        return findMemberPort.findMembersByIds(command.getMemberIds());
    }
}

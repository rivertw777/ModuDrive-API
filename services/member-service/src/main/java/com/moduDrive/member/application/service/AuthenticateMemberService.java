package com.moduDrive.member.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.member.application.port.in.command.AuthenticateMemberCommand;
import com.moduDrive.member.application.port.in.usecase.AuthenticateMemberUseCase;
import com.moduDrive.member.application.port.out.FindMemberPort;
import com.moduDrive.member.application.port.out.MatchesPasswordPort;
import com.moduDrive.member.exception.MemberExceptionCase;
import com.moduDrive.member.domain.model.Member;
import com.moduDrive.member.domain.model.Member.*;
import lombok.RequiredArgsConstructor;

/** An unknown email and a wrong password fail the same way and take about the same time. */
@UseCase
@RequiredArgsConstructor
class AuthenticateMemberService implements AuthenticateMemberUseCase {

    /** Checked when the email is unknown. Must match the encoder's strength (10). */
    private static final MemberPassword DUMMY_PASSWORD_HASH =
            new MemberPassword("$2a$10$igHpKm23MFmTG2nvSQVkduB2cqy/PMJh9l/bSi6Dwb2cH6O8RhnWu");

    private final FindMemberPort findMemberPort;
    private final MatchesPasswordPort matchesPasswordPort;

    // Not @Transactional, so the slow password check runs after the lookup has returned its connection.
    @Override
    public Member authenticateMember(AuthenticateMemberCommand authenticateMemberCommand) {
        MemberPassword rawPassword = authenticateMemberCommand.getMemberPassword();
        Member member;
        try {
            member = findMemberPort.findMemberByEmail(authenticateMemberCommand.getMemberEmail());
        } catch (BusinessException e) {
            if (e.getExceptionCase() != MemberExceptionCase.MEMBER_NOT_FOUND) {
                throw e;
            }
            matchesPasswordPort.matchesPassword(rawPassword, DUMMY_PASSWORD_HASH);
            throw new BusinessException(MemberExceptionCase.INVALID_CREDENTIALS);
        }

        if (!matchesPasswordPort.matchesPassword(rawPassword, new MemberPassword(member.getPassword()))) {
            throw new BusinessException(MemberExceptionCase.INVALID_CREDENTIALS);
        }
        return member;
    }

}

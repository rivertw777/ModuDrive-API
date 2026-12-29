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

/** 이메일 존재 여부가 드러나지 않도록 응답과 걸리는 시간을 같게 한다 */
@UseCase
@RequiredArgsConstructor
class AuthenticateMemberService implements AuthenticateMemberUseCase {

    /** 이메일이 없을 때 비교할 값이며 인코더의 강도(10)와 같아야 한다 */
    private static final MemberPassword DUMMY_PASSWORD_HASH =
            new MemberPassword("$2a$10$igHpKm23MFmTG2nvSQVkduB2cqy/PMJh9l/bSi6Dwb2cH6O8RhnWu");

    private final FindMemberPort findMemberPort;
    private final MatchesPasswordPort matchesPasswordPort;

    // 느린 비밀번호 확인 동안 커넥션을 잡지 않도록 @Transactional을 붙이지 않는다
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

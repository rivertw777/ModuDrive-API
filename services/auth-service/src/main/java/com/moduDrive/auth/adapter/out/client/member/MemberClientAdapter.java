package com.moduDrive.auth.adapter.out.client.member;

import com.moduDrive.auth.application.port.out.AuthenticateMemberPort;
import com.moduDrive.auth.exception.AuthExceptionCase;
import com.moduDrive.auth.domain.model.MemberAuthData;
import com.moduDrive.auth.domain.model.MemberAuthData.MemberId;
import com.moduDrive.auth.domain.model.MemberAuthData.MemberRoles;
import com.moduDrive.auth.domain.vo.MemberEmail;
import com.moduDrive.auth.domain.vo.MemberPassword;
import com.moduDrive.common.api.dto.member.AuthenticateMemberRequest;
import com.moduDrive.common.api.dto.member.AuthenticateMemberResponse;
import com.moduDrive.common.core.exception.BusinessException;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MemberClientAdapter implements AuthenticateMemberPort {

    private final MemberClient memberClient;

    @Override
    public MemberAuthData authenticateMember(MemberEmail memberEmail, MemberPassword memberPassword) {
        val request = new AuthenticateMemberRequest(memberEmail.value(), memberPassword.value());
        AuthenticateMemberResponse response;
        try {
            response = memberClient.authenticateMember(request).getData();
        } catch (FeignException.BadRequest e) {
            // member-service는 이메일과 비밀번호 중 무엇이 틀려도 400으로 답한다
            throw new BusinessException(AuthExceptionCase.INVALID_CREDENTIALS);
        }

        if (!response.isValid()) {
            throw new BusinessException(AuthExceptionCase.MEMBER_NOT_VALID);
        }

        return MemberAuthData.create(
                new MemberId(response.id()),
                new MemberRoles(response.roles())
        );
    }
}

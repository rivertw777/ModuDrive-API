package com.moduDrive.auth.application.service;

import com.moduDrive.auth.application.port.in.command.LoginCommand;
import com.moduDrive.auth.application.port.in.usecase.LoginUseCase;
import com.moduDrive.auth.application.port.out.AuthenticateMemberPort;
import com.moduDrive.auth.application.port.out.CreateSessionPort;
import com.moduDrive.auth.application.port.out.DeleteSessionPort;
import com.moduDrive.auth.application.port.out.KnownDevicePort;
import com.moduDrive.auth.application.port.out.LoginAttemptPort;
import com.moduDrive.auth.application.port.out.LoginChallengePort;
import com.moduDrive.auth.domain.model.LoginResult;
import com.moduDrive.auth.domain.model.MemberAuthData;
import com.moduDrive.auth.domain.vo.DeviceId;
import com.moduDrive.auth.domain.vo.LoginChallengeId;
import com.moduDrive.auth.exception.AuthExceptionCase;
import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import lombok.RequiredArgsConstructor;

@UseCase
@RequiredArgsConstructor
class LoginService implements LoginUseCase {

    private final AuthenticateMemberPort authenticateMemberPort;
    private final CreateSessionPort createSessionPort;
    private final DeleteSessionPort deleteSessionPort;
    private final LoginAttemptPort loginAttemptPort;
    private final KnownDevicePort knownDevicePort;
    private final LoginChallengePort loginChallengePort;

    @Override
    public LoginResult login(LoginCommand loginCommand) {
        // 세션을 발급한 뒤에만 횟수를 지워 비밀번호를 아는 사람도 새 기기 코드를 계속 추측하지 못한다
        DeviceId knownDevice = loginCommand.getDeviceId() != null
                && knownDevicePort.isKnown(loginCommand.getMemberEmail(), loginCommand.getDeviceId())
                ? loginCommand.getDeviceId() : null;
        if (!loginAttemptPort.tryAttempt(loginCommand.getMemberEmail(), knownDevice)) {
            throw new BusinessException(AuthExceptionCase.TOO_MANY_LOGIN_ATTEMPTS);
        }
        MemberAuthData memberAuthData = authenticateMemberPort.authenticateMember(
                loginCommand.getMemberEmail(), loginCommand.getMemberPassword());

        if (loginCommand.getDeviceId() != null
                && knownDevicePort.refreshIfKnown(
                        memberAuthData.getMemberId(), loginCommand.getMemberEmail(), loginCommand.getDeviceId())) {
            loginAttemptPort.clearAttempts(loginCommand.getMemberEmail(), knownDevice);
            // 세션 고정 공격을 막기 위해 항상 새 id를 발급한다
            if (loginCommand.getPreviousSessionId() != null) {
                deleteSessionPort.deleteSession(loginCommand.getPreviousSessionId());
            }
            return new LoginResult.SignedIn(createSessionPort.createSession(memberAuthData), loginCommand.getDeviceId());
        }

        LoginChallengeId challengeId =
                loginChallengePort.createChallenge(memberAuthData, loginCommand.getMemberEmail());
        return new LoginResult.VerificationRequired(challengeId);
    }

}

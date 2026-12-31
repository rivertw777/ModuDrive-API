package com.moduDrive.auth.application.port.in.command;

import com.moduDrive.auth.domain.vo.DeviceId;
import com.moduDrive.auth.domain.vo.LoginChallengeId;
import com.moduDrive.auth.domain.vo.SessionId;
import com.moduDrive.auth.domain.vo.VerificationCode;
import com.moduDrive.common.core.validation.SelfValidating;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode(callSuper = false)
public class VerifyLoginCommand extends SelfValidating<VerifyLoginCommand> {

    @NotNull
    private final LoginChallengeId challengeId;

    @NotNull
    private final VerificationCode code;

    /** 기기 쿠키가 없으면 null이다 */
    private final DeviceId deviceId;

    /** 기존 세션 쿠키가 없으면 null이다 */
    private final SessionId previousSessionId;

    public VerifyLoginCommand(LoginChallengeId challengeId, VerificationCode code, DeviceId deviceId,
                              SessionId previousSessionId) {
        this.challengeId = challengeId;
        this.code = code;
        this.deviceId = deviceId;
        this.previousSessionId = previousSessionId;
        this.validateSelf();
    }
}

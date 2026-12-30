package com.moduDrive.auth.application.port.in.command;

import com.moduDrive.auth.domain.vo.DeviceId;
import com.moduDrive.auth.domain.vo.MemberEmail;
import com.moduDrive.auth.domain.vo.MemberPassword;
import com.moduDrive.auth.domain.vo.SessionId;
import com.moduDrive.common.core.validation.SelfValidating;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode(callSuper = false)
public class LoginCommand extends SelfValidating<LoginCommand> {

    @NotNull
    private final MemberEmail memberEmail;

    @NotNull
    private final MemberPassword memberPassword;

    /** 기존 세션 쿠키가 없으면 null이다 */
    private final SessionId previousSessionId;

    /** 기기 쿠키가 없으면 null이다 */
    private final DeviceId deviceId;

    public LoginCommand(MemberEmail memberEmail, MemberPassword memberPassword, SessionId previousSessionId,
                        DeviceId deviceId) {
        this.memberEmail = memberEmail;
        this.memberPassword = memberPassword;
        this.previousSessionId = previousSessionId;
        this.deviceId = deviceId;
        this.validateSelf();
    }
}

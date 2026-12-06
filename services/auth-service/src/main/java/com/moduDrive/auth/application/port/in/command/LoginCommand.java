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

    private final SessionId previousSessionId;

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

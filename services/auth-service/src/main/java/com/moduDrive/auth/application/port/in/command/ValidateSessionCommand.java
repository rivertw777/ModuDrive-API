package com.moduDrive.auth.application.port.in.command;

import com.moduDrive.auth.domain.vo.SessionId;
import com.moduDrive.common.core.validation.SelfValidating;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode(callSuper = false)
public class ValidateSessionCommand extends SelfValidating<ValidateSessionCommand> {

    @NotNull
    private final SessionId sessionId;

    /** 폴링 요청은 false로 보내 유휴 세션이 연장되지 않게 한다 */
    private final boolean touch;

    public ValidateSessionCommand(SessionId sessionId, boolean touch) {
        this.sessionId = sessionId;
        this.touch = touch;
        this.validateSelf();
    }
}

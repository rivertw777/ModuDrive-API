package com.moduDrive.member.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.member.domain.model.Member.MemberEmail;
import com.moduDrive.member.domain.vo.VerificationCode;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode(callSuper = false)
public class ConfirmEmailVerificationCommand extends SelfValidating<ConfirmEmailVerificationCommand> {

    @NotNull
    private final MemberEmail memberEmail;

    @NotNull
    private final VerificationCode code;

    public ConfirmEmailVerificationCommand(MemberEmail memberEmail, VerificationCode code) {
        this.memberEmail = memberEmail;
        this.code = code;
        this.validateSelf();
    }
}

package com.moduDrive.member.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.member.domain.model.Member.*;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.nio.charset.StandardCharsets;

@Getter
@EqualsAndHashCode(callSuper = false)
public class SignUpMemberCommand extends SelfValidating<SignUpMemberCommand> {

    private static final int MAX_PASSWORD_BYTES = 72;

    @NotNull
    private final MemberName memberName;

    @NotNull
    private final MemberEmail memberEmail;

    @NotNull
    private final MemberPassword memberPassword;

    public SignUpMemberCommand(MemberName memberName,
                               MemberEmail memberEmail,
                               MemberPassword memberPassword) {
        this.memberName = memberName;
        this.memberEmail = memberEmail;
        this.memberPassword = memberPassword;
        this.validateSelf();
    }

    // BCrypt는 72바이트를 넘는 비밀번호를 해시하지 못한다
    @AssertTrue(message = "비밀번호가 너무 깁니다. 영문은 72자, 한글은 24자까지 쓸 수 있습니다")
    boolean isPasswordWithinHashLimit() {
        return memberPassword == null
                || memberPassword.value().getBytes(StandardCharsets.UTF_8).length <= MAX_PASSWORD_BYTES;
    }
}

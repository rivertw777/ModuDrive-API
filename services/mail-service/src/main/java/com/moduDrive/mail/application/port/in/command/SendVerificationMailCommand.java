package com.moduDrive.mail.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.mail.domain.vo.DeliveryId;
import com.moduDrive.mail.domain.vo.Email;
import com.moduDrive.mail.domain.vo.VerificationCode;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode(callSuper = false)
public class SendVerificationMailCommand extends SelfValidating<SendVerificationMailCommand> {

    @NotNull
    private final Email email;

    @NotNull
    private final VerificationCode verificationCode;

    @NotNull
    private final Purpose purpose;

    @NotNull
    private final DeliveryId deliveryId;

    public SendVerificationMailCommand(Email email, VerificationCode verificationCode, Purpose purpose,
                                       DeliveryId deliveryId) {
        this.email = email;
        this.verificationCode = verificationCode;
        this.purpose = purpose;
        this.deliveryId = deliveryId;
        this.validateSelf();
    }

    public enum Purpose { SIGN_UP, LOGIN }
}

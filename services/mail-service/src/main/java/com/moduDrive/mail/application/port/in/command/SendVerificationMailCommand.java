package com.moduDrive.mail.application.port.in.command;

import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode
public class SendVerificationMailCommand {

    private final String email;
    private final String verificationCode;
    private final Purpose purpose;

    private final String deliveryId;

    public SendVerificationMailCommand(String email, String verificationCode, Purpose purpose, String deliveryId) {
        this.email = email;
        this.verificationCode = verificationCode;
        this.purpose = purpose;
        this.deliveryId = deliveryId;
    }

    public enum Purpose { SIGN_UP, LOGIN }
}

package com.moduDrive.mail.application.port.out;

/** 시간 초과로 끝났지만 메일은 나갔을 수 있다 */
public class MailOutcomeUnknownException extends RuntimeException {

    public MailOutcomeUnknownException(Throwable cause) {
        super(cause);
    }
}

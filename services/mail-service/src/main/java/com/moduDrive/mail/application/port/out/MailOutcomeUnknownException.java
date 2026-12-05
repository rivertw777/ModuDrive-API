package com.moduDrive.mail.application.port.out;

/** The send timed out and may still go out. */
public class MailOutcomeUnknownException extends RuntimeException {

    public MailOutcomeUnknownException(Throwable cause) {
        super(cause);
    }
}

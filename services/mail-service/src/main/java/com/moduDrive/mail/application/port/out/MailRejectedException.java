package com.moduDrive.mail.application.port.out;

/** The provider refused the mail or it couldn't be built; a retry fails the same way. */
public class MailRejectedException extends RuntimeException {

    /** Without the provider's message, which can quote the recipient's address. */
    public MailRejectedException(String reason) {
        super(reason);
    }
}

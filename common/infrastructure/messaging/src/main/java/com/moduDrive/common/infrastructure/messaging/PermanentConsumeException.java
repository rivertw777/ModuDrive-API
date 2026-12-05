package com.moduDrive.common.infrastructure.messaging;

/** The downstream refused this exact request; the message goes straight to the DLQ. */
public class PermanentConsumeException extends RuntimeException {

    public PermanentConsumeException(Throwable cause) {
        super(cause.getMessage(), cause);
    }
}

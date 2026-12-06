package com.moduDrive.common.infrastructure.messaging;

/** The broker rejected this message itself (queue missing, payload too large). */
public class PermanentPublishException extends RuntimeException {

    public PermanentPublishException(Throwable cause) {
        super(cause);
    }
}

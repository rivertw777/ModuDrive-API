package com.moduDrive.common.infrastructure.messaging;

/** 재시도하지 않고 메시지를 바로 DLQ로 보낸다 */
public class PermanentConsumeException extends RuntimeException {

    public PermanentConsumeException(Throwable cause) {
        super(cause.getMessage(), cause);
    }
}

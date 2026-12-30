package com.moduDrive.common.core.exception;

/** {@code PermanentFailures}가 재시도 없이 DLQ로 보내도록 IllegalArgumentException을 상속한다 */
public class InvalidValueException extends IllegalArgumentException {

    public InvalidValueException(String message) {
        super(message);
    }
}

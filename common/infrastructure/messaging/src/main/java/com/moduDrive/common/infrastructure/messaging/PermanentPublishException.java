package com.moduDrive.common.infrastructure.messaging;

/** 큐가 없거나 본문이 너무 큰 경우처럼 다시 보내도 실패한다 */
public class PermanentPublishException extends RuntimeException {

    public PermanentPublishException(Throwable cause) {
        super(cause);
    }
}

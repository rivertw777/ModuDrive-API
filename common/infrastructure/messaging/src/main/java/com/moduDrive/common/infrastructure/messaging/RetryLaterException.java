package com.moduDrive.common.infrastructure.messaging;

import java.time.Duration;

/** 작업이 반영됐는지 아직 알 수 없을 때 던지며 {@link #delay()} 뒤에 다시 전달된다 */
public class RetryLaterException extends RuntimeException {

    private final Duration delay;

    public RetryLaterException(Duration delay, Throwable cause) {
        super("Retry no sooner than " + delay, cause);
        this.delay = delay;
    }

    public Duration delay() {
        return delay;
    }
}

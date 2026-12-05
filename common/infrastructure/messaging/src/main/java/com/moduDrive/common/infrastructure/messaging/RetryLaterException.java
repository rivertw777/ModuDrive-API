package com.moduDrive.common.infrastructure.messaging;

import java.time.Duration;

/** The consumer can't tell yet whether its work took effect; redeliver after {@link #delay()}. */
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

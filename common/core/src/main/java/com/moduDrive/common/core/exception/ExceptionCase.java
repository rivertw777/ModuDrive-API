package com.moduDrive.common.core.exception;

import org.springframework.http.HttpStatus;

public interface ExceptionCase {
    HttpStatus getHttpStatus();
    String getMessage();

    /** A 503 caused by a dependency (S3), answered with {@code X-Dependency-Unavailable}. */
    default boolean isDependencyUnavailable() {
        return false;
    }
}

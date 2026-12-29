package com.moduDrive.common.core.exception;

import org.springframework.http.HttpStatus;

public interface ExceptionCase {
    HttpStatus getHttpStatus();
    String getMessage();

    /** S3 같은 의존성 때문에 난 503이면 true이며 응답에 {@code X-Dependency-Unavailable}이 붙는다 */
    default boolean isDependencyUnavailable() {
        return false;
    }
}

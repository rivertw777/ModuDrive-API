package com.moduDrive.common.infrastructure.resilience4j;

import com.moduDrive.common.core.exception.BusinessException;
import feign.FeignException;
import feign.RetryableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.extern.slf4j.Slf4j;

import java.net.SocketTimeoutException;

@Slf4j
public class FeignFallbackUtils {

    private FeignFallbackUtils() {
    }

    public static <T> T handleFallback(Throwable cause) {
        // 서킷이 열리면 모든 호출이 여기로 오고 서킷과 재시도가 이미 WARN을 남긴다
        log.debug("Fallback triggered for {}", cause.getClass().getSimpleName());

        if (cause instanceof CallNotPermittedException) {
            throw new BusinessException(CircuitBreakerExceptionCase.SERVICE_IS_OPEN);
        }
        // gateway가 시간 초과에 주는 응답과 맞춘다
        else if (cause instanceof RetryableException && cause.getCause() instanceof SocketTimeoutException
                || cause instanceof FeignException.GatewayTimeout) {
            throw new BusinessException(CircuitBreakerExceptionCase.CONNECTION_TIMEOUT);
        }
        else if (cause instanceof FeignException.ServiceUnavailable
                || cause instanceof FeignException.BadGateway
                || cause instanceof RetryableException) {
            throw new BusinessException(CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE);
        }
        else if (cause instanceof FeignException) {
            throw (FeignException) cause;
        } else {
            throw new BusinessException(CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE);
        }
    }
}

package com.moduDrive.common.infrastructure.resilience4j;

import feign.RetryableException;
import org.apache.hc.client5.http.ConnectTimeoutException;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.util.function.Predicate;

/**
 * 요청이 나가지 않은 연결 실패만 재시도한다. 503은 Service Connect가
 * 이미 재시도했고 읽기 시간 초과는 서비스가 바쁜 상태다.
 */
public class RetryOnConnectFailure implements Predicate<Throwable> {

    @Override
    public boolean test(Throwable throwable) {
        if (!(throwable instanceof RetryableException)) {
            return false;
        }
        Throwable cause = throwable.getCause();

        return cause instanceof ConnectException
                || cause instanceof ConnectTimeoutException
                || cause instanceof NoRouteToHostException
                || cause instanceof UnknownHostException;
    }
}

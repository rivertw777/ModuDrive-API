package com.moduDrive.common.infrastructure.resilience4j;

import feign.RetryableException;
import org.apache.hc.client5.http.ConnectTimeoutException;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.util.function.Predicate;

/**
 * Retries only connect failures, where the request was never sent. Not 503s (Service Connect already
 * retried them) and not read timeouts (the service is busy, not unreachable).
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

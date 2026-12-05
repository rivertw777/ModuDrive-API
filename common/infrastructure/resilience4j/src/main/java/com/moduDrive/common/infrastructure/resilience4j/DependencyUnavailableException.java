package com.moduDrive.common.infrastructure.resilience4j;

import feign.FeignException;
import feign.Request;

import java.util.Collection;
import java.util.Map;

/** A 503 caused by the other service's dependency (S3), ignored by circuits that list it. */
public class DependencyUnavailableException extends FeignException.ServiceUnavailable {

    public DependencyUnavailableException(String message, Request request, byte[] body,
                                          Map<String, Collection<String>> headers) {
        super(message, request, body, headers);
    }
}

package com.moduDrive.common.infrastructure.resilience4j;

import feign.FeignException;
import feign.Request;

import java.util.Collection;
import java.util.Map;

/** 다른 서비스의 의존성(S3)이 원인인 503이며, 이를 제외 목록에 둔 서킷은 세지 않는다 */
public class DependencyUnavailableException extends FeignException.ServiceUnavailable {

    public DependencyUnavailableException(String message, Request request, byte[] body,
                                          Map<String, Collection<String>> headers) {
        super(message, request, body, headers);
    }
}

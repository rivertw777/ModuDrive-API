package com.moduDrive.common.infrastructure.resilience4j;

import com.moduDrive.common.core.web.GlobalExceptionHandler;
import feign.Response;
import feign.codec.ErrorDecoder;

import java.io.IOException;

public class DependencyUnavailableErrorDecoder implements ErrorDecoder {

    private final ErrorDecoder fallback = new ErrorDecoder.Default();

    @Override
    public Exception decode(String methodKey, Response response) {
        if (response.status() == 503 && response.headers().containsKey(GlobalExceptionHandler.DEPENDENCY_UNAVAILABLE_HEADER)) {
            byte[] body = new byte[0];
            try {
                if (response.body() != null) {
                    body = response.body().asInputStream().readAllBytes();
                }
            } catch (IOException ignored) {
                // 본문은 전달할 메시지일 뿐이라 읽지 못해도 상태 코드로 판단한다
            }
            return new DependencyUnavailableException("[503] " + methodKey, response.request(), body, response.headers());
        }
        return fallback.decode(methodKey, response);
    }
}

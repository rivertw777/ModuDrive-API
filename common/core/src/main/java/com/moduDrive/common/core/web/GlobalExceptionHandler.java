package com.moduDrive.common.core.web;

import com.moduDrive.common.core.exception.BusinessException;
import feign.FeignException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.BindingResult;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.util.DisconnectedClientHelper;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Set;

@Slf4j
@ControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    /** Retry-After on every 503, the gateway's included. Matches the circuit breaker's
     * waitDurationInOpenState, so a client that waits this long retries as the circuit lets a probe through. */
    public static final String RETRY_AFTER_SECONDS = "10";

    /** Set on a 503 caused by a dependency (S3) rather than this service, so callers' circuits don't
     * count it. A 503 without it (DB down, no healthy instance) still counts. */
    public static final String DEPENDENCY_UNAVAILABLE_HEADER = "X-Dependency-Unavailable";

    private static final String FEIGN_ERROR_MESSAGE = "외부 서비스 오류";

    private final JsonMapper jsonMapper;

    // Registered at 0 on startup: increase() misses a counter's first sample.
    private final Counter statementCancelled = Metrics.counter("modudrive.db.query.cancelled", "reason", "statement");
    private final Counter lockCancelled = Metrics.counter("modudrive.db.query.cancelled", "reason", "lock");

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Object>> handleBusinessException(BusinessException e) {
        ApiResponse<Object> response = e.getData() != null
                ? ApiResponse.error(e.getExceptionCase(), e.getData())
                : ApiResponse.error(e.getExceptionCase());
        ResponseEntity.BodyBuilder builder = retryAfter(response);
        if (e.getExceptionCase().isDependencyUnavailable()) {
            builder.header(DEPENDENCY_UNAVAILABLE_HEADER, "true");
        }
        return builder.body(response);
    }

    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> handleMethodArgumentNotValidException(BindingResult bindingResult) {
        String message = bindingResult.getAllErrors().get(0).getDefaultMessage();
        ApiResponse<Object> response = ApiResponse.error(HttpStatus.BAD_REQUEST, message);
        return ResponseEntity
                .status(response.getStatus())
                .body(response);
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<ApiResponse<Object>> handleFeignException(FeignException feignException) {
        String responseJson = feignException.contentUTF8();
        if (responseJson == null || responseJson.isBlank()) {
            ApiResponse<Object> response = ApiResponse.error(HttpStatus.INTERNAL_SERVER_ERROR, FEIGN_ERROR_MESSAGE);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
        HttpStatus status = HttpStatus.resolve(feignException.status());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        ApiResponse<Object> response = ApiResponse.error(status, messageOf(responseJson));
        return ResponseEntity.status(status).body(response);
    }

    // A body that isn't our ApiResponse, like a proxy's HTML error page, still gets an ApiResponse back.
    private String messageOf(String responseJson) {
        try {
            JsonNode message = jsonMapper.readTree(responseJson).path("message");
            return message.isString() ? message.asString() : FEIGN_ERROR_MESSAGE;
        } catch (JacksonException e) {
            return FEIGN_ERROR_MESSAGE;
        }
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Object>> handleIllegalArgumentException(IllegalArgumentException e) {
        ApiResponse<Object> response = ApiResponse.error(HttpStatus.BAD_REQUEST, e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> handleHttpMessageNotReadableException(HttpMessageNotReadableException e) {
        ApiResponse<Object> response = ApiResponse.error(HttpStatus.BAD_REQUEST, "요청 본문을 읽을 수 없습니다.");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Object>> handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException e) {
        String message = "잘못된 요청 파라미터입니다: " + e.getName();
        ApiResponse<Object> response = ApiResponse.error(HttpStatus.BAD_REQUEST, message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    // The client used a method the path doesn't take (GET on a POST-only endpoint). Without this the
    // catch-all below answers 500, which the gateway's error-rate alert reads as an outage.
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Object>> handleHttpRequestMethodNotSupportedException(HttpRequestMethodNotSupportedException e) {
        ApiResponse<Object> response = ApiResponse.error(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다.");
        Set<HttpMethod> supported = e.getSupportedHttpMethods();
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .allow(supported == null ? new HttpMethod[0] : supported.toArray(HttpMethod[]::new))
                .body(response);
    }

    // DB or Redis unreachable. 503, not 500, so a caller's circuit breaker counts it and its retry resends it.
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    public ResponseEntity<ApiResponse<Object>> handleInfrastructureUnavailable(Exception e) {
        log.error("Infrastructure unavailable", e);
        ApiResponse<Object> response = ApiResponse.error(
                HttpStatus.SERVICE_UNAVAILABLE,
                "일시적으로 서비스를 이용할 수 없습니다. 잠시 후 다시 시도해 주세요."
        );
        return retryAfter(response).body(response);
    }

    // statement_timeout, lock_timeout or a broken deadlock. A retry can pass, so 503.
    // WARN with the stack trace: it carries the SQL to tune.
    @ExceptionHandler({QueryTimeoutException.class, PessimisticLockingFailureException.class})
    public ResponseEntity<ApiResponse<Object>> handleStatementCancelled(DataAccessException e) {
        log.warn("Query cancelled: statement or lock wait timed out", e);
        (e instanceof QueryTimeoutException ? statementCancelled : lockCancelled).increment();
        ApiResponse<Object> response = ApiResponse.error(
                HttpStatus.SERVICE_UNAVAILABLE,
                "요청이 몰려 처리하지 못했습니다. 잠시 후 다시 시도해 주세요."
        );
        return retryAfter(response).body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleGlobalException(Exception e) {
        // The client hung up (cancelled download, closed tab): there's no one left to answer.
        if (DisconnectedClientHelper.isClientDisconnectedException(e)) {
            return null;
        }
        // Keep Spring's own 4xx status, or scanners probing random paths would trip the error-rate alert.
        if (e instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
            HttpStatus status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
            String message = status == HttpStatus.NOT_FOUND ? "요청한 경로를 찾을 수 없습니다." : "잘못된 요청입니다.";
            ApiResponse<Object> response = ApiResponse.error(status, message);
            return ResponseEntity.status(status).body(response);
        }
        // Never echo e.getMessage(), since it can carry infra detail like DB constraint names.
        log.error("Unhandled exception", e);
        ApiResponse<Object> response = ApiResponse.error(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "서버 오류가 발생했습니다."
        );
        return ResponseEntity
                .status(response.getStatus())
                .body(response);
    }

    // The missing header is one the gateway sets, so its name stays internal.
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingRequestHeaderException(MissingRequestHeaderException e) {
        ApiResponse<Object> response = ApiResponse.error(HttpStatus.BAD_REQUEST, "필수 요청 헤더가 없습니다.");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingServletRequestParameterException(MissingServletRequestParameterException e) {
        String message = "필수 요청 파라미터가 없습니다: " + e.getParameterName();
        ApiResponse<Object> response = ApiResponse.error(HttpStatus.BAD_REQUEST, message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    private static ResponseEntity.BodyBuilder retryAfter(ApiResponse<Object> response) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(response.getStatus());
        if (response.getStatus() == HttpStatus.SERVICE_UNAVAILABLE) {
            builder.header(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS);
        }
        return builder;
    }
}

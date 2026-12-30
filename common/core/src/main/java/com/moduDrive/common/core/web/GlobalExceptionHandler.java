package com.moduDrive.common.core.web;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.core.exception.InvalidValueException;
import feign.FeignException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import jakarta.validation.ConstraintViolationException;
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

    /** 서킷의 waitDurationInOpenState와 같아야 재시도가 서킷이 시험 호출을 받는 시점에 맞는다 */
    public static final String RETRY_AFTER_SECONDS = "10";

    /** S3 같은 의존성 때문에 난 503을 호출자의 서킷이 이 서비스의 실패로 세지 않게 한다 */
    public static final String DEPENDENCY_UNAVAILABLE_HEADER = "X-Dependency-Unavailable";

    private static final String FEIGN_ERROR_MESSAGE = "외부 서비스 오류";

    private final JsonMapper jsonMapper;

    // increase()가 카운터의 첫 증가를 놓치므로 기동 시 0으로 등록한다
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

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Object>> handleConstraintViolationException(ConstraintViolationException e) {
        String message = e.getConstraintViolations().iterator().next().getMessage();
        ApiResponse<Object> response = ApiResponse.error(HttpStatus.BAD_REQUEST, message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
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

    // 프록시의 HTML 오류 페이지처럼 ApiResponse가 아닌 본문도 올 수 있다
    private String messageOf(String responseJson) {
        try {
            JsonNode message = jsonMapper.readTree(responseJson).path("message");
            return message.isString() ? message.asString() : FEIGN_ERROR_MESSAGE;
        } catch (JacksonException e) {
            return FEIGN_ERROR_MESSAGE;
        }
    }

    @ExceptionHandler(InvalidValueException.class)
    public ResponseEntity<ApiResponse<Object>> handleInvalidValueException(InvalidValueException e) {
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

    // 없으면 아래 공통 핸들러가 500으로 답해 gateway 오류율 알림이 울린다
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Object>> handleHttpRequestMethodNotSupportedException(HttpRequestMethodNotSupportedException e) {
        ApiResponse<Object> response = ApiResponse.error(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다.");
        Set<HttpMethod> supported = e.getSupportedHttpMethods();
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .allow(supported == null ? new HttpMethod[0] : supported.toArray(HttpMethod[]::new))
                .body(response);
    }

    // 500이 아닌 503이어야 호출자의 서킷 브레이커가 실패로 센다
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    public ResponseEntity<ApiResponse<Object>> handleInfrastructureUnavailable(Exception e) {
        log.error("Infrastructure unavailable", e);
        ApiResponse<Object> response = ApiResponse.error(
                HttpStatus.SERVICE_UNAVAILABLE,
                "일시적으로 서비스를 이용할 수 없습니다. 잠시 후 다시 시도해 주세요."
        );
        return retryAfter(response).body(response);
    }

    // 재시도하면 성공할 수 있어 503으로 답하고, 튜닝할 SQL이 스택 트레이스에 있어 함께 남긴다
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
        // 클라이언트가 이미 연결을 끊어 응답을 받을 상대가 없다
        if (DisconnectedClientHelper.isClientDisconnectedException(e)) {
            return null;
        }
        // 4xx를 유지해야 임의 경로를 훑는 스캐너가 오류율 알림을 울리지 않는다
        if (e instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
            HttpStatus status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
            String message = status == HttpStatus.NOT_FOUND ? "요청한 경로를 찾을 수 없습니다." : "잘못된 요청입니다.";
            ApiResponse<Object> response = ApiResponse.error(status, message);
            return ResponseEntity.status(status).body(response);
        }
        // e.getMessage()에는 DB 제약 이름 같은 내부 정보가 있어 응답에 넣지 않는다
        log.error("Unhandled exception", e);
        ApiResponse<Object> response = ApiResponse.error(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "서버 오류가 발생했습니다."
        );
        return ResponseEntity
                .status(response.getStatus())
                .body(response);
    }

    // gateway가 넣는 내부 헤더라서 이름을 응답에 드러내지 않는다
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

package com.moduDrive.common.core.web;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.core.exception.ExceptionCase;
import com.moduDrive.common.core.exception.InvalidValueException;
import com.moduDrive.common.core.validation.SelfValidating;
import feign.FeignException;
import feign.Request;
import feign.Response;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(new JsonMapper());

    @Nested
    @DisplayName("커맨드 검증에 실패했을 때")
    class WhenACommandIsInvalid {

        static class SampleCommand extends SelfValidating<SampleCommand> {

            @NotBlank(message = "이름은 필수입니다")
            private final String name;

            SampleCommand(String name) {
                this.name = name;
                this.validateSelf();
            }
        }

        @Test
        void answers400WithTheConstraintMessage() {
            ConstraintViolationException e =
                    catchThrowableOfType(ConstraintViolationException.class, () -> new SampleCommand(" "));

            ResponseEntity<ApiResponse<Object>> response = handler.handleConstraintViolationException(e);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getMessage()).isEqualTo("이름은 필수입니다");
        }
    }

    @Nested
    @DisplayName("값 객체가 입력을 거절했을 때")
    class WhenAValueObjectRejectsItsInput {

        private final ExceptionHandlerMethodResolver resolver =
                new ExceptionHandlerMethodResolver(GlobalExceptionHandler.class);

        @Test
        void answers400WithTheMessage() {
            InvalidValueException e = new InvalidValueException("이메일은 필수입니다");

            ResponseEntity<ApiResponse<Object>> response = handler.handleInvalidValueException(e);

            assertThat(resolver.resolveMethod(e).getName()).isEqualTo("handleInvalidValueException");
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getMessage()).isEqualTo("이메일은 필수입니다");
        }

        @Test
        @DisplayName("라이브러리가 던진 IllegalArgumentException은 처리되지 않은 예외로 다룬다")
        void leavesOtherIllegalArgumentsToTheGlobalHandler() {
            assertThat(resolver.resolveMethod(new IllegalArgumentException("Page size must not be less than one")).getName())
                    .isEqualTo("handleGlobalException");
        }
    }

    @Nested
    @DisplayName("처리되지 않은 예외가 발생했을 때")
    class WhenUnhandledExceptionOccurs {

        @Test
        void doesNotLeakTheRawExceptionMessage() {
            RuntimeException e = new RuntimeException(
                    "duplicate key value violates unique constraint \"uk_member_email\"");

            ResponseEntity<ApiResponse<Object>> response = handler.handleGlobalException(e);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(response.getBody().getMessage())
                    .isEqualTo("서버 오류가 발생했습니다.")
                    .doesNotContain("uk_member_email");
        }

        @Test
        @DisplayName("Spring이 4xx로 정한 예외(없는 경로 등)는 그 상태로 답한다")
        void keepsTheStatusOfSpringsOwnClientErrors() {
            // NoResourceFoundException은 이 모듈의 클래스패스에 없어 같은 ErrorResponse 계열로 대신한다
            ErrorResponseException e = new ErrorResponseException(HttpStatus.NOT_FOUND);

            ResponseEntity<ApiResponse<Object>> response = handler.handleGlobalException(e);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(response.getBody().getMessage()).isEqualTo("요청한 경로를 찾을 수 없습니다.");
        }

        @Test
        @DisplayName("Spring 예외라도 5xx면 500으로 답한다")
        void stillAnswers500ForSpringsServerErrors() {
            ErrorResponseException e = new ErrorResponseException(HttpStatus.SERVICE_UNAVAILABLE);

            ResponseEntity<ApiResponse<Object>> response = handler.handleGlobalException(e);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        }

        @Test
        @DisplayName("클라이언트가 끊은 것이면 아무것도 쓰지 않는다")
        void answersNothingToAClientThatHungUp() {
            AsyncRequestNotUsableException hungUp = new AsyncRequestNotUsableException("disconnected client");

            assertThat(handler.handleGlobalException(hungUp)).isNull();
            assertThat(handler.handleGlobalException(new RuntimeException("streaming download failed", hungUp))).isNull();
        }
    }

    @Nested
    @DisplayName("DB·Redis에 연결할 수 없을 때")
    class WhenInfrastructureIsUnavailable {

        @Test
        void returns503SoTheCallersCircuitBreakerCountsIt() {
            CannotCreateTransactionException e = new CannotCreateTransactionException(
                    "Could not open JPA EntityManager", new RuntimeException("Connection refused: postgres:5432"));

            ResponseEntity<ApiResponse<Object>> response = handler.handleInfrastructureUnavailable(e);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(response.getBody().getMessage()).doesNotContain("postgres");
            assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("10");
        }
    }

    @Nested
    @DisplayName("BusinessException을 처리할 때")
    class WhenABusinessExceptionIsThrown {

        private BusinessException exception(HttpStatus status) {
            return new BusinessException(new ExceptionCase() {
                public HttpStatus getHttpStatus() { return status; }
                public String getMessage() { return "x"; }
            });
        }

        @Test
        @DisplayName("503이면 서킷이 열려 있는 시간만큼 Retry-After를 붙인다")
        void tellsHowLongToWaitOnA503() {
            ResponseEntity<ApiResponse<Object>> response =
                    handler.handleBusinessException(exception(HttpStatus.SERVICE_UNAVAILABLE));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("10");
        }

        @Test
        @DisplayName("503이 아니면 Retry-After를 붙이지 않는다")
        void sendsNoRetryAfterOtherwise() {
            ResponseEntity<ApiResponse<Object>> response =
                    handler.handleBusinessException(exception(HttpStatus.TOO_MANY_REQUESTS));

            assertThat(response.getHeaders().containsHeader(HttpHeaders.RETRY_AFTER)).isFalse();
        }

        @Test
        @DisplayName("의존 대상(S3) 때문인 503이면 X-Dependency-Unavailable을 붙인다")
        void marksA503CausedByADependency() {
            // given
            BusinessException e = new BusinessException(new ExceptionCase() {
                public HttpStatus getHttpStatus() { return HttpStatus.SERVICE_UNAVAILABLE; }
                public String getMessage() { return "x"; }
                public boolean isDependencyUnavailable() { return true; }
            });

            // when
            ResponseEntity<ApiResponse<Object>> response = handler.handleBusinessException(e);

            // then
            assertThat(response.getHeaders().getFirst(GlobalExceptionHandler.DEPENDENCY_UNAVAILABLE_HEADER)).isEqualTo("true");
            assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("10");
        }

        @Test
        @DisplayName("서비스 자신의 503에는 X-Dependency-Unavailable을 붙이지 않는다")
        void leavesTheServicesOwn503Unmarked() {
            ResponseEntity<ApiResponse<Object>> response =
                    handler.handleBusinessException(exception(HttpStatus.SERVICE_UNAVAILABLE));

            assertThat(response.getHeaders().containsHeader(GlobalExceptionHandler.DEPENDENCY_UNAVAILABLE_HEADER)).isFalse();
        }
    }

    @Nested
    @DisplayName("다른 서비스 호출이 에러로 끝났을 때")
    class WhenAFeignCallFails {

        @Test
        @DisplayName("상대의 상태와 메시지를 그대로 전한다")
        void passesOnTheStatusAndMessage() {
            ResponseEntity<ApiResponse<Object>> response =
                    handler.handleFeignException(feignError(404, "{\"status\":\"NOT_FOUND\",\"message\":\"회원이 없습니다.\"}"));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(response.getBody().getMessage()).isEqualTo("회원이 없습니다.");
        }

        @Test
        @DisplayName("본문이 JSON이 아니어도 ApiResponse로 답한다")
        void answersWithAnApiResponseForANonJsonBody() {
            ResponseEntity<ApiResponse<Object>> response =
                    handler.handleFeignException(feignError(502, "<html><body>Bad Gateway</body></html>"));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
            assertThat(response.getBody().getMessage()).isEqualTo("외부 서비스 오류");
        }

        @Test
        @DisplayName("message가 문자열이 아니면 기본 메시지로 답한다")
        void usesTheDefaultMessageWhenItIsNotText() {
            ResponseEntity<ApiResponse<Object>> response =
                    handler.handleFeignException(feignError(400, "{\"message\":{\"field\":\"email\"}}"));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getMessage()).isEqualTo("외부 서비스 오류");
        }

        @Test
        @DisplayName("표준에 없는 상태 코드는 500으로 답한다")
        void answers500ForAnUnknownStatus() {
            ResponseEntity<ApiResponse<Object>> response =
                    handler.handleFeignException(feignError(599, "{\"message\":\"x\"}"));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        }

        @Test
        @DisplayName("본문이 비어 있으면 500으로 답한다")
        void answers500ForAnEmptyBody() {
            ResponseEntity<ApiResponse<Object>> response = handler.handleFeignException(feignError(503, ""));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(response.getBody().getMessage()).isEqualTo("외부 서비스 오류");
        }

        private FeignException feignError(int status, String body) {
            Request request = Request.create(Request.HttpMethod.GET, "http://member-service/internal",
                    Map.of(), null, StandardCharsets.UTF_8, null);
            Response response = Response.builder()
                    .status(status)
                    .request(request)
                    .headers(Map.of())
                    .body(body, StandardCharsets.UTF_8)
                    .build();
            return FeignException.errorStatus("MemberClient#find", response);
        }
    }

    @Nested
    @DisplayName("필수 헤더나 파라미터가 없을 때")
    class WhenAHeaderOrParameterIsMissing {

        @Test
        @DisplayName("내부 헤더 이름을 드러내지 않는다")
        void doesNotRevealTheHeaderName() throws NoSuchMethodException {
            MethodParameter parameter = new MethodParameter(
                    WhenAHeaderOrParameterIsMissing.class.getDeclaredMethod("handler", UUID.class), 0);

            ResponseEntity<ApiResponse<Object>> response = handler.handleMissingRequestHeaderException(
                    new MissingRequestHeaderException("X_USER_ID", parameter));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getMessage())
                    .isEqualTo("필수 요청 헤더가 없습니다.")
                    .doesNotContain("X_USER_ID");
        }

        @Test
        @DisplayName("빠진 파라미터 이름만 알려준다")
        void namesOnlyTheMissingParameter() {
            ResponseEntity<ApiResponse<Object>> response = handler.handleMissingServletRequestParameterException(
                    new MissingServletRequestParameterException("path", "String"));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getMessage()).isEqualTo("필수 요청 파라미터가 없습니다: path");
        }

        @SuppressWarnings("unused")
        private void handler(UUID userId) {
        }
    }

    @Nested
    @DisplayName("요청 본문을 파싱할 수 없을 때")
    class WhenRequestBodyIsUnreadable {

        @Test
        void returns400InsteadOf500() {
            HttpMessageNotReadableException e =
                    new HttpMessageNotReadableException("broken json", (HttpInputMessage) null);

            ResponseEntity<ApiResponse<Object>> response = handler.handleHttpMessageNotReadableException(e);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Nested
    @DisplayName("경로/쿼리 파라미터 타입이 맞지 않을 때")
    class WhenParameterTypeMismatches {

        @Test
        void returns400InsteadOf500() {
            MethodArgumentTypeMismatchException e =
                    new MethodArgumentTypeMismatchException("abc", Integer.class, "chunkIndex", null, null);

            ResponseEntity<ApiResponse<Object>> response = handler.handleMethodArgumentTypeMismatchException(e);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getMessage()).contains("chunkIndex");
        }
    }

    @Nested
    @DisplayName("경로가 지원하지 않는 HTTP 메서드로 요청했을 때")
    class WhenMethodIsNotSupported {

        @Test
        void returns405WithTheAllowedMethodsInsteadOf500() {
            HttpRequestMethodNotSupportedException e = new HttpRequestMethodNotSupportedException("GET", Set.of("POST"));

            ResponseEntity<ApiResponse<Object>> response = handler.handleHttpRequestMethodNotSupportedException(e);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
            assertThat(response.getHeaders().getAllow()).containsExactly(HttpMethod.POST);
        }
    }

    @Nested
    @DisplayName("DB가 쿼리나 잠금 대기를 시간 제한으로 끊었을 때")
    class WhenStatementIsCancelled {

        @Test
        void answers503WithRetryAfterForAStatementTimeout() {
            ResponseEntity<ApiResponse<Object>> response = handler.handleStatementCancelled(
                    new QueryTimeoutException("ERROR: canceling statement due to statement timeout"));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER))
                    .isEqualTo(GlobalExceptionHandler.RETRY_AFTER_SECONDS);
            assertThat(response.getBody().getMessage()).doesNotContain("statement");
        }

        @Test
        void answers503ForALockWaitTimeout() {
            ResponseEntity<ApiResponse<Object>> response = handler.handleStatementCancelled(
                    new CannotAcquireLockException("ERROR: canceling statement due to lock timeout"));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(response.getHeaders().containsHeader(GlobalExceptionHandler.DEPENDENCY_UNAVAILABLE_HEADER)).isFalse();
        }

        @Test
        void countsEachCancellationByReason() {
            SimpleMeterRegistry registry = new SimpleMeterRegistry();
            Metrics.addRegistry(registry);
            try {
                handler.handleStatementCancelled(new QueryTimeoutException("statement timeout"));
                handler.handleStatementCancelled(new CannotAcquireLockException("lock timeout"));
                handler.handleStatementCancelled(new CannotAcquireLockException("lock timeout"));

                assertThat(registry.counter("modudrive.db.query.cancelled", "reason", "statement").count()).isEqualTo(1);
                assertThat(registry.counter("modudrive.db.query.cancelled", "reason", "lock").count()).isEqualTo(2);
            } finally {
                Metrics.removeRegistry(registry);
            }
        }
    }
}

package com.moduDrive.auth.adapter.in.warmup;

import com.moduDrive.common.api.auth.SessionCookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class AuthWarmupRunnerTest {

    private static final String LOGIN = "http://localhost:8080/api/v1/auth/login";
    private static final String VALIDATE = "http://localhost:8080/internal/v1/auth/sessions/validate";

    private static final RetryPolicy NO_RETRY = RetryPolicy.withMaxRetries(0);

    private final MockEnvironment environment = new MockEnvironment().withProperty("local.server.port", "8080");
    private RestClient.Builder builder;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
    }

    @Nested
    @DisplayName("member-service가 없는 이메일을 거절할 때")
    class WhenRejected {

        @Test
        void runsEveryRoundWithANewAddress() {
            Set<String> emails = new HashSet<>();
            server.expect(times(AuthWarmupRunner.ROUNDS), requestTo(LOGIN))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("Cookie", startsWith(SessionCookie.DEVICE_NAME + "=")))
                    .andExpect(request -> emails.add(((MockClientHttpRequest) request).getBodyAsString()))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
            server.expect(times(AuthWarmupRunner.ROUNDS), requestTo(VALIDATE))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

            new AuthWarmupRunner(builder, environment, NO_RETRY).run(null);

            server.verify();
            assertThat(emails).hasSize(AuthWarmupRunner.ROUNDS).allMatch(body -> body.contains("@modudrive.invalid"));
        }
    }

    @Nested
    @DisplayName("member-service가 응답하지 않을 때")
    class WhenMemberServiceIsDown {

        @Test
        void stopsAfterTheFirstFailure() {
            server.expect(once(), requestTo(LOGIN)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
            server.expect(never(), requestTo(VALIDATE));

            assertThatCode(() -> new AuthWarmupRunner(builder, environment, NO_RETRY).run(null)).doesNotThrowAnyException();

            server.verify();
        }

        @Test
        @DisplayName("잠깐 503이었다가 살아나면 처음부터 다시 돌아 끝까지 마친다")
        void runsAgainAfterABriefOutage() {
            server.expect(times(AuthWarmupRunner.ROUNDS + 1), requestTo(LOGIN))
                    .andRespond(new FailOnce(HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.UNAUTHORIZED));
            server.expect(times(AuthWarmupRunner.ROUNDS), requestTo(VALIDATE))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

            new AuthWarmupRunner(builder, environment, RetryPolicy.builder().maxRetries(1).delay(Duration.ZERO).build())
                    .run(null);

            server.verify();
        }
    }

    private static final class FailOnce implements ResponseCreator {

        private final HttpStatus first;
        private final HttpStatus rest;
        private boolean failed;

        FailOnce(HttpStatus first, HttpStatus rest) {
            this.first = first;
            this.rest = rest;
        }

        @Override
        public ClientHttpResponse createResponse(ClientHttpRequest request) throws IOException {
            HttpStatus status = failed ? rest : first;
            failed = true;
            return withStatus(status).createResponse(request);
        }
    }
}

package com.moduDrive.member.adapter.in.warmup;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MemberWarmupRunnerTest {

    private static final RetryPolicy NO_RETRY = RetryPolicy.withMaxRetries(0);

    private static final String AUTHENTICATE = "http://localhost:8080/internal/v1/member/authenticate";
    private static final String FIND = "http://localhost:8080/api/v1/member/find";
    private static final String FIND_BY_EMAIL =
            "http://localhost:8080/api/v1/member/find-by-email?email=warmup%40modudrive.invalid";

    private final UUID warmupMemberId = UUID.randomUUID();
    private final MockEnvironment environment = new MockEnvironment().withProperty("local.server.port", "8080");
    private RestClient.Builder builder;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
    }

    @Nested
    @DisplayName("웜업 계정이 설정돼 있을 때")
    class WhenAccountIsSet {

        @Test
        void authenticatesAndReadsTheAccountEveryRound() {
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(AUTHENTICATE))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(jsonPath("$.email").value("warmup@modudrive.invalid"))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(FIND))
                    .andExpect(header("X_USER_ID", warmupMemberId.toString()))
                    .andRespond(withSuccess());
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(FIND_BY_EMAIL))
                    .andRespond(withStatus(HttpStatus.BAD_REQUEST));

            new MemberWarmupRunner(builder, environment, warmupMemberId, null, null, NO_RETRY).run(null);

            server.verify();
        }

        @Test
        void stopsWithoutFailingStartupOnAServerError() {
            server.expect(once(), requestTo(AUTHENTICATE)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
            server.expect(never(), requestTo(FIND));

            assertThatCode(() -> new MemberWarmupRunner(builder, environment, warmupMemberId, null, null, NO_RETRY).run(null))
                    .doesNotThrowAnyException();

            server.verify();
        }
    }

    @Nested
    @DisplayName("웜업 계정의 비밀번호가 설정돼 있을 때")
    class WhenPasswordIsSet {

        @Test
        void alsoAuthenticatesTheAccountEveryRound() {
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(AUTHENTICATE))
                    .andExpect(jsonPath("$.email").value("warmup@modudrive.invalid"))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(AUTHENTICATE))
                    .andExpect(jsonPath("$.email").value("me@example.com"))
                    .andExpect(jsonPath("$.password").value("secret"))
                    .andRespond(withSuccess());
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(FIND)).andRespond(withSuccess());
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(FIND_BY_EMAIL))
                    .andRespond(withStatus(HttpStatus.BAD_REQUEST));

            new MemberWarmupRunner(builder, environment, warmupMemberId, "me@example.com", "secret", NO_RETRY).run(null);

            server.verify();
        }

        @Test
        void stopsWithoutFailingStartupWhenThePasswordIsWrong() {
            server.expect(once(), requestTo(AUTHENTICATE))
                    .andExpect(jsonPath("$.email").value("warmup@modudrive.invalid"))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
            server.expect(once(), requestTo(FIND)).andRespond(withSuccess());
            server.expect(once(), requestTo(FIND_BY_EMAIL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));
            server.expect(once(), requestTo(AUTHENTICATE))
                    .andExpect(jsonPath("$.email").value("me@example.com"))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

            assertThatCode(() -> new MemberWarmupRunner(builder, environment, warmupMemberId, "me@example.com",
                    "secret", NO_RETRY).run(null)).doesNotThrowAnyException();

            server.verify();
        }

        @Test
        void skipsTheAccountWhileThePasswordIsThePlaceholder() {
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(AUTHENTICATE))
                    .andExpect(jsonPath("$.email").value("warmup@modudrive.invalid"))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(FIND)).andRespond(withSuccess());
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(FIND_BY_EMAIL))
                    .andRespond(withStatus(HttpStatus.BAD_REQUEST));

            new MemberWarmupRunner(builder, environment, warmupMemberId, "me@example.com", "set-by-hand", NO_RETRY).run(null);

            server.verify();
        }
    }

    @Nested
    @DisplayName("웜업 계정이 없을 때")
    class WhenAccountIsNotSet {

        @Test
        void onlyAuthenticates() {
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(AUTHENTICATE))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
            server.expect(times(MemberWarmupRunner.ROUNDS), requestTo(FIND_BY_EMAIL))
                    .andRespond(withStatus(HttpStatus.BAD_REQUEST));
            server.expect(never(), requestTo(FIND));

            new MemberWarmupRunner(builder, environment, null, null, null, NO_RETRY).run(null);

            server.verify();
        }
    }
}

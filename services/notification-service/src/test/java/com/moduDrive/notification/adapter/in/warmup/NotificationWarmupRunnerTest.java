package com.moduDrive.notification.adapter.in.warmup;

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
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NotificationWarmupRunnerTest {

    private static final RetryPolicy NO_RETRY = RetryPolicy.withMaxRetries(0);

    private static final String LIST = "http://localhost:8080/api/v1/notifications";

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
        void listsTheAccountsNotificationsEveryRound() {
            server.expect(times(NotificationWarmupRunner.ROUNDS), requestTo(LIST))
                    .andExpect(header("X_USER_ID", warmupMemberId.toString()))
                    .andRespond(withSuccess());
            server.expect(times(NotificationWarmupRunner.ROUNDS), requestTo(startsWith(LIST + "/")))
                    .andExpect(method(HttpMethod.PATCH))
                    .andRespond(withStatus(HttpStatus.NOT_FOUND));

            new NotificationWarmupRunner(builder, environment, warmupMemberId, NO_RETRY).run(null);

            server.verify();
        }
    }

    @Nested
    @DisplayName("조회가 실패할 때")
    class WhenListingFails {

        @Test
        void stopsWithoutFailingStartup() {
            server.expect(once(), requestTo(LIST)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

            assertThatCode(() -> new NotificationWarmupRunner(builder, environment, warmupMemberId, NO_RETRY).run(null))
                    .doesNotThrowAnyException();

            server.verify();
        }
    }
}

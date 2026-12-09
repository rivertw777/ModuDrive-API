package com.moduDrive.common.infrastructure.warmup;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class WarmupRunnerTest {

    private static final RetryPolicy TWO_RETRIES = RetryPolicy.builder().maxRetries(2).delay(Duration.ZERO).build();

    @Nested
    @DisplayName("run")
    class Run {

        @Test
        @DisplayName("실패한 회차는 처음부터 다시 돌고, 성공하면 멈춘다")
        void runsAFailedPassAgain() {
            AtomicInteger passes = new AtomicInteger();
            WarmupRunner runner = runner(() -> {
                if (passes.incrementAndGet() < 2) {
                    throw new IllegalStateException("down");
                }
            });

            runner.run(null);

            assertThat(passes).hasValue(2);
        }

        @Test
        @DisplayName("재시도를 다 써도 실패하면 예외 없이 끝나 기동이 계속된다")
        void neverFailsStartup() {
            AtomicInteger passes = new AtomicInteger();
            WarmupRunner runner = runner(() -> {
                passes.incrementAndGet();
                throw new IllegalStateException("down");
            });

            assertThatCode(() -> runner.run(null)).doesNotThrowAnyException();
            assertThat(passes).hasValue(3);
        }
    }

    @Nested
    @DisplayName("send")
    class Send {

        private final RestClient.Builder builder = RestClient.builder();
        private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        private final RestClient self = WarmupRunner.self(builder,
                new MockEnvironment().withProperty("local.server.port", "8080"));

        @Test
        @DisplayName("4xx는 넘어간다")
        void acceptsA4xx() {
            server.expect(requestTo("http://localhost:8080/a")).andRespond(withStatus(HttpStatus.NOT_FOUND));

            assertThatCode(() -> WarmupRunner.send(self.get().uri("/a"))).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("5xx는 던져서 회차를 멈춘다")
        void throwsOnA5xx() {
            server.expect(requestTo("http://localhost:8080/a")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

            assertThatThrownBy(() -> WarmupRunner.send(self.get().uri("/a")))
                    .isInstanceOf(HttpServerErrorException.class);
        }
    }

    @Nested
    @DisplayName("@Warmup")
    class Toggle {

        private final ApplicationContextRunner context = new ApplicationContextRunner()
                .withUserConfiguration(SampleWarmup.class);

        @Test
        @DisplayName("설정이 없으면 러너를 등록한다")
        void registersByDefault() {
            context.run(ctx -> assertThat(ctx).hasSingleBean(SampleWarmup.class));
        }

        @Test
        @DisplayName("modudrive.warmup.enabled=false면 러너를 등록하지 않는다")
        void turnsOff() {
            context.withPropertyValues("modudrive.warmup.enabled=false")
                    .run(ctx -> assertThat(ctx).doesNotHaveBean(SampleWarmup.class));
        }
    }

    @Test
    @DisplayName("비었거나 자리표시 값이면 설정되지 않은 것으로 본다")
    void treatsThePlaceholderAsUnset() {
        assertThat(WarmupRunner.isSet("value")).isTrue();
        assertThat(WarmupRunner.isSet(null)).isFalse();
        assertThat(WarmupRunner.isSet(" ")).isFalse();
        assertThat(WarmupRunner.isSet("set-by-hand")).isFalse();
    }

    private static WarmupRunner runner(Runnable pass) {
        return new WarmupRunner(TWO_RETRIES) {
            @Override
            protected void warmUp() {
                pass.run();
            }
        };
    }

    @Warmup
    static class SampleWarmup extends WarmupRunner {

        SampleWarmup() {
            super(NO_RETRY);
        }

        @Override
        protected void warmUp() {
        }
    }
}

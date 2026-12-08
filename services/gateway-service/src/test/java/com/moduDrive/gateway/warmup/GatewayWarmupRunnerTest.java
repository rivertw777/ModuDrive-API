package com.moduDrive.gateway.warmup;

import com.moduDrive.common.api.auth.SessionCookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class GatewayWarmupRunnerTest {

    private static final String CLIENT_URL = "https://app.example.com";

    private final MockEnvironment environment = new MockEnvironment().withProperty("local.server.port", "8080");
    private final List<ClientRequest> requests = new CopyOnWriteArrayList<>();

    @Nested
    @DisplayName("웜업 계정으로 로그인되면")
    class WhenSignedIn {

        @Test
        @DisplayName("주요 화면과 쓰기 요청을 세션으로 보내고 마지막에 로그아웃한다")
        void sendsPagesWithTheSessionAndLogsOut() {
            run(request -> request.url().getPath().equals("/api/v1/auth/login")
                    ? ClientResponse.create(HttpStatus.OK)
                            .cookie(SessionCookie.NAME, "sess")
                            .build()
                    : ClientResponse.create(HttpStatus.OK).build(), "set");

            ClientRequest login = only("/api/v1/auth/login");
            assertThat(login.headers().getFirst(HttpHeaders.ORIGIN)).isEqualTo(CLIENT_URL);
            assertThat(login.cookies().getFirst(SessionCookie.DEVICE_NAME)).isEqualTo("device");
            for (String page : GatewayWarmupRunner.PAGES) {
                assertThat(requests).filteredOn(r -> (r.url().getPath() + query(r)).equals(page)
                                && "sess".equals(r.cookies().getFirst(SessionCookie.NAME)))
                        .hasSize(GatewayWarmupRunner.ROUNDS);
            }
            assertThat(requests).filteredOn(r -> r.method() == HttpMethod.PATCH)
                    .hasSize(GatewayWarmupRunner.ROUNDS)
                    .allMatch(r -> CLIENT_URL.equals(r.headers().getFirst(HttpHeaders.ORIGIN)));
            ClientRequest logout = only("/api/v1/auth/logout");
            assertThat(logout.cookies().getFirst(SessionCookie.NAME)).isEqualTo("sess");
            assertThat(requests.getLast()).isSameAs(logout);
        }
    }

    @Nested
    @DisplayName("로그인이 안 되면")
    class WhenNotSignedIn {

        @Test
        @DisplayName("기기 인증이 다시 필요하면 거절되는 요청만 보낸다")
        void sendsOnlyRejectedRequestsWhenTheDeviceIsUnknown() {
            run(request -> ClientResponse.create(HttpStatus.OK).build(), "set");

            assertThat(only("/api/v1/auth/login")).isNotNull();
            assertThat(requests).noneMatch(r -> r.url().getPath().equals("/api/v1/auth/logout"));
            assertThat(requests).hasSize(GatewayWarmupRunner.ROUNDS * 2 + 1);
        }

        @Test
        @DisplayName("계정 값이 자리표시 값이면 로그인하지 않는다")
        void doesNotSignInWithPlaceholders() {
            run(request -> ClientResponse.create(HttpStatus.OK).build(), "set-by-hand");

            assertThat(requests).hasSize(GatewayWarmupRunner.ROUNDS * 2)
                    .noneMatch(r -> r.url().getPath().startsWith("/api/v1/auth/"));
        }

        @Test
        @DisplayName("서버 오류가 나면 멈추고 기동은 계속한다")
        void stopsOnAServerError() {
            assertThatCode(() -> run(request -> ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).build(), "set"))
                    .doesNotThrowAnyException();

            assertThat(requests).hasSize(1);
        }

        @Test
        @DisplayName("로그인이 잠깐 503이면 처음부터 다시 돌아 로그인 후 요청까지 보낸다")
        void runsAgainWhenSignInBrieflyFails() {
            AtomicInteger logins = new AtomicInteger();
            run(request -> !request.url().getPath().equals("/api/v1/auth/login")
                    ? ClientResponse.create(HttpStatus.OK).build()
                    : logins.getAndIncrement() == 0
                            ? ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).build()
                            : ClientResponse.create(HttpStatus.OK).cookie(SessionCookie.NAME, "sess").build(),
                    "set", RetryPolicy.builder().maxRetries(1).delay(Duration.ZERO).build());

            assertThat(logins).hasValue(2);
            assertThat(requests).filteredOn(r -> r.url().getPath().equals("/api/v1/auth/logout")).hasSize(1);
        }
    }

    private void run(Function<ClientRequest, ClientResponse> answer, String password) {
        run(answer, password, RetryPolicy.withMaxRetries(0));
    }

    private void run(Function<ClientRequest, ClientResponse> answer, String password, RetryPolicy retryPolicy) {
        WebClient.Builder builder = WebClient.builder().exchangeFunction(request -> {
            requests.add(request);
            return Mono.just(answer.apply(request));
        });
        new GatewayWarmupRunner(builder, environment, CLIENT_URL, "warmup@example.com", password, "device",
                retryPolicy).run(null);
    }

    private ClientRequest only(String path) {
        List<ClientRequest> matched = requests.stream().filter(r -> r.url().getPath().equals(path)).toList();
        assertThat(matched).hasSize(1);
        return matched.getFirst();
    }

    private static String query(ClientRequest request) {
        return request.url().getQuery() == null ? "" : "?" + request.url().getQuery();
    }
}

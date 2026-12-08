package com.moduDrive.member.adapter.in.warmup;

import com.moduDrive.common.api.dto.member.AuthenticateMemberRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.UUID;

/**
 * Sends the login check, the share dialog's address check and a member lookup to this service's own endpoints
 * before readiness turns ready,
 * so the first real login doesn't pay for class loading in the web layer, the query and the hash check.
 * The lookup reads the warmup account so a real row goes through the mapping and the JSON response too, and
 * with its password the login check also takes the path of a real login, which an unknown address never reaches.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class MemberWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;
    // The .invalid domain can never receive the verification mail, so nobody can sign up with it.
    private static final AuthenticateMemberRequest UNKNOWN_MEMBER =
            new AuthenticateMemberRequest("warmup@modudrive.invalid", "warmup-password");
    // What the infrastructure holds until someone sets the real value.
    private static final String PLACEHOLDER = "set-by-hand";

    private final RestClient.Builder restClientBuilder;
    private final Environment environment;
    private final UUID warmupMemberId;
    private final AuthenticateMemberRequest account;

    @Autowired
    MemberWarmupRunner(Environment environment, @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId,
                       @Value("${modudrive.warmup.email:#{null}}") String email,
                       @Value("${modudrive.warmup.password:#{null}}") String password) {
        this(RestClient.builder().requestFactory(timeoutRequestFactory()), environment, warmupMemberId, email, password);
    }

    MemberWarmupRunner(RestClient.Builder restClientBuilder, Environment environment, UUID warmupMemberId,
                       String email, String password) {
        this.restClientBuilder = restClientBuilder;
        this.environment = environment;
        this.warmupMemberId = warmupMemberId;
        boolean set = email != null && email.contains("@") && password != null && !password.isBlank()
                && !PLACEHOLDER.equals(password);
        this.account = set ? new AuthenticateMemberRequest(email, password) : null;
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            RestClient self = restClientBuilder
                    .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                    .build();
            for (int i = 0; i < ROUNDS; i++) {
                send(self.post().uri("/internal/v1/member/authenticate").body(UNKNOWN_MEMBER));
                // The share dialog's check of the address, answered with a 4xx for nobody.
                send(self.get().uri("/api/v1/member/find-by-email?email={email}", UNKNOWN_MEMBER.email()));
                if (warmupMemberId != null) {
                    send(self.get().uri("/api/v1/member/find").header("X_USER_ID", warmupMemberId.toString()));
                }
                if (account != null) {
                    // Must succeed, so a wrong password shows up as a failed warmup instead of warming the wrong path.
                    self.post().uri("/internal/v1/member/authenticate").body(account).retrieve().toBodilessEntity();
                }
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }

    // The unknown email is answered with a 4xx. A 5xx throws, so a database that isn't up yet stops the
    // warmup at the first call.
    private static void send(RestClient.RequestHeadersSpec<?> request) {
        request.retrieve().onStatus(HttpStatusCode::is4xxClientError, (req, res) -> { }).toBodilessEntity();
    }

    private static JdkClientHttpRequestFactory timeoutRequestFactory() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(10));
        return factory;
    }
}

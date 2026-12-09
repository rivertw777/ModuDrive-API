package com.moduDrive.member.adapter.in.warmup;

import com.moduDrive.common.api.dto.member.AuthenticateMemberRequest;
import com.moduDrive.common.infrastructure.warmup.Warmup;
import com.moduDrive.common.infrastructure.warmup.WarmupRunner;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/**
 * Sends the login check, the share dialog's address check and a member lookup to this service's own endpoints,
 * so the first real login doesn't pay for class loading in the web layer, the query and the hash check.
 * With the warmup account's password the login check also takes the path of a real login, which an unknown
 * address never reaches.
 */
@Warmup
class MemberWarmupRunner extends WarmupRunner {

    // The .invalid domain can never receive the verification mail, so nobody can sign up with it.
    private static final AuthenticateMemberRequest UNKNOWN_MEMBER =
            new AuthenticateMemberRequest("warmup@modudrive.invalid", "warmup-password");

    private final RestClient.Builder restClientBuilder;
    private final Environment environment;
    private final UUID warmupMemberId;
    private final AuthenticateMemberRequest account;

    @Autowired
    MemberWarmupRunner(Environment environment, @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId,
                       @Value("${modudrive.warmup.email:#{null}}") String email,
                       @Value("${modudrive.warmup.password:#{null}}") String password) {
        this(restClientBuilder(), environment, warmupMemberId, email, password, NO_RETRY);
    }

    MemberWarmupRunner(RestClient.Builder restClientBuilder, Environment environment, UUID warmupMemberId,
                       String email, String password, RetryPolicy retryPolicy) {
        super(retryPolicy);
        this.restClientBuilder = restClientBuilder;
        this.environment = environment;
        this.warmupMemberId = warmupMemberId;
        boolean set = isSet(email) && email.contains("@") && isSet(password);
        this.account = set ? new AuthenticateMemberRequest(email, password) : null;
    }

    @Override
    protected void warmUp() {
        RestClient self = self(restClientBuilder, environment);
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
    }
}

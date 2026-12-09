package com.moduDrive.auth.adapter.in.warmup;

import com.moduDrive.auth.adapter.in.web.dto.LoginRequest;
import com.moduDrive.common.api.auth.SessionCookie;
import com.moduDrive.common.api.dto.auth.ValidateSessionRequest;
import com.moduDrive.common.infrastructure.warmup.Warmup;
import com.moduDrive.common.infrastructure.warmup.WarmupRunner;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/**
 * Sends logins and session checks to this service's own endpoints, so the first real login and request don't
 * pay for class loading in the web layer, the device lookup, the attempt counter, the session store and the
 * member-service call.
 */
@Warmup
class AuthWarmupRunner extends WarmupRunner {

    private final RestClient.Builder restClientBuilder;
    private final Environment environment;

    @Autowired
    AuthWarmupRunner(Environment environment) {
        this(restClientBuilder(), environment, RETRY);
    }

    AuthWarmupRunner(RestClient.Builder restClientBuilder, Environment environment, RetryPolicy retryPolicy) {
        super(retryPolicy);
        this.restClientBuilder = restClientBuilder;
        this.environment = environment;
    }

    @Override
    protected void warmUp() {
        RestClient self = self(restClientBuilder, environment);
        for (int i = 0; i < ROUNDS; i++) {
            // The unknown email is answered with a 4xx, after the same member-service call a real login makes.
            send(self.post().uri("/api/v1/auth/login")
                    .cookie(SessionCookie.DEVICE_NAME, UUID.randomUUID().toString())
                    .body(new LoginRequest(unknownEmail(), "warmup-password")));
            // The check the gateway makes on every request, for a session that doesn't exist.
            send(self.post().uri("/internal/v1/auth/sessions/validate")
                    .body(new ValidateSessionRequest(UUID.randomUUID().toString(), true)));
        }
    }

    // A new address each time, because the attempt counter would lock one address out after a few
    // restarts. Its key expires with the counter's window, and .invalid can never be a real member.
    private static String unknownEmail() {
        return "warmup-" + UUID.randomUUID() + "@modudrive.invalid";
    }
}

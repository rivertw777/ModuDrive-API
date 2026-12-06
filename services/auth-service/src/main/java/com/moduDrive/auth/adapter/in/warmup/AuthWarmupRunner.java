package com.moduDrive.auth.adapter.in.warmup;

import com.moduDrive.auth.application.port.in.command.LoginCommand;
import com.moduDrive.auth.application.port.in.usecase.LoginUseCase;
import com.moduDrive.auth.domain.vo.DeviceId;
import com.moduDrive.auth.domain.vo.MemberEmail;
import com.moduDrive.auth.domain.vo.MemberPassword;
import com.moduDrive.auth.exception.AuthExceptionCase;
import com.moduDrive.common.core.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Runs the login path (device lookup, attempt counter, member-service call) before readiness turns ready,
 * so the first real login doesn't pay for class loading and the first Redis and Feign calls.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class AuthWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;

    private final LoginUseCase loginUseCase;

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            for (int i = 0; i < ROUNDS; i++) {
                try {
                    loginUseCase.login(new LoginCommand(unknownEmail(), new MemberPassword("warmup"), null,
                            new DeviceId(UUID.randomUUID().toString())));
                } catch (BusinessException e) {
                    // Anything but the rejection, such as member-service being down, stops here so the
                    // circuit breaker doesn't count a burst of failures.
                    if (e.getExceptionCase() != AuthExceptionCase.INVALID_CREDENTIALS) {
                        throw e;
                    }
                }
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }

    // A new address each time, because the attempt counter would lock one address out after a few
    // restarts. Its key expires with the counter's window, and .invalid can never be a real member.
    private static MemberEmail unknownEmail() {
        return new MemberEmail("warmup-" + UUID.randomUUID() + "@modudrive.invalid");
    }
}

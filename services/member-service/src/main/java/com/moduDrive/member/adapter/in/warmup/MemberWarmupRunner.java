package com.moduDrive.member.adapter.in.warmup;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.member.application.port.in.command.AuthenticateMemberCommand;
import com.moduDrive.member.application.port.in.command.FindMemberCommand;
import com.moduDrive.member.application.port.in.usecase.AuthenticateMemberUseCase;
import com.moduDrive.member.application.port.in.usecase.FindMemberUseCase;
import com.moduDrive.member.domain.model.Member.MemberEmail;
import com.moduDrive.member.domain.model.Member.MemberId;
import com.moduDrive.member.domain.model.Member.MemberPassword;
import com.moduDrive.member.exception.MemberExceptionCase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Runs the login check and a member lookup before readiness turns ready, so the first real login doesn't pay
 * for class loading and the first query while it holds a connection. The lookup reads the warmup account so
 * a real row goes through the mapping too.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class MemberWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;
    // The .invalid domain can never receive the verification mail, so nobody can sign up with it.
    private static final MemberEmail UNKNOWN_EMAIL = new MemberEmail("warmup@modudrive.invalid");

    private final AuthenticateMemberUseCase authenticateMemberUseCase;
    private final FindMemberUseCase findMemberUseCase;
    private final UUID warmupMemberId;

    MemberWarmupRunner(AuthenticateMemberUseCase authenticateMemberUseCase, FindMemberUseCase findMemberUseCase,
                       @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId) {
        this.authenticateMemberUseCase = authenticateMemberUseCase;
        this.findMemberUseCase = findMemberUseCase;
        this.warmupMemberId = warmupMemberId;
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            for (int i = 0; i < ROUNDS; i++) {
                try {
                    authenticateMemberUseCase.authenticateMember(
                            new AuthenticateMemberCommand(UNKNOWN_EMAIL, new MemberPassword("warmup")));
                } catch (BusinessException e) {
                    if (e.getExceptionCase() != MemberExceptionCase.INVALID_CREDENTIALS) {
                        throw e;
                    }
                }
                if (warmupMemberId != null) {
                    findMemberUseCase.findMember(new FindMemberCommand(new MemberId(warmupMemberId)));
                }
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }
}

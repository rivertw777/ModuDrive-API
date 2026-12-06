package com.moduDrive.member.adapter.in.warmup;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.member.application.port.in.command.AuthenticateMemberCommand;
import com.moduDrive.member.application.port.in.command.FindMemberCommand;
import com.moduDrive.member.application.port.in.usecase.AuthenticateMemberUseCase;
import com.moduDrive.member.application.port.in.usecase.FindMemberUseCase;
import com.moduDrive.member.domain.model.Member.MemberId;
import com.moduDrive.member.exception.MemberExceptionCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class MemberWarmupRunnerTest {

    private final UUID warmupMemberId = UUID.randomUUID();

    @Mock
    private AuthenticateMemberUseCase authenticateMemberUseCase;
    @Mock
    private FindMemberUseCase findMemberUseCase;

    @Nested
    @DisplayName("웜업 계정이 설정돼 있을 때")
    class WhenAccountIsSet {

        private MemberWarmupRunner runner;

        @BeforeEach
        void setUp() {
            runner = new MemberWarmupRunner(authenticateMemberUseCase, findMemberUseCase, warmupMemberId);
        }

        @Test
        void authenticatesAndReadsTheAccountEveryRound() {
            given(authenticateMemberUseCase.authenticateMember(any(AuthenticateMemberCommand.class)))
                    .willThrow(new BusinessException(MemberExceptionCase.INVALID_CREDENTIALS));

            runner.run(null);

            then(authenticateMemberUseCase).should(times(MemberWarmupRunner.ROUNDS)).authenticateMember(any());
            then(findMemberUseCase).should(times(MemberWarmupRunner.ROUNDS))
                    .findMember(new FindMemberCommand(new MemberId(warmupMemberId)));
        }

        @Test
        void stopsWithoutFailingStartupOnAnUnexpectedFailure() {
            given(authenticateMemberUseCase.authenticateMember(any(AuthenticateMemberCommand.class)))
                    .willThrow(new IllegalStateException("db down"));

            assertThatCode(() -> runner.run(null)).doesNotThrowAnyException();

            then(authenticateMemberUseCase).should(times(1)).authenticateMember(any());
            then(findMemberUseCase).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("웜업 계정이 없을 때")
    class WhenAccountIsNotSet {

        @Test
        void onlyAuthenticates() {
            given(authenticateMemberUseCase.authenticateMember(any(AuthenticateMemberCommand.class)))
                    .willThrow(new BusinessException(MemberExceptionCase.INVALID_CREDENTIALS));

            new MemberWarmupRunner(authenticateMemberUseCase, findMemberUseCase, null).run(null);

            then(authenticateMemberUseCase).should(times(MemberWarmupRunner.ROUNDS)).authenticateMember(any());
            then(findMemberUseCase).shouldHaveNoInteractions();
        }
    }
}

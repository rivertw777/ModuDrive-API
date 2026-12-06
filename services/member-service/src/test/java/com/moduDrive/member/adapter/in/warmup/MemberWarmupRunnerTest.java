package com.moduDrive.member.adapter.in.warmup;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.member.application.port.in.command.AuthenticateMemberCommand;
import com.moduDrive.member.application.port.in.usecase.AuthenticateMemberUseCase;
import com.moduDrive.member.exception.MemberExceptionCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class MemberWarmupRunnerTest {

    @Mock
    private AuthenticateMemberUseCase authenticateMemberUseCase;
    @InjectMocks
    private MemberWarmupRunner memberWarmupRunner;

    @Nested
    @DisplayName("없는 이메일이라 거절될 때")
    class WhenRejected {

        @Test
        void runsEveryRound() {
            given(authenticateMemberUseCase.authenticateMember(any(AuthenticateMemberCommand.class)))
                    .willThrow(new BusinessException(MemberExceptionCase.INVALID_CREDENTIALS));

            memberWarmupRunner.run(null);

            then(authenticateMemberUseCase).should(times(MemberWarmupRunner.ROUNDS)).authenticateMember(any());
        }
    }

    @Nested
    @DisplayName("예상하지 못한 실패가 날 때")
    class WhenSomethingElseFails {

        @Test
        void stopsWithoutFailingStartup() {
            given(authenticateMemberUseCase.authenticateMember(any(AuthenticateMemberCommand.class)))
                    .willThrow(new IllegalStateException("db down"));

            assertThatCode(() -> memberWarmupRunner.run(null)).doesNotThrowAnyException();

            then(authenticateMemberUseCase).should(times(1)).authenticateMember(any());
        }
    }
}

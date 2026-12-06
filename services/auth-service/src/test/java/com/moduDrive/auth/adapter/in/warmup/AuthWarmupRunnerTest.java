package com.moduDrive.auth.adapter.in.warmup;

import com.moduDrive.auth.application.port.in.command.LoginCommand;
import com.moduDrive.auth.application.port.in.usecase.LoginUseCase;
import com.moduDrive.auth.exception.AuthExceptionCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.infrastructure.resilience4j.CircuitBreakerExceptionCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class AuthWarmupRunnerTest {

    @Mock
    private LoginUseCase loginUseCase;
    @InjectMocks
    private AuthWarmupRunner authWarmupRunner;

    @Nested
    @DisplayName("member-service가 없는 이메일을 거절할 때")
    class WhenRejected {

        @Test
        void runsEveryRoundWithANewAddress() {
            given(loginUseCase.login(any(LoginCommand.class)))
                    .willThrow(new BusinessException(AuthExceptionCase.INVALID_CREDENTIALS));

            authWarmupRunner.run(null);

            ArgumentCaptor<LoginCommand> commands = ArgumentCaptor.forClass(LoginCommand.class);
            then(loginUseCase).should(times(AuthWarmupRunner.ROUNDS)).login(commands.capture());
            assertThat(commands.getAllValues())
                    .extracting(command -> command.getMemberEmail().value())
                    .doesNotHaveDuplicates()
                    .allMatch(email -> email.endsWith("@modudrive.invalid"));
        }
    }

    @Nested
    @DisplayName("member-service가 응답하지 않을 때")
    class WhenMemberServiceIsDown {

        @Test
        void stopsAfterTheFirstFailure() {
            given(loginUseCase.login(any(LoginCommand.class)))
                    .willThrow(new BusinessException(CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE));

            assertThatCode(() -> authWarmupRunner.run(null)).doesNotThrowAnyException();

            then(loginUseCase).should(times(1)).login(any());
        }
    }
}

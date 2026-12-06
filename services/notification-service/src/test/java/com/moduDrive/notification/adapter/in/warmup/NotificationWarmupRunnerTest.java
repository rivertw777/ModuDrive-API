package com.moduDrive.notification.adapter.in.warmup;

import com.moduDrive.notification.application.port.in.command.ListNotificationsCommand;
import com.moduDrive.notification.application.port.in.usecase.ListNotificationsUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class NotificationWarmupRunnerTest {

    @Mock
    private ListNotificationsUseCase listNotificationsUseCase;

    @Nested
    @DisplayName("웜업 계정이 설정돼 있을 때")
    class WhenAccountIsSet {

        @Test
        void listsTheAccountsNotificationsEveryRound() {
            UUID warmupMemberId = UUID.randomUUID();

            new NotificationWarmupRunner(listNotificationsUseCase, warmupMemberId).run(null);

            ArgumentCaptor<ListNotificationsCommand> commands = ArgumentCaptor.forClass(ListNotificationsCommand.class);
            then(listNotificationsUseCase).should(times(NotificationWarmupRunner.ROUNDS)).listNotifications(commands.capture());
            assertThat(commands.getAllValues())
                    .allMatch(command -> command.getRecipientId().value().equals(warmupMemberId));
        }
    }

    @Nested
    @DisplayName("조회가 실패할 때")
    class WhenListingFails {

        @Test
        void stopsWithoutFailingStartup() {
            given(listNotificationsUseCase.listNotifications(any())).willThrow(new IllegalStateException("db down"));

            assertThatCode(() -> new NotificationWarmupRunner(listNotificationsUseCase, null).run(null))
                    .doesNotThrowAnyException();

            then(listNotificationsUseCase).should(times(1)).listNotifications(any());
        }
    }
}

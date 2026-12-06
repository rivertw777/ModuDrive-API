package com.moduDrive.notification.adapter.in.warmup;

import com.moduDrive.notification.application.port.in.usecase.ListNotificationsUseCase;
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
class NotificationWarmupRunnerTest {

    @Mock
    private ListNotificationsUseCase listNotificationsUseCase;
    @InjectMocks
    private NotificationWarmupRunner notificationWarmupRunner;

    @Nested
    @DisplayName("조회가 성공할 때")
    class WhenListed {

        @Test
        void runsEveryRound() {
            notificationWarmupRunner.run(null);

            then(listNotificationsUseCase).should(times(NotificationWarmupRunner.ROUNDS)).listNotifications(any());
        }
    }

    @Nested
    @DisplayName("조회가 실패할 때")
    class WhenListingFails {

        @Test
        void stopsWithoutFailingStartup() {
            given(listNotificationsUseCase.listNotifications(any())).willThrow(new IllegalStateException("db down"));

            assertThatCode(() -> notificationWarmupRunner.run(null)).doesNotThrowAnyException();

            then(listNotificationsUseCase).should(times(1)).listNotifications(any());
        }
    }
}

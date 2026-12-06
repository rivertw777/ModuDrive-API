package com.moduDrive.notification.adapter.in.warmup;

import com.moduDrive.notification.application.port.in.command.ListNotificationsCommand;
import com.moduDrive.notification.application.port.in.usecase.ListNotificationsUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Lists an unknown member's notifications before readiness turns ready, so the first real list doesn't pay for the first query. */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class NotificationWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;

    private final ListNotificationsUseCase listNotificationsUseCase;

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            for (int i = 0; i < ROUNDS; i++) {
                listNotificationsUseCase.listNotifications(new ListNotificationsCommand(UUID.randomUUID(), false, 0, 20));
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }
}

package com.moduDrive.notification.adapter.in.warmup;

import com.moduDrive.notification.application.port.in.command.ListNotificationsCommand;
import com.moduDrive.notification.application.port.in.usecase.ListNotificationsUseCase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Lists the warmup account's notifications before readiness turns ready, so the first real list doesn't pay
 * for the first query. Without the account an unknown member's empty list still runs the query.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class NotificationWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;

    private final ListNotificationsUseCase listNotificationsUseCase;
    private final UUID recipientId;

    NotificationWarmupRunner(ListNotificationsUseCase listNotificationsUseCase,
                             @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId) {
        this.listNotificationsUseCase = listNotificationsUseCase;
        this.recipientId = warmupMemberId != null ? warmupMemberId : UUID.randomUUID();
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            for (int i = 0; i < ROUNDS; i++) {
                listNotificationsUseCase.listNotifications(new ListNotificationsCommand(recipientId, false, 0, 20));
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }
}

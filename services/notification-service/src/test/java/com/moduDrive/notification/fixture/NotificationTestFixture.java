package com.moduDrive.notification.fixture;

import com.moduDrive.notification.domain.model.Notification;
import com.moduDrive.notification.domain.model.Notification.NotificationEventId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileId;
import com.moduDrive.notification.domain.model.Notification.NotificationId;
import com.moduDrive.notification.domain.model.Notification.NotificationRecipientId;

import java.time.LocalDateTime;
import java.util.UUID;

public final class NotificationTestFixture {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 8, 25, 10, 0);
    private static final String SHARER_NAME = "홍길동";
    private static final String SHARER_EMAIL = "owner@modudrive.com";

    private NotificationTestFixture() {
    }

    public static Notification anUnreadNotification(UUID id, UUID recipientId) {
        return aNotification(id, recipientId, null);
    }

    public static Notification aReadNotification(UUID id, UUID recipientId, LocalDateTime readAt) {
        return aNotification(id, recipientId, readAt);
    }

    private static Notification aNotification(UUID id, UUID recipientId, LocalDateTime readAt) {
        return Notification.withId(
                new NotificationId(id),
                new NotificationEventId(UUID.randomUUID()),
                new NotificationRecipientId(recipientId),
                new NotificationFileId(UUID.randomUUID()),
                "report.pdf",
                "EDITOR",
                false,
                SHARER_NAME,
                SHARER_EMAIL,
                readAt,
                CREATED_AT);
    }
}

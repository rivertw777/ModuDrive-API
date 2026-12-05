package com.moduDrive.notification.domain.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Notification {

    private final UUID id;

    private final UUID eventId;
    private final UUID recipientId;
    private final UUID fileId;
    private final String fileName;
    private final String role;

    private final boolean directory;

    private final String sharerName;
    private final String sharerEmail;

    private final LocalDateTime readAt;

    private final LocalDateTime createdAt;

    public static Notification create(NotificationEventId eventId,
                                      NotificationRecipientId recipientId,
                                      NotificationFileId fileId,
                                      NotificationFileName fileName,
                                      NotificationRole role,
                                      NotificationDirectory directory,
                                      NotificationSharerName sharerName,
                                      NotificationSharerEmail sharerEmail) {
        return new Notification(null, eventId.value(), recipientId.value(), fileId.value(),
                fileName.value(), role.value(), directory.value(), sharerName.value(), sharerEmail.value(), null, null);
    }

    public static Notification withId(NotificationId id,
                                      NotificationEventId eventId,
                                      NotificationRecipientId recipientId,
                                      NotificationFileId fileId,
                                      NotificationFileName fileName,
                                      NotificationRole role,
                                      NotificationDirectory directory,
                                      NotificationSharerName sharerName,
                                      NotificationSharerEmail sharerEmail,
                                      LocalDateTime readAt,
                                      LocalDateTime createdAt) {
        return new Notification(id.value(), eventId.value(), recipientId.value(), fileId.value(),
                fileName.value(), role.value(), directory.value(), sharerName.value(), sharerEmail.value(),
                readAt, createdAt);
    }

    public Notification markRead(LocalDateTime readAt) {
        if (isRead()) {
            return this;
        }
        return new Notification(id, eventId, recipientId, fileId, fileName, role, directory, sharerName, sharerEmail, readAt, createdAt);
    }

    public boolean isRead() {
        return readAt != null;
    }

    public record NotificationId(UUID value) {}
    public record NotificationEventId(UUID value) {}
    public record NotificationRecipientId(UUID value) {}
    public record NotificationFileId(UUID value) {}
    public record NotificationFileName(String value) {}
    public record NotificationRole(String value) {}
    public record NotificationDirectory(boolean value) {}
    public record NotificationSharerName(String value) {}
    public record NotificationSharerEmail(String value) {}
}

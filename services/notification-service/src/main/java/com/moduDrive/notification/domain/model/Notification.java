package com.moduDrive.notification.domain.model;

import com.moduDrive.common.core.exception.InvalidValueException;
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
                                      boolean directory,
                                      String sharerName,
                                      String sharerEmail) {
        return new Notification(null, eventId.value(), recipientId.value(), fileId.value(),
                fileName.value(), role.value(), directory,
                sharerName,
                sharerEmail, null, null);
    }

    public static Notification withId(NotificationId id,
                                      NotificationEventId eventId,
                                      NotificationRecipientId recipientId,
                                      NotificationFileId fileId,
                                      String fileName,
                                      String role,
                                      boolean directory,
                                      String sharerName,
                                      String sharerEmail,
                                      LocalDateTime readAt,
                                      LocalDateTime createdAt) {
        return new Notification(id.value(), eventId.value(), recipientId.value(), fileId.value(),
                fileName, role, directory,
                sharerName,
                sharerEmail,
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

    public record NotificationId(UUID value) {

        public NotificationId {
            if (value == null) {
                throw new InvalidValueException("알림 id는 필수입니다");
            }
        }
    }
    public record NotificationEventId(UUID value) {

        public NotificationEventId {
            if (value == null) {
                throw new InvalidValueException("이벤트 id는 필수입니다");
            }
        }
    }
    public record NotificationRecipientId(UUID value) {

        public NotificationRecipientId {
            if (value == null) {
                throw new InvalidValueException("받는 회원 id는 필수입니다");
            }
        }
    }
    public record NotificationFileId(UUID value) {

        public NotificationFileId {
            if (value == null) {
                throw new InvalidValueException("파일 id는 필수입니다");
            }
        }
    }
    public record NotificationFileName(String value) {

        public NotificationFileName {
            if (value == null || value.isBlank()) {
                throw new InvalidValueException("파일 이름은 필수입니다");
            }
        }
    }
    public record NotificationRole(String value) {

        public NotificationRole {
            if (value == null || value.isBlank()) {
                throw new InvalidValueException("권한은 필수입니다");
            }
        }
    }
}

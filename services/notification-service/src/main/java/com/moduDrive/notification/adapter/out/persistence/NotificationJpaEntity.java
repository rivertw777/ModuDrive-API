package com.moduDrive.notification.adapter.out.persistence;

import com.moduDrive.common.infrastructure.jpa.audit.CreatedAtEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
// existsByEventId를 함께 통과한 동시 소비자를 유니크 제약이 막는다
@Table(name = "notification", uniqueConstraints = {
        @UniqueConstraint(name = "uk_notification_event_id", columnNames = "event_id")
})
@Entity
class NotificationJpaEntity extends CreatedAtEntity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(nullable = false)
    private UUID recipientId;

    @Column(nullable = false)
    private UUID fileId;

    @Column(nullable = false)
    private String fileName;

    @Column(nullable = false)
    private String role;

    @Column(nullable = false)
    private boolean directory;

    private String sharerName;
    private String sharerEmail;

    private LocalDateTime readAt;

    NotificationJpaEntity(UUID eventId, UUID recipientId, UUID fileId, String fileName, String role,
                          boolean directory, String sharerName, String sharerEmail) {
        this.eventId = eventId;
        this.recipientId = recipientId;
        this.fileId = fileId;
        this.fileName = fileName;
        this.role = role;
        this.directory = directory;
        this.sharerName = sharerName;
        this.sharerEmail = sharerEmail;
    }

    void applyReadAt(LocalDateTime readAt) {
        this.readAt = readAt;
    }
}

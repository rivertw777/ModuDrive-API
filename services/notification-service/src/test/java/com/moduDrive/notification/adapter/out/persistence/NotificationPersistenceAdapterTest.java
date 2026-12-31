package com.moduDrive.notification.adapter.out.persistence;

import com.moduDrive.common.infrastructure.jpa.config.AuditingConfig;
import com.moduDrive.notification.application.port.in.usecase.NotificationPage;
import com.moduDrive.notification.domain.model.Notification;
import com.moduDrive.notification.domain.model.Notification.NotificationEventId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileName;
import com.moduDrive.notification.domain.model.Notification.NotificationId;
import com.moduDrive.notification.domain.model.Notification.NotificationRecipientId;
import com.moduDrive.notification.domain.model.Notification.NotificationRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.within;

@DataJpaTest
// @DataJpaTest는 AuditingConfig를 불러오지 않아 직접 넣어야 createdAt이 채워진다
@Import({NotificationPersistenceAdapter.class, NotificationMapper.class, AuditingConfig.class})
class NotificationPersistenceAdapterTest {

    @Autowired
    private NotificationPersistenceAdapter notificationPersistenceAdapter;

    private final UUID recipientId = UUID.randomUUID();

    private Notification save(UUID recipientId) {
        return notificationPersistenceAdapter.insertNotification(newNotification(recipientId, UUID.randomUUID()));
    }

    private Notification newNotification(UUID recipientId, UUID eventId) {
        return Notification.create(
                new NotificationEventId(eventId),
                new NotificationRecipientId(recipientId),
                new NotificationFileId(UUID.randomUUID()),
                new NotificationFileName("report.pdf"),
                new NotificationRole("EDITOR"),
                false,
                "홍길동",
                "owner@modudrive.com");
    }

    @Nested
    @DisplayName("새 알림을 저장할 때")
    class WhenSavingANewNotification {

        @Test
        void assignsAnIdAndCreatedAtAndStaysUnread() {
            Notification saved = save(recipientId);

            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getCreatedAt()).isNotNull();
            assertThat(saved.isRead()).isFalse();
            assertThat(saved.getFileName()).isEqualTo("report.pdf");
            assertThat(saved.getSharerName()).isEqualTo("홍길동");
            assertThat(saved.getSharerEmail()).isEqualTo("owner@modudrive.com");
        }

        @Test
        @DisplayName("공유한 사람 정보가 없어도 저장하고 불러온다")
        void savesWithoutSharer() {
            Notification saved = notificationPersistenceAdapter.insertNotification(Notification.create(
                    new NotificationEventId(UUID.randomUUID()),
                    new NotificationRecipientId(recipientId),
                    new NotificationFileId(UUID.randomUUID()),
                    new NotificationFileName("report.pdf"),
                    new NotificationRole("EDITOR"),
                    false,
                    null,
                    null));

            assertThat(saved.getSharerName()).isNull();
            assertThat(saved.getSharerEmail()).isNull();
        }

        @Test
        @DisplayName("같은 event_id로 두 번 저장하면 유니크 제약에 걸린다")
        void rejectsADuplicateEventId() {
            UUID eventId = UUID.randomUUID();
            notificationPersistenceAdapter.insertNotification(newNotification(recipientId, eventId));

            Throwable thrown = catchThrowable(() ->
                    notificationPersistenceAdapter.insertNotification(newNotification(recipientId, eventId)));

            assertThat(thrown).isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Nested
    @DisplayName("event_id 존재 여부를 확인할 때")
    class WhenCheckingEventIdExistence {

        @Test
        void reportsTrueOnlyForARecordedEvent() {
            Notification saved = save(recipientId);

            assertThat(notificationPersistenceAdapter.existsByEventId(new NotificationEventId(saved.getEventId()))).isTrue();
            assertThat(notificationPersistenceAdapter.existsByEventId(new NotificationEventId(UUID.randomUUID()))).isFalse();
        }
    }

    @Nested
    @DisplayName("수신자별로 알림을 조회할 때")
    class WhenFindingByRecipient {

        @Test
        void returnsOnlyThatRecipientsNotifications() {
            save(recipientId);
            save(recipientId);
            save(UUID.randomUUID());

            NotificationPage page = notificationPersistenceAdapter.findByRecipientId(
                    new NotificationRecipientId(recipientId), false, 0, 20);

            assertThat(page.totalElements()).isEqualTo(2);
            assertThat(page.content()).allMatch(n -> n.getRecipientId().equals(recipientId));
        }

        @Test
        @DisplayName("unreadOnly면 읽은 알림은 제외한다")
        void excludesReadNotificationsWhenUnreadOnly() {
            Notification read = save(recipientId);
            save(recipientId);
            notificationPersistenceAdapter.saveNotification(read.markRead(LocalDateTime.now()));

            NotificationPage page = notificationPersistenceAdapter.findByRecipientId(
                    new NotificationRecipientId(recipientId), true, 0, 20);

            assertThat(page.totalElements()).isEqualTo(1);
            assertThat(page.content()).allMatch(n -> !n.isRead());
        }

        @Test
        void appliesThePageSize() {
            save(recipientId);
            save(recipientId);
            save(recipientId);

            NotificationPage page = notificationPersistenceAdapter.findByRecipientId(
                    new NotificationRecipientId(recipientId), false, 0, 2);

            assertThat(page.content()).hasSize(2);
            assertThat(page.totalElements()).isEqualTo(3);
            assertThat(page.last()).isFalse();
        }
    }

    @Nested
    @DisplayName("기존 알림을 읽음 처리해 저장할 때")
    class WhenSavingAnExistingNotificationAsRead {

        @Test
        void updatesTheRowInPlaceKeepingIdEventIdAndCreatedAt() {
            Notification saved = save(recipientId);
            LocalDateTime readAt = LocalDateTime.now();

            Notification updated = notificationPersistenceAdapter.saveNotification(saved.markRead(readAt));

            assertThat(updated.getId()).isEqualTo(saved.getId());
            assertThat(updated.getEventId()).isEqualTo(saved.getEventId());
            // 저장 전 값은 나노초, 읽은 값은 마이크로초 정밀도라 오차를 허용한다
            assertThat(updated.getCreatedAt()).isCloseTo(saved.getCreatedAt(), within(1, ChronoUnit.MILLIS));
            assertThat(updated.isRead()).isTrue();

            Notification reloaded = notificationPersistenceAdapter.findById(new NotificationId(saved.getId())).orElseThrow();
            assertThat(reloaded.isRead()).isTrue();
        }
    }

    @Nested
    @DisplayName("id로 알림을 조회할 때")
    class WhenFindingById {

        @Test
        void returnsEmptyForAnUnknownId() {
            assertThat(notificationPersistenceAdapter.findById(new NotificationId(UUID.randomUUID()))).isEmpty();
        }
    }
}

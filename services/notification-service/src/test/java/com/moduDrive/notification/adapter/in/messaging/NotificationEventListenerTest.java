package com.moduDrive.notification.adapter.in.messaging;

import com.moduDrive.common.event.file.FileQueues;
import com.moduDrive.common.event.file.FileSharedNotified;
import com.moduDrive.common.infrastructure.messaging.idempotency.ProcessedEvents;
import com.moduDrive.notification.application.port.in.command.RecordFileSharedNotificationCommand;
import com.moduDrive.notification.application.port.in.usecase.RecordFileSharedNotificationUseCase;
import com.moduDrive.notification.domain.model.Notification.NotificationEventId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileName;
import com.moduDrive.notification.domain.model.Notification.NotificationRecipientId;
import com.moduDrive.notification.domain.model.Notification.NotificationRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class NotificationEventListenerTest {

    @Mock
    private RecordFileSharedNotificationUseCase recordFileSharedNotificationUseCase;
    @Mock
    private ProcessedEvents processedEvents;
    @InjectMocks
    private NotificationEventListener notificationEventListener;

    @Nested
    @DisplayName("파일 공유 알림 이벤트를 수신했을 때")
    class WhenFileSharedReceived {

        @Test
        void delegatesToRecordFileSharedNotificationUseCase() {
            given(processedEvents.claim(FileQueues.FILE_SHARED, "outbox-1")).willReturn(true);
            UUID eventId = UUID.randomUUID();
            UUID fileId = UUID.randomUUID();
            UUID recipientId = UUID.randomUUID();
            FileSharedNotified event = new FileSharedNotified(
                    eventId, fileId, recipientId, "report.pdf", "EDITOR", true, "홍길동", "owner@modudrive.com");

            notificationEventListener.onFileShared(event, "outbox-1");

            then(recordFileSharedNotificationUseCase).should().recordFileSharedNotification(
                    new RecordFileSharedNotificationCommand(
                            new NotificationEventId(eventId), new NotificationRecipientId(recipientId),
                            new NotificationFileId(fileId), new NotificationFileName("report.pdf"),
                            new NotificationRole("EDITOR"), true,
                            "홍길동", "owner@modudrive.com"));
            then(processedEvents).should().markProcessed(FileQueues.FILE_SHARED, "outbox-1");
        }

        @Test
        @DisplayName("공유한 사람 정보가 없으면 null로 넘긴다")
        void passesNullWhenSharerIsUnknown() {
            given(processedEvents.claim(FileQueues.FILE_SHARED, "outbox-1")).willReturn(true);
            UUID eventId = UUID.randomUUID();
            UUID fileId = UUID.randomUUID();
            UUID recipientId = UUID.randomUUID();
            FileSharedNotified event = new FileSharedNotified(
                    eventId, fileId, recipientId, "report.pdf", "EDITOR", true, null, null);

            notificationEventListener.onFileShared(event, "outbox-1");

            then(recordFileSharedNotificationUseCase).should().recordFileSharedNotification(
                    new RecordFileSharedNotificationCommand(
                            new NotificationEventId(eventId), new NotificationRecipientId(recipientId),
                            new NotificationFileId(fileId), new NotificationFileName("report.pdf"),
                            new NotificationRole("EDITOR"), true, null, null));
        }
    }

    @Nested
    @DisplayName("이미 처리한 메시지가 다시 왔을 때")
    class WhenMessageWasAlreadyHandled {

        @Test
        void skipsItWithoutRecordingAnotherNotification() {
            given(processedEvents.claim(FileQueues.FILE_SHARED, "outbox-1")).willReturn(false);
            FileSharedNotified event = new FileSharedNotified(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "report.pdf", "EDITOR", true,
                    "홍길동", "owner@modudrive.com");

            notificationEventListener.onFileShared(event, "outbox-1");

            then(recordFileSharedNotificationUseCase).shouldHaveNoInteractions();
            then(processedEvents).should(never()).markProcessed(anyString(), anyString());
        }
    }
}

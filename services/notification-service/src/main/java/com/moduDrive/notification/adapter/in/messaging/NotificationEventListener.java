package com.moduDrive.notification.adapter.in.messaging;

import com.moduDrive.common.core.annotation.EventListener;
import com.moduDrive.common.event.file.FileQueues;
import com.moduDrive.common.event.file.FileSharedNotified;
import com.moduDrive.common.infrastructure.messaging.idempotency.ProcessedEvents;
import com.moduDrive.common.infrastructure.sqs.SqsAttributes;
import com.moduDrive.notification.application.port.in.command.RecordFileSharedNotificationCommand;
import com.moduDrive.notification.application.port.in.usecase.RecordFileSharedNotificationUseCase;
import com.moduDrive.notification.domain.model.Notification.NotificationEventId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileName;
import com.moduDrive.notification.domain.model.Notification.NotificationRecipientId;
import com.moduDrive.notification.domain.model.Notification.NotificationRole;
import io.awspring.cloud.sqs.annotation.SqsListener;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.transaction.annotation.Transactional;

@EventListener
@RequiredArgsConstructor
class NotificationEventListener {

    private final RecordFileSharedNotificationUseCase recordFileSharedNotificationUseCase;
    private final ProcessedEvents processedEvents;

    /** 실패하면 알림 행과 처리 기록이 함께 롤백된다 */
    @Transactional
    @SqsListener(FileQueues.FILE_SHARED)
    void onFileShared(FileSharedNotified event,
                      @Header(SqsAttributes.DEDUPLICATION_ID) String deduplicationId) {
        if (!processedEvents.claim(FileQueues.FILE_SHARED, deduplicationId)) {
            return;
        }
        recordFileSharedNotificationUseCase.recordFileSharedNotification(
                new RecordFileSharedNotificationCommand(
                        new NotificationEventId(event.eventId()), new NotificationRecipientId(event.recipientId()),
                        new NotificationFileId(event.fileId()), new NotificationFileName(event.fileName()),
                        new NotificationRole(event.role()), event.directory(),
                        event.sharerName(),
                        event.sharerEmail()));
        processedEvents.markProcessed(FileQueues.FILE_SHARED, deduplicationId);
    }
}

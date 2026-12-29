package com.moduDrive.notification.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.notification.application.port.in.command.RecordFileSharedNotificationCommand;
import com.moduDrive.notification.application.port.in.usecase.RecordFileSharedNotificationUseCase;
import com.moduDrive.notification.application.port.out.FindNotificationPort;
import com.moduDrive.notification.application.port.out.SaveNotificationPort;
import com.moduDrive.notification.domain.model.Notification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@UseCase
@RequiredArgsConstructor
class RecordFileSharedNotificationService implements RecordFileSharedNotificationUseCase {

    private final FindNotificationPort findNotificationPort;
    private final SaveNotificationPort saveNotificationPort;

    @Transactional
    @Override
    public void recordFileSharedNotification(RecordFileSharedNotificationCommand command) {
        if (findNotificationPort.existsByEventId(command.getEventId())) {
            log.debug("Skipping already-recorded notification: eventId={}", command.getEventId().value());
            return;
        }

        Notification notification = Notification.create(
                command.getEventId(), command.getRecipientId(), command.getFileId(),
                command.getFileName(), command.getRole(), command.getDirectory(),
                command.getSharerName(), command.getSharerEmail());
        try {
            saveNotificationPort.insertNotification(notification);
        } catch (DuplicateKeyException e) {
            // 유니크 위반만 무시하며, 다른 제약 위반은 잘못된 이벤트이므로 전파한다
            log.debug("Notification already recorded concurrently: eventId={}", command.getEventId().value());
        }
    }
}

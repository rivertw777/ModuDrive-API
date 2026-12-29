package com.moduDrive.notification.application.port.out;

import com.moduDrive.notification.domain.model.Notification;

public interface SaveNotificationPort {

    /** 중복 {@code event_id}로 실패해도 이 삽입만 롤백된다 */
    Notification insertNotification(Notification notification);

    Notification saveNotification(Notification notification);
}

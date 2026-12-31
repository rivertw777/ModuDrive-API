package com.moduDrive.notification.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.notification.domain.model.Notification.NotificationId;
import com.moduDrive.notification.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class MarkNotificationReadCommand extends SelfValidating<MarkNotificationReadCommand> {

    @NotNull
    private final NotificationId notificationId;

    @NotNull
    private final CallerId callerId;

    public MarkNotificationReadCommand(NotificationId notificationId, CallerId callerId) {
        this.notificationId = notificationId;
        this.callerId = callerId;
        this.validateSelf();
    }
}

package com.moduDrive.notification.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.notification.domain.model.Notification.NotificationEventId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileId;
import com.moduDrive.notification.domain.model.Notification.NotificationFileName;
import com.moduDrive.notification.domain.model.Notification.NotificationRecipientId;
import com.moduDrive.notification.domain.model.Notification.NotificationRole;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class RecordFileSharedNotificationCommand extends SelfValidating<RecordFileSharedNotificationCommand> {

    @NotNull
    private final NotificationEventId eventId;

    @NotNull
    private final NotificationRecipientId recipientId;

    @NotNull
    private final NotificationFileId fileId;

    @NotNull
    private final NotificationFileName fileName;

    @NotNull
    private final NotificationRole role;

    @NotNull
    private final boolean directory;

    /** 공유한 사람을 조회하지 못하면 null이다 */
    private final String sharerName;

    /** 공유한 사람을 조회하지 못하면 null이다 */
    private final String sharerEmail;

    public RecordFileSharedNotificationCommand(NotificationEventId eventId, NotificationRecipientId recipientId,
                                               NotificationFileId fileId, NotificationFileName fileName,
                                               NotificationRole role, boolean directory,
                                               String sharerName, String sharerEmail) {
        this.eventId = eventId;
        this.recipientId = recipientId;
        this.fileId = fileId;
        this.fileName = fileName;
        this.role = role;
        this.directory = directory;
        this.sharerName = sharerName;
        this.sharerEmail = sharerEmail;
        this.validateSelf();
    }
}

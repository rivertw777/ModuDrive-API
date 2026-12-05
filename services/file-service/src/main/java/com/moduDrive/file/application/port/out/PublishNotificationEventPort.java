package com.moduDrive.file.application.port.out;

import java.util.UUID;

public interface PublishNotificationEventPort {

    void publishFileShared(UUID fileId, UUID recipientId, String fileName, String role,
                           boolean directory, String sharerName, String sharerEmail);
}

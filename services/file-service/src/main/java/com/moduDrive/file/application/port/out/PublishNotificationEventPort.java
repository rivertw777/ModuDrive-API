package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeId;

public interface PublishNotificationEventPort {

    void publishFileShared(FileId fileId, FileShareGranteeId recipientId, String fileName, String role,
                           boolean directory, String sharerName, String sharerEmail);
}

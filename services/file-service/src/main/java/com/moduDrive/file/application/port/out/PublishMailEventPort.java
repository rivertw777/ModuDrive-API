package com.moduDrive.file.application.port.out;

import java.util.UUID;

public interface PublishMailEventPort {
    /** {@code inviteToken} is set only for a guest invite. */
    void publishShareInviteRequested(
            UUID fileId, String granteeEmail, String fileName, boolean directory, String category,
            String granterName, String granterEmail, String message, UUID inviteToken);
}

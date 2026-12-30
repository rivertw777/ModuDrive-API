package com.moduDrive.file.application.port.out;

import java.util.UUID;

public interface PublishMailEventPort {
    /** {@code inviteToken}은 비회원 초대에만 있다 */
    void publishShareInviteRequested(
            UUID fileId, String granteeEmail, String fileName, boolean directory, String category,
            String granterName, String granterEmail, String message, UUID inviteToken);
}

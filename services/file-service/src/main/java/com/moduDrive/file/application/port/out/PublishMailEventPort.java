package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.File.FileId;

import java.util.UUID;

public interface PublishMailEventPort {
    /** {@code inviteToken}은 비회원 초대에만 있다 */
    void publishShareInviteRequested(
            FileId fileId, String granteeEmail, String fileName, boolean directory, String category,
            String granterName, String granterEmail, String message, UUID inviteToken);
}

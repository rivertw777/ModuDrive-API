package com.moduDrive.common.event.file;

import java.util.UUID;

/** {@code inviteToken}은 비회원 초대에만 있으며 로그인 없는 링크가 된다 */
public record ShareInviteMailRequested(
        UUID fileId, String granteeEmail, String fileName, boolean directory, String category,
        String granterName, String granterEmail, String message, UUID inviteToken) {
}

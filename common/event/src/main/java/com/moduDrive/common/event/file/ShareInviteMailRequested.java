package com.moduDrive.common.event.file;

import java.util.UUID;

/** Published after a share invite. {@code inviteToken} is set only for a guest invite (no member
 * with that email) and becomes the no-login link. */
public record ShareInviteMailRequested(
        UUID fileId, String granteeEmail, String fileName, boolean directory, String category,
        String granterName, String granterEmail, String message, UUID inviteToken) {
}

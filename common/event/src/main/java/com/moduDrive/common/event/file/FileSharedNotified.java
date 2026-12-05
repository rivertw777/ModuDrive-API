package com.moduDrive.common.event.file;

import java.util.UUID;

/** Published after a share to a registered member. {@code sharerName}/{@code sharerEmail} are null
 * when file-service couldn't resolve them. */
public record FileSharedNotified(UUID eventId, UUID fileId, UUID recipientId, String fileName, String role,
                                 boolean directory, String sharerName, String sharerEmail) {
}

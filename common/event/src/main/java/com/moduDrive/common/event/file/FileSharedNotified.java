package com.moduDrive.common.event.file;

import java.util.UUID;

/** {@code sharerName}과 {@code sharerEmail}은 file-service가 공유한 사람을 조회하지 못하면 null이다 */
public record FileSharedNotified(UUID eventId, UUID fileId, UUID recipientId, String fileName, String role,
                                 boolean directory, String sharerName, String sharerEmail) {
}

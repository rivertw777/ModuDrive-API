package com.moduDrive.file.fixture;

import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeId;
import com.moduDrive.file.domain.model.FileShare.FileShareId;
import com.moduDrive.file.domain.model.FileShare.FileShareOwnerId;
import com.moduDrive.file.domain.model.FileShare.FileShareToken;
import com.moduDrive.file.domain.model.Role;

import java.time.LocalDateTime;
import java.util.UUID;

public final class FileShareTestFixture {

    private FileShareTestFixture() {
    }

    public static FileShare aShare(UUID id, UUID fileId, UUID ownerId, UUID granteeId, Role role) {
        return aShare(id, fileId, ownerId, granteeId, role, null);
    }

    public static FileShare aShare(UUID id, UUID fileId, UUID ownerId, UUID granteeId, Role role,
                                   LocalDateTime createdAt) {
        return FileShare.withId(new FileShareId(id), new FileId(fileId), new FileShareOwnerId(ownerId),
                new FileShareGranteeId(granteeId), role, null, null, createdAt);
    }

    public static FileShare aPendingShare(UUID id, UUID fileId, UUID ownerId, Role role, String granteeEmail) {
        return FileShare.withId(new FileShareId(id), new FileId(fileId), new FileShareOwnerId(ownerId),
                null, role, new FileShareToken(UUID.randomUUID()),
                granteeEmail, null);
    }
}

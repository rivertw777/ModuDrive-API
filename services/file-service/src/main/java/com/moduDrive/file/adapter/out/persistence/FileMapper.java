package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.FileAccess;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.FileVersion;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.ShareScope;
import org.springframework.stereotype.Component;

import static com.moduDrive.file.domain.model.File.*;
import static com.moduDrive.file.domain.model.FileAccess.*;
import static com.moduDrive.file.domain.model.FileShare.*;
import static com.moduDrive.file.domain.model.FileVersion.*;
import static com.moduDrive.file.domain.model.Namespace.*;

@Component
class FileMapper {

    Namespace mapNamespaceToDomain(NamespaceJpaEntity entity) {
        return Namespace.withId(
                new NamespaceId(entity.getId()),
                new NamespaceUserId(entity.getUserId()),
                entity.getRootPath(),
                entity.getQuotaBytes(),
                entity.getUsedBytes()
        );
    }

    File mapFileToDomain(FileJpaEntity entity) {
        File file = File.withId(
                new FileId(entity.getId()),
                new NamespaceId(entity.getNamespaceId()),
                entity.getName(),
                entity.getPath(),
                new FileOwnerId(entity.getOwnerId()),
                entity.getCurrentVersionId() != null ? new FileCurrentVersionId(entity.getCurrentVersionId()) : null,
                entity.getFileSize(),
                entity.getStatus(),
                entity.isDirectory()
        );
        file.markUpdatedAt(entity.getUpdatedAt());
        file.markTrashedAt(entity.getTrashedAt());
        file.markTrashRootId(entity.getTrashRootId());
        file.markDeletedAt(entity.getDeletedAt());
        if (entity.getAccessScope() == ShareScope.LINK) {
            // 링크 권한은 항상 VIEWER다
            file.enableLinkSharing();
        }
        return file;
    }

    FileVersion mapFileVersionToDomain(FileVersionJpaEntity entity) {
        return FileVersion.withId(
                new FileVersionId(entity.getId()),
                new FileId(entity.getFileId()),
                new FileVersionOwnerId(entity.getOwnerId()),
                entity.getFileSize(),
                new FileVersionUploadId(entity.getUploadId()),
                entity.getHashes()
        );
    }

    FileAccess mapFileAccessToDomain(FileAccessJpaEntity entity) {
        return FileAccess.of(
                new FileAccessUserId(entity.getUserId()),
                new FileId(entity.getFileId()),
                entity.getAccessedAt());
    }

    FileShare mapFileShareToDomain(FileShareJpaEntity entity) {
        return FileShare.withId(
                new FileShareId(entity.getId()),
                new FileId(entity.getFileId()),
                new FileShareOwnerId(entity.getOwnerId()),
                entity.getGranteeId() != null ? new FileShareGranteeId(entity.getGranteeId()) : null,
                entity.getGrantedRole(),
                entity.getToken() != null ? new FileShareToken(entity.getToken()) : null,
                entity.getGranteeEmail(),
                entity.getCreatedAt()
        );
    }
}

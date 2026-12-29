package com.moduDrive.file.application.port.out;

import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.FileShare.FileShareId;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FindFileSharePort {

    boolean existsByFileIdAndSharedWithUserId(FileId fileId, UUID sharedWithUserId);

    boolean existsByFileIdAndGranteeEmail(FileId fileId, String granteeEmail);

    List<FileShare> findBySharedWithUserIdAndFileIdIn(UUID sharedWithUserId, Collection<FileId> fileIds);

    /** The invite lasts until the share is revoked. */
    Optional<FileShare> findByToken(UUID token);

    Optional<FileShare> findByShareId(FileShareId shareId);

    List<FileShare> findByFileId(FileId fileId);

    List<FileShare> findByFileIdIn(Collection<FileId> fileIds);

    /** Whether anything below the directory has a share of its own. */
    boolean existsBelowDirectory(NamespaceId namespaceId, String directoryPath);

    /** Most recently shared first, without files in the trash. */
    CursorPage<FileShare> findSharedWithUserPage(UUID sharedWithUserId, String cursor, int limit);

    List<FileShare> findPendingByGranteeEmail(String granteeEmail);
}

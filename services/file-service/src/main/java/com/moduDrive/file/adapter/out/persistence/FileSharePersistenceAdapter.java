package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.annotation.PersistenceAdapter;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.application.port.out.DeleteFileSharePort;
import com.moduDrive.file.application.port.out.FindFileSharePort;
import com.moduDrive.file.application.port.out.SaveFileSharePort;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare;
import com.moduDrive.file.domain.model.FileShare.FileShareId;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@PersistenceAdapter
@RequiredArgsConstructor
class FileSharePersistenceAdapter implements SaveFileSharePort, FindFileSharePort, DeleteFileSharePort {

    private final SpringDataFileShareRepository fileShareRepository;
    private final FileMapper fileMapper;

    @Override
    public FileShare saveFileShare(FileShare fileShare) {
        if (fileShare.getId() == null) {
            FileShareJpaEntity entity = new FileShareJpaEntity(
                    fileShare.getFileId(), fileShare.getOwnerId(),
                    fileShare.getSharedWithUserId(), fileShare.getRole(),
                    fileShare.getToken(), fileShare.getGranteeEmail()
            );
            try {
                return fileMapper.mapFileShareToDomain(fileShareRepository.save(entity));
            } catch (DataIntegrityViolationException e) {
                // A concurrent duplicate invite.
                throw new BusinessException(FileExceptionCase.FILE_SHARE_ALREADY_EXISTS);
            }
        }

        FileShareJpaEntity entity = fileShareRepository.findById(fileShare.getId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_SHARE_NOT_FOUND));
        entity.applyGrantedRole(fileShare.getRole());

        if (entity.getSharedWithUserId() == null && fileShare.getSharedWithUserId() != null) {
            entity.applyClaim(fileShare.getSharedWithUserId());
        }

        return fileMapper.mapFileShareToDomain(fileShareRepository.save(entity));
    }

    @Override
    public void deleteFileShares(Collection<FileShareId> shareIds) {
        if (!shareIds.isEmpty()) {
            fileShareRepository.deleteByIds(shareIds.stream().map(FileShareId::value).toArray(UUID[]::new));
        }
    }

    @Override
    public boolean existsByFileIdAndSharedWithUserId(FileId fileId, UUID sharedWithUserId) {
        return fileShareRepository.existsByFileIdAndSharedWithUserId(fileId.value(), sharedWithUserId);
    }

    @Override
    public List<FileShare> findBySharedWithUserIdAndFileIdIn(UUID sharedWithUserId, Collection<FileId> fileIds) {
        if (fileIds.isEmpty()) {
            return List.of();
        }
        return fileShareRepository
                .findByFileIdsAndSharedWithUserId(toArray(fileIds), sharedWithUserId)
                .stream()
                .map(fileMapper::mapFileShareToDomain)
                .toList();
    }

    @Override
    public boolean existsByFileIdAndGranteeEmail(FileId fileId, String granteeEmail) {
        return fileShareRepository.existsByFileIdAndGranteeEmail(fileId.value(), granteeEmail);
    }

    @Override
    public Optional<FileShare> findByToken(UUID token) {
        return fileShareRepository.findByToken(token)
                .map(fileMapper::mapFileShareToDomain);
    }

    @Override
    public Optional<FileShare> findByShareId(FileShareId shareId) {
        return fileShareRepository.findById(shareId.value())
                .map(fileMapper::mapFileShareToDomain);
    }

    @Override
    public List<FileShare> findByFileId(FileId fileId) {
        return fileShareRepository.findByFileId(fileId.value())
                .stream()
                .map(fileMapper::mapFileShareToDomain)
                .toList();
    }

    @Override
    public List<FileShare> findByFileIdIn(Collection<FileId> fileIds) {
        if (fileIds.isEmpty()) {
            return List.of();
        }
        return fileShareRepository.findByFileIds(toArray(fileIds))
                .stream()
                .map(fileMapper::mapFileShareToDomain)
                .toList();
    }

    private static UUID[] toArray(Collection<FileId> fileIds) {
        return fileIds.stream().map(FileId::value).toArray(UUID[]::new);
    }

    @Override
    public boolean existsBelowDirectory(NamespaceId namespaceId, String directoryPath) {
        return fileShareRepository.existsInSubtree(namespaceId.value(), directoryPath,
                FilePersistenceAdapter.escapeLikePattern(directoryPath));
    }

    @Override
    public CursorPage<FileShare> findSharedWithUserPage(UUID sharedWithUserId, String cursor, int limit) {
        RecencyCursor after = RecencyCursor.decode(cursor);
        return RecencyCursor.page(
                fileShareRepository.findPageBySharedWithUserId(sharedWithUserId, after.createdAt(), after.id(), limit + 1),
                limit, share -> new RecencyCursor(share.getCreatedAt(), share.getId()), fileMapper::mapFileShareToDomain);
    }

    @Override
    public List<FileShare> findPendingByGranteeEmail(String granteeEmail) {
        return fileShareRepository.findByGranteeEmailAndSharedWithUserIdIsNull(granteeEmail)
                .stream()
                .map(fileMapper::mapFileShareToDomain)
                .toList();
    }
}

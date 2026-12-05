package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.annotation.PersistenceAdapter;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.usecase.DirectoryPage;
import com.moduDrive.file.application.port.out.DeleteFileVersionsPort;
import com.moduDrive.file.application.port.out.ExtendStatementTimeoutPort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileVersionsPort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.application.port.out.SaveFileVersionPort;
import com.moduDrive.file.domain.model.DirectorySort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.FileVersion;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@PersistenceAdapter
@RequiredArgsConstructor
class FilePersistenceAdapter implements SaveFilePort, FindFilePort, SaveFileVersionPort, FindFileVersionsPort,
        DeleteFileVersionsPort, ExtendStatementTimeoutPort {

    private final SpringDataFileRepository fileRepository;
    private final SpringDataFileVersionRepository fileVersionRepository;
    private final SpringDataFileShareRepository fileShareRepository;
    private final SpringDataFileFavoriteRepository fileFavoriteRepository;
    private final SpringDataNamespaceRepository namespaceRepository;
    private final FileMapper fileMapper;
    private final AuditorAware<UUID> auditorAware;

    @Override
    public File saveFile(File file) {
        return saveFiles(List.of(file)).getFirst();
    }

    @Override
    public List<File> saveFiles(List<File> files) {
        List<FileJpaEntity> entities = files.stream().map(this::toEntity).toList();
        // Callers' same-name pre-checks aren't atomic; the slot constraint is.
        return saveAndTranslateSlotConflict(entities).stream().map(fileMapper::mapFileToDomain).toList();
    }

    @Override
    public void markUploaded(List<File> files) {
        if (files.isEmpty()) {
            return;
        }
        fileRepository.markUploaded(
                files.stream().map(File::getId).toArray(UUID[]::new),
                files.stream().map(File::getCurrentVersionId).toArray(UUID[]::new),
                files.stream().map(File::getFileSize).toArray(Long[]::new),
                LocalDateTime.now(), currentAuditor());
    }

    @Override
    public Optional<File> saveDirectoryIfAbsent(File directory) {
        return fileRepository.insertDirectoryIfAbsent(directory.getNamespaceId(), directory.getPath(),
                        directory.getName(), directory.getOwnerId(), LocalDateTime.now())
                .stream().findFirst()
                .flatMap(fileRepository::findById)
                .map(fileMapper::mapFileToDomain);
    }

    private FileJpaEntity toEntity(File file) {
        if (file.getId() == null) {
            return new FileJpaEntity(
                    file.getNamespaceId(), file.getName(), file.getPath(),
                    file.getOwnerId(), file.getStatus(), file.isDirectory()
            );
        }

        FileJpaEntity entity = fileRepository.findById(file.getId())
                .orElseThrow(() -> new BusinessException(FileExceptionCase.FILE_NOT_FOUND));

        entity.applyChanges(file.getName(), file.getPath(), file.getCurrentVersionId(), file.getFileSize(),
                file.getStatus(), file.getAccessScope(), file.getLinkRole(),
                file.getTrashedAt());
        return entity;
    }

    /** Only the slot constraint becomes FILE_ALREADY_EXISTS; anything else is a bug. */
    private List<FileJpaEntity> saveAndTranslateSlotConflict(List<FileJpaEntity> entities) {
        try {
            return fileRepository.saveAllAndFlush(entities);
        } catch (DataIntegrityViolationException e) {
            if (isActiveSlotConflict(e)) {
                throw new BusinessException(FileExceptionCase.FILE_ALREADY_EXISTS);
            }
            throw e;
        }
    }

    private static boolean isActiveSlotConflict(DataIntegrityViolationException e) {
        Throwable cause = e.getMostSpecificCause();
        return cause.getMessage() != null
                && cause.getMessage().toLowerCase().contains("uk_file_namespace_path_active_name");
    }

    @Override
    public void purgeFile(FileId fileId, UUID deletedBy) {
        purgeFiles(List.of(fileId), deletedBy);
    }

    @Override
    public void purgeFiles(Collection<FileId> fileIds, UUID deletedBy) {
        if (fileIds.isEmpty()) {
            return;
        }
        // Only rows still TRASHED, so a file restored meanwhile keeps its data.
        UUID[] ids = fileRepository.lockTrashedIds(fileIds.stream().map(FileId::value).toArray(UUID[]::new))
                .toArray(UUID[]::new);
        if (ids.length == 0) {
            return;
        }

        fileRepository.markPurged(ids, LocalDateTime.now(), deletedBy);
        deleteAttachments(ids);
        // Last, like the commit's usage update.
        namespaceRepository.releaseUsedBytesOf(ids);
    }

    // No FK cascades, so one bulk delete per table.
    private void deleteAttachments(UUID[] fileIds) {
        fileVersionRepository.deleteBlocklistsByFileIds(fileIds);
        fileVersionRepository.deleteByFileIds(fileIds);
        fileShareRepository.deleteByFileIds(fileIds);
        fileFavoriteRepository.deleteByFileIds(fileIds);
    }

    @Override
    public void moveSubtree(NamespaceId namespaceId, String prefix, String newPrefix) {
        lockSubtree(namespaceId, prefix);
        translateSlotConflict(() -> fileRepository.moveSubtree(namespaceId.value(), prefix,
                escapeLikePattern(prefix), newPrefix, LocalDateTime.now(), currentAuditor()));
    }

    @Override
    public void trashSubtree(NamespaceId namespaceId, String prefix, LocalDateTime trashedAt) {
        lockSubtree(namespaceId, prefix);
        fileRepository.trashSubtree(namespaceId.value(), prefix, escapeLikePattern(prefix), trashedAt,
                LocalDateTime.now(), currentAuditor());
    }

    @Override
    public void restoreSubtree(NamespaceId namespaceId, String prefix) {
        lockSubtree(namespaceId, prefix);

        translateSlotConflict(() -> fileRepository.restoreSubtree(namespaceId.value(), prefix,
                escapeLikePattern(prefix), LocalDateTime.now(), currentAuditor()));
    }

    // Locked top-down first, as a commit does: the UPDATE alone locks in scan order and could deadlock.
    private void lockSubtree(NamespaceId namespaceId, String prefix) {
        fileRepository.lockSubtreeIds(namespaceId.value(), prefix, escapeLikePattern(prefix));
    }

    // A bulk UPDATE bypasses JPA auditing.
    private UUID currentAuditor() {
        return auditorAware.getCurrentAuditor().orElse(null);
    }

    private static void translateSlotConflict(Runnable update) {
        try {
            update.run();
        } catch (DataIntegrityViolationException e) {
            if (isActiveSlotConflict(e)) {
                throw new BusinessException(FileExceptionCase.FILE_ALREADY_EXISTS);
            }
            throw e;
        }
    }

    @Override
    public Optional<File> findById(FileId fileId) {
        return fileRepository.findById(fileId.value())
                .map(fileMapper::mapFileToDomain);
    }

    @Override
    public List<File> findByNamespaceIdAndPath(NamespaceId namespaceId, String path) {
        return fileRepository
                .findByNamespaceIdAndPathAndStatusNotIn(namespaceId.value(), path, FileStatus.REMOVED)
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    @Override
    public DirectoryPage findDirectoryPage(NamespaceId namespaceId, String path, DirectorySort sort,
                                           String cursor, int limit) {
        Window<FileJpaEntity> window = fileRepository.findBy(
                directoryListingSpec(namespaceId.value(), path),
                query -> query
                        .sortBy(directoryListingSort(sort))
                        .limit(limit)
                        .scroll(DirectoryCursorCodec.decode(cursor, sort)));

        List<File> content = window.getContent().stream()
                .map(fileMapper::mapFileToDomain)
                .toList();

        String nextCursor = !window.isEmpty() && window.hasNext()
                ? DirectoryCursorCodec.encode(window.positionAt(window.size() - 1), sort)
                : null;

        return new DirectoryPage(content, nextCursor, window.hasNext());
    }

    private static Specification<FileJpaEntity> directoryListingSpec(UUID namespaceId, String path) {
        return (root, query, cb) -> cb.and(
                cb.equal(root.get("namespaceId"), namespaceId),
                cb.equal(root.get("path"), path),
                cb.not(root.get("status").in(FileStatus.REMOVED)));
    }

    /** Directories first, then the field, then the id. All non-null: keyset scrolling breaks on nulls. */
    private static Sort directoryListingSort(DirectorySort sort) {
        Sort.Order directoriesFirst = Sort.Order.desc("directory");
        return switch (sort) {
            case NAME_ASC -> Sort.by(directoriesFirst, Sort.Order.asc("name"));
            case NAME_DESC -> Sort.by(directoriesFirst, Sort.Order.desc("name"));
            case MODIFIED_ASC -> Sort.by(directoriesFirst, Sort.Order.asc("updatedAt"));
            case MODIFIED_DESC -> Sort.by(directoriesFirst, Sort.Order.desc("updatedAt"));
        };
    }

    @Override
    public Optional<File> findActiveByNamespaceIdAndPathAndName(NamespaceId namespaceId, String path, String name) {
        return fileRepository
                .findByNamespaceIdAndPathAndNameAndStatusNotIn(namespaceId.value(), path, name, FileStatus.REMOVED)
                .map(fileMapper::mapFileToDomain);
    }

    @Override
    public Set<String> findActiveNamesByNamespaceIdAndPath(NamespaceId namespaceId, String path) {
        return new HashSet<>(fileRepository.findNamesByNamespaceIdAndPathAndStatusNotIn(namespaceId.value(), path, FileStatus.REMOVED));
    }

    @Override
    public List<File> findActiveByNamespaceIdAndPathAndNames(NamespaceId namespaceId, String path, Collection<String> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        return fileRepository
                .findByNamespaceIdAndPathAndNameInAndStatusNotIn(namespaceId.value(), path, names, FileStatus.REMOVED)
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    @Override
    public Optional<File> lockActiveByNamespaceIdAndPathAndName(NamespaceId namespaceId, String path, String name) {
        return fileRepository
                .lockByNamespaceIdAndPathAndNameAndStatusNotIn(namespaceId.value(), path, name, FileStatus.REMOVED)
                .map(fileMapper::mapFileToDomain);
    }

    @Override
    public List<File> lockActiveByNamespaceIdAndPathAndNames(NamespaceId namespaceId, String path, Collection<String> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        return fileRepository
                .lockByNamespaceIdAndPathAndNameInAndStatusNotIn(namespaceId.value(), path, names, FileStatus.REMOVED)
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    @Override
    public Optional<File> lockById(FileId fileId) {
        return fileRepository.lockById(fileId.value()).map(fileMapper::mapFileToDomain);
    }

    @Override
    public List<File> findActiveAncestorDirectories(NamespaceId namespaceId, String path) {
        if (path == null || "/".equals(path)) {
            return List.of();
        }
        // "/a/b/c" → the folders ("/", "a"), ("/a", "b"), ("/a/b", "c"), root-most first.
        List<String> paths = new ArrayList<>();
        List<String> names = new ArrayList<>();
        String walked = "/";
        for (String name : path.substring(1).split("/")) {
            paths.add(walked);
            names.add(name);
            walked = FilePath.child(walked, name);
        }

        Map<List<String>, FileJpaEntity> bySlot = fileRepository.findActiveDirectoriesAt(namespaceId.value(), paths, names)
                .stream()
                .collect(Collectors.toMap(f -> List.of(f.getPath(), f.getName()), f -> f, (a, b) -> a));
        List<File> ancestors = new ArrayList<>();
        for (int i = 0; i < paths.size(); i++) {
            FileJpaEntity directory = bySlot.get(List.of(paths.get(i), names.get(i)));
            if (directory != null) {
                ancestors.add(fileMapper.mapFileToDomain(directory));
            }
        }
        return ancestors;
    }

    @Override
    public List<File> lockTrashedByNamespaceIdAndPathStartingWith(NamespaceId namespaceId, String pathPrefix) {
        return fileRepository
                .lockTrashedSubtreeByNamespaceIdAndPathPrefix(namespaceId.value(), pathPrefix, escapeLikePattern(pathPrefix))
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    @Override
    public List<File> findByNamespaceIdAndPathStartingWith(NamespaceId namespaceId, String pathPrefix) {
        return fileRepository
                .findSubtreeByNamespaceIdAndPathPrefix(namespaceId.value(), pathPrefix, escapeLikePattern(pathPrefix))
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    /** Escapes LIKE metacharacters so a directory name can't widen the subtree match. */
    private static String escapeLikePattern(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Override
    public List<File> findTrashedNotPurged(NamespaceId namespaceId) {
        return fileRepository
                .findByNamespaceIdAndStatus(namespaceId.value(), FileStatus.TRASHED)
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    @Override
    public List<File> findByNamespaceIdAndNameContaining(NamespaceId namespaceId, String query) {
        return fileRepository
                .findByNamespaceIdAndNameContainingIgnoreCaseAndStatusNotIn(namespaceId.value(), query, FileStatus.REMOVED)
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    @Override
    public List<File> findByNamespaceId(NamespaceId namespaceId) {
        return fileRepository
                .findByNamespaceIdAndDirectoryFalseAndStatusNotIn(namespaceId.value(), FileStatus.REMOVED)
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    @Override
    public List<File> findExpiredTrash(LocalDateTime cutoff) {
        return fileRepository
                .findByStatusAndTrashedAtBefore(FileStatus.TRASHED, cutoff)
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    @Override
    public FileVersion saveFileVersion(FileVersion fileVersion) {
        return saveFileVersions(List.of(fileVersion)).getFirst();
    }

    @Override
    public List<FileVersion> saveFileVersions(List<FileVersion> fileVersions) {
        List<FileVersionJpaEntity> entities = fileVersions.stream().map(fileVersion -> new FileVersionJpaEntity(
                fileVersion.getFileId(), fileVersion.getOwnerId(), fileVersion.getFileSize(),
                fileVersion.getUploadId(), fileVersion.getHashes()
        )).toList();
        return fileVersionRepository.saveAll(entities).stream().map(fileMapper::mapFileVersionToDomain).toList();
    }

    @Override
    public List<FileVersion> findAllByIds(Collection<UUID> versionIds) {
        return fileVersionRepository.findAllById(versionIds).stream()
                .map(fileMapper::mapFileVersionToDomain)
                .toList();
    }

    @Override
    public Optional<FileVersion> findByUploadId(UUID uploadId) {
        return fileVersionRepository.findByUploadId(uploadId).map(fileMapper::mapFileVersionToDomain);
    }

    @Override
    public List<FileVersion> findAllByUploadIds(Collection<UUID> uploadIds) {
        if (uploadIds.isEmpty()) {
            return List.of();
        }
        return fileVersionRepository.findByUploadIdIn(uploadIds).stream()
                .map(fileMapper::mapFileVersionToDomain)
                .toList();
    }

    @Override
    public List<FileVersion> findByFileIdOrderByCreatedAtDesc(FileId fileId, int limit) {
        return fileVersionRepository
                .findByFileIdOrderByCreatedAtDesc(fileId.value(), PageRequest.of(0, limit))
                .stream()
                .map(fileMapper::mapFileVersionToDomain)
                .toList();
    }

    // The group-by can scan all of file_version, so it gets the cascade's longer timeout.
    @Override
    @Transactional
    public List<UUID> findFileIdsWithVersionsToPrune(LocalDateTime cutoff, int keep, UUID afterFileId, int limit) {
        fileRepository.extendStatementTimeout();
        return fileVersionRepository.findFileIdsWithVersionsToPrune(cutoff, keep, afterFileId, limit);
    }

    @Override
    public List<FileVersion> findVersionsToPrune(FileId fileId, LocalDateTime cutoff, int keep) {
        return fileVersionRepository.findVersionsToPrune(fileId.value(), cutoff, keep).stream()
                .map(fileMapper::mapFileVersionToDomain)
                .toList();
    }

    @Override
    public void deleteFileVersions(List<FileVersion> versions) {
        // Entity deletes so the blocklist goes with each row.
        fileVersionRepository.deleteAllById(versions.stream().map(FileVersion::getId).toList());
    }

    @Override
    public void extendStatementTimeout() {
        fileRepository.extendStatementTimeout();
    }
}

package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.annotation.PersistenceAdapter;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.infrastructure.jpa.exception.ConstraintViolations;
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
import java.util.Objects;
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
        // 호출자의 이름 중복 확인은 원자적이지 않아 슬롯 제약이 최종으로 막는다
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

    /** 슬롯 제약 위반만 FILE_ALREADY_EXISTS로 바꾸며 나머지는 버그다 */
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
        return ConstraintViolations.violates(e, "uk_file_namespace_path_active_name");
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
        // 그사이 복원된 파일이 지워지지 않도록 아직 TRASHED인 행만 잠근다
        UUID[] ids = fileRepository.lockTrashedIds(fileIds.stream().map(FileId::value).toArray(UUID[]::new))
                .toArray(UUID[]::new);
        if (ids.length == 0) {
            return;
        }

        fileRepository.markPurged(ids, LocalDateTime.now(), deletedBy);
        deleteAttachments(ids);
        // 커밋처럼 사용량 행을 마지막에 잠근다
        namespaceRepository.releaseUsedBytesOf(ids);
    }

    // FK cascade가 없어 테이블마다 지운다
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
    public void restoreSubtree(NamespaceId namespaceId, String prefix, LocalDateTime trashedAt) {
        lockSubtree(namespaceId, prefix);

        translateSlotConflict(() -> fileRepository.restoreSubtree(namespaceId.value(), prefix,
                escapeLikePattern(prefix), trashedAt, LocalDateTime.now(), currentAuditor()));
    }

    @Override
    public void restrictLinkedSubtree(NamespaceId namespaceId, String prefix) {
        fileRepository.restrictLinkedSubtree(namespaceId.value(), prefix, escapeLikePattern(prefix),
                LocalDateTime.now(), currentAuditor());
    }

    // UPDATE만으로는 스캔 순서로 잠겨 교착될 수 있어 커밋처럼 위에서부터 먼저 잠근다
    private void lockSubtree(NamespaceId namespaceId, String prefix) {
        fileRepository.lockSubtreeIds(namespaceId.value(), prefix, escapeLikePattern(prefix));
    }

    // 벌크 UPDATE는 JPA 감사를 거치지 않는다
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
    public List<File> findFilesByIds(Collection<FileId> fileIds) {
        if (fileIds.isEmpty()) {
            return List.of();
        }
        return fileRepository.findByIds(fileIds.stream().map(FileId::value).toArray(UUID[]::new))
                .stream()
                .map(fileMapper::mapFileToDomain)
                .toList();
    }

    @Override
    public List<File> findActiveByNamespaceIdAndPath(NamespaceId namespaceId, String path) {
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

    /** 키셋 스크롤은 null에서 깨지므로 모든 정렬 키가 null이 아니어야 한다 */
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
        Location location = new Location(namespaceId.value(), path);
        return ancestorsByLocation(Set.of(location)).get(location);
    }

    @Override
    public Map<UUID, List<File>> findActiveAncestorDirectories(Collection<File> files) {
        Map<Location, List<File>> byLocation = ancestorsByLocation(
                files.stream().map(Location::of).collect(Collectors.toSet()));
        return files.stream()
                .collect(Collectors.toMap(File::getId, file -> byLocation.get(Location.of(file)), (a, b) -> a));
    }

    private Map<Location, List<File>> ancestorsByLocation(Set<Location> locations) {
        Map<Location, List<Slot>> slotsByLocation = locations.stream()
                .collect(Collectors.toMap(location -> location, Location::ancestorSlots));
        List<Slot> slots = slotsByLocation.values().stream().flatMap(List::stream).distinct().toList();
        Map<Slot, File> directories = slots.isEmpty() ? Map.of() : fileRepository.findActiveDirectoriesAt(
                        slots.stream().map(Slot::namespaceId).toArray(UUID[]::new),
                        slots.stream().map(Slot::path).toArray(String[]::new),
                        slots.stream().map(Slot::name).toArray(String[]::new))
                .stream()
                .collect(Collectors.toMap(f -> new Slot(f.getNamespaceId(), f.getPath(), f.getName()),
                        fileMapper::mapFileToDomain));
        return slotsByLocation.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().stream()
                        .map(directories::get)
                        .filter(Objects::nonNull)
                        .toList()));
    }

    private record Slot(UUID namespaceId, String path, String name) {}

    private record Location(UUID namespaceId, String path) {

        static Location of(File file) {
            return new Location(file.getNamespaceId(), file.getPath());
        }

        /** 루트에 가까운 순서로 반환한다 */
        List<Slot> ancestorSlots() {
            if (path == null || "/".equals(path)) {
                return List.of();
            }
            List<Slot> slots = new ArrayList<>();
            String walked = "/";
            for (String name : path.substring(1).split("/")) {
                slots.add(new Slot(namespaceId, walked, name));
                walked = FilePath.child(walked, name);
            }
            return slots;
        }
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

    /** 폴더 이름의 LIKE 특수문자가 하위 경로 조건을 넓히지 못하게 한다 */
    static String escapeLikePattern(String value) {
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
    public List<File> findTrashedDirectoriesAt(NamespaceId namespaceId, String fullPath) {
        List<Slot> slots = new Location(namespaceId.value(), fullPath).ancestorSlots();
        if (slots.isEmpty()) {
            return List.of();
        }
        Slot slot = slots.getLast();
        return fileRepository
                .findByNamespaceIdAndPathAndNameAndStatusAndDirectoryTrue(
                        slot.namespaceId(), slot.path(), slot.name(), FileStatus.TRASHED)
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

    // file_version 전체를 훑을 수 있어 제한 시간을 늘린다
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
        UUID[] versionIds = versions.stream().map(FileVersion::getId).toArray(UUID[]::new);
        fileVersionRepository.deleteBlocklistsByIds(versionIds);
        fileVersionRepository.deleteByIds(versionIds);
    }

    @Override
    public void extendStatementTimeout() {
        fileRepository.extendStatementTimeout();
    }
}

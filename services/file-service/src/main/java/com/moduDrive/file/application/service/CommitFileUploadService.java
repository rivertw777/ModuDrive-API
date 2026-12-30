package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.core.exception.ExceptionCase;
import com.moduDrive.common.infrastructure.resilience4j.CircuitBreakerExceptionCase;
import com.moduDrive.file.application.port.in.command.CommitDirectoryCommand;
import com.moduDrive.file.application.port.in.command.CommitFileUploadCommand;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase;
import com.moduDrive.file.application.port.out.FindCommittedBlocksPort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileVersionsPort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.application.port.out.FindUploadedBlocksPort;
import com.moduDrive.file.application.port.out.LockCommittedBlocksPort;
import com.moduDrive.file.application.port.out.ReferenceBlocksPort;
import com.moduDrive.file.application.port.out.SaveFileAccessPort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.application.port.out.SaveFileVersionPort;
import com.moduDrive.file.application.port.out.UpdateNamespaceUsagePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileIsDirectory;
import com.moduDrive.file.domain.model.File.FileName;
import com.moduDrive.file.domain.model.File.FileNamespaceId;
import com.moduDrive.file.domain.model.File.FileOwnerId;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.FileVersion;
import com.moduDrive.file.domain.model.FileVersion.FileVersionFileId;
import com.moduDrive.file.domain.model.FileVersion.FileVersionOwnerId;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.exception.FileExceptionCase;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** {@code needBlocks} 응답은 아무것도 바꾸지 않으므로 같은 요청을 다시 보내 끊긴 업로드를 이어 갈 수 있다 */
@UseCase
@RequiredArgsConstructor
class CommitFileUploadService implements CommitFileUploadUseCase {

    /** 5GB를 4MB 블록으로 나눈 개수이며 파일과 묶음에 모두 적용한다 */
    static final int MAX_HASHES_PER_COMMIT = 1280;

    private final FindNamespacePort findNamespacePort;
    private final FindFilePort findFilePort;
    private final SaveFilePort saveFilePort;
    private final FindFileVersionsPort findFileVersionsPort;
    private final SaveFileVersionPort saveFileVersionPort;
    private final LockCommittedBlocksPort lockCommittedBlocksPort;
    private final FindUploadedBlocksPort findUploadedBlocksPort;
    private final ReferenceBlocksPort referenceBlocksPort;
    private final SaveFileAccessPort saveFileAccessPort;
    private final FindCommittedBlocksPort findCommittedBlocksPort;
    private final UpdateNamespaceUsagePort updateNamespaceUsagePort;
    private final TransactionTemplate transactionTemplate;

    @Override
    public List<CommitResult> commit(List<CommitFileUploadCommand> commands) {
        if (commands.isEmpty()) {
            return List.of();
        }
        // 자기 드라이브에만 올릴 수 있다
        UUID ownerId = commands.getFirst().getCallerId();
        Namespace namespace = findNamespacePort.findByUserId(new NamespaceUserId(ownerId))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));
        if (commands.stream().mapToInt(c -> c.getBlocklist().value().size()).sum() > MAX_HASHES_PER_COMMIT) {
            throw new BusinessException(FileExceptionCase.COMMIT_TOO_LARGE);
        }

        CommitResult[] results = new CommitResult[commands.size()];
        Set<String> asked = new LinkedHashSet<>();
        // 업로드 전에 미리 거르는 확인이며 최종 확인은 commitLocked가 한다
        NamespaceId namespaceId = new NamespaceId(namespace.getId());
        long used = namespace.getUsedBytes();

        Map<UUID, FileVersion> doneByUploadId = findFileVersionsPort
                .findAllByUploadIds(commands.stream().map(c -> c.getUploadId().value()).toList()).stream()
                .collect(Collectors.toMap(FileVersion::getUploadId, Function.identity()));
        Map<String, File> activeBySpot = activeFilesAt(namespaceId, commands);
        for (int i = 0; i < commands.size(); i++) {
            CommitFileUploadCommand command = commands.get(i);
            try {
                results[i] = alreadyDone(command, ownerId, doneByUploadId.get(command.getUploadId().value()));
            } catch (BusinessException e) {
                results[i] = CommitResult.failed(e.getExceptionCase());
            }
            if (results[i] == null) {
                long growth = command.getFileSize().value()
                        - sizeOf(activeBySpot.get(FilePath.child(command.getPath(), command.getName())));
                // 줄어드는 파일은 같은 묶음의 늘어나는 파일에 여유를 주지 않는다
                if (growth > 0 && used + growth > namespace.getQuotaBytes()) {
                    results[i] = CommitResult.failed(FileExceptionCase.QUOTA_EXCEEDED);
                } else {
                    used += Math.max(growth, 0);
                    asked.addAll(command.getBlocklist().value());
                }
            }
        }

        Set<String> committed = asked.isEmpty() ? Set.of() : findCommittedBlocksPort.findCommittedHashes(ownerId, asked);
        List<String> notCommitted = asked.stream().filter(h -> !committed.contains(h)).toList();
        Map<String, Integer> found = Map.of();
        // storage-service가 멈춰도 그 응답이 필요한 파일만 실패한다
        ExceptionCase storageDown = null;
        if (!notCommitted.isEmpty()) {
            try {
                found = findUploadedBlocksPort.findUploadedBlocks(ownerId, notCommitted);
            } catch (BusinessException e) {
                storageDown = e.getExceptionCase();
            } catch (FeignException e) {
                storageDown = CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE;
            }
        }
        Map<String, Integer> uploaded = found;

        List<Integer> ready = new ArrayList<>();
        for (int i = 0; i < commands.size(); i++) {
            if (results[i] != null) {
                continue;
            }
            List<String> needBlocks = commands.get(i).getBlocklist().value().stream().distinct()
                    .filter(h -> !committed.contains(h) && !uploaded.containsKey(h))
                    .toList();
            if (!needBlocks.isEmpty()) {
                results[i] = storageDown != null ? CommitResult.failed(storageDown) : CommitResult.need(needBlocks);
            } else {
                ready.add(i);
            }
        }

        List<CommitResult> together = ready.size() > 1
                ? commitTogether(ready.stream().map(commands::get).toList(), namespace, uploaded) : null;
        for (int k = 0; k < ready.size(); k++) {
            int i = ready.get(k);
            results[i] = together != null ? together.get(k) : commitAlone(commands.get(i), ownerId, namespace, uploaded);
        }
        return List.of(results);
    }

    @Override
    public List<DirectoryResult> commitDirectories(List<CommitDirectoryCommand> commands) {
        if (commands.isEmpty()) {
            return List.of();
        }
        UUID ownerId = commands.getFirst().getCallerId();
        Namespace namespace = findNamespacePort.findByUserId(new NamespaceUserId(ownerId))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));
        NamespaceId namespaceId = new NamespaceId(namespace.getId());
        return commands.stream().map(command -> {
            try {
                requireSpot(command.getPath(), command.getName());
                String target = FilePath.child(command.getPath(), command.getName());

                File folder = transactionTemplate.execute(status -> folderAt(namespaceId, target, ownerId, new HashMap<>()));
                return DirectoryResult.created(folder.getId());
            } catch (BusinessException e) {
                return DirectoryResult.failed(e.getExceptionCase());
            } catch (PessimisticLockingFailureException e) {
                return DirectoryResult.failed(CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE);
            }
        }).toList();
    }

    private CommitResult commitAlone(CommitFileUploadCommand command, UUID ownerId, Namespace namespace,
                                     Map<String, Integer> uploaded) {
        Set<String> distinct = new LinkedHashSet<>(command.getBlocklist().value());
        try {
            return transactionTemplate.execute(status -> commitLocked(command, namespace, distinct, uploaded));
        } catch (BusinessException | DataIntegrityViolationException e) {
            // 원래 요청과 재시도가 겹치면 먼저 끝난 쪽의 버전을 답한다
            try {
                CommitResult done = alreadyDone(command, ownerId,
                        findFileVersionsPort.findByUploadId(command.getUploadId().value()).orElse(null));
                if (done != null) {
                    return done;
                }
                if (e instanceof BusinessException business) {
                    return CommitResult.failed(business.getExceptionCase());
                }
                throw e;
            } catch (BusinessException mismatch) {
                return CommitResult.failed(mismatch.getExceptionCase());
            }
        } catch (PessimisticLockingFailureException e) {
            // Postgres가 교착을 푼 경우이며 이 파일만 다시 보내면 된다
            return CommitResult.failed(CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE);
        }
    }

    /** null이면 호출자가 파일별로 커밋한다 */
    private List<CommitResult> commitTogether(List<CommitFileUploadCommand> group, Namespace namespace,
                                              Map<String, Integer> uploaded) {
        if (group.stream().map(c -> FilePath.child(c.getPath(), c.getName())).distinct().count() < group.size()
                || group.stream().map(c -> c.getUploadId().value()).distinct().count() < group.size()) {
            return null;
        }
        try {
            return transactionTemplate.execute(status -> commitTogetherLocked(group, namespace, uploaded));
        } catch (NotTogether | BusinessException | DataIntegrityViolationException | PessimisticLockingFailureException e) {
            return null;
        }
    }

    private static final class NotTogether extends RuntimeException {
        NotTogether() {
            super(null, null, false, false);
        }
    }

    /** 교착을 피하려고 블록, 폴더(위에서 아래로), 파일 슬롯, 사용량 순서로 잠근다 */
    private List<CommitResult> commitTogetherLocked(List<CommitFileUploadCommand> group, Namespace namespace,
                                                    Map<String, Integer> uploaded) {
        UUID ownerId = group.getFirst().getCallerId();
        NamespaceId namespaceId = new NamespaceId(namespace.getId());
        Set<String> distinct = new TreeSet<>();
        group.forEach(c -> distinct.addAll(c.getBlocklist().value()));
        Map<String, Integer> sizeByHash = new HashMap<>(lockCommittedBlocksPort.lockCommittedBlocks(ownerId, distinct));
        if (distinct.stream().anyMatch(h -> !sizeByHash.containsKey(h) && !uploaded.containsKey(h))) {
            throw new NotTogether();
        }
        uploaded.forEach(sizeByHash::putIfAbsent);
        group.forEach(c -> requireShape(c.getBlocklist().value(), sizeByHash, c.getFileSize().value()));

        // 경로 조각 단위로 비교해야 /a/b가 /a-b보다 앞선다
        Map<String, Set<String>> namesByPath = new TreeMap<>(Comparator.comparing((String path) -> path.replace('/', '\0')));
        group.forEach(c -> namesByPath.computeIfAbsent(c.getPath(), path -> new LinkedHashSet<>()).add(c.getName()));
        Map<String, File> bySpot = new HashMap<>();
        Map<String, File> folders = new HashMap<>();
        namesByPath.forEach((path, names) -> {
            folderAt(namespaceId, path, ownerId, folders);
            findFilePort.lockActiveByNamespaceIdAndPathAndNames(namespaceId, path, names)
                    .forEach(f -> bySpot.put(FilePath.child(f.getPath(), f.getName()), f));
        });
        if (bySpot.values().stream().anyMatch(File::isDirectory)) {
            throw new NotTogether();
        }
        List<UUID> currentIds = bySpot.values().stream().map(File::getCurrentVersionId).filter(Objects::nonNull).toList();
        Map<UUID, FileVersion> currentById = currentIds.isEmpty() ? Map.of() : findFileVersionsPort.findAllByIds(currentIds)
                .stream().collect(Collectors.toMap(FileVersion::getId, Function.identity()));

        List<File> created = group.stream()
                .filter(c -> !bySpot.containsKey(FilePath.child(c.getPath(), c.getName())))
                .map(c -> File.create(new FileNamespaceId(namespaceId.value()), new FileName(c.getName()),
                        new FilePath(c.getPath()), new FileOwnerId(ownerId), new FileIsDirectory(false)))
                .toList();
        if (!created.isEmpty()) {
            saveFilePort.saveFiles(created).forEach(f -> bySpot.put(FilePath.child(f.getPath(), f.getName()), f));
        }

        CommitResult[] results = new CommitResult[group.size()];
        List<File> files = new ArrayList<>();
        List<FileVersion> versions = new ArrayList<>();
        Map<String, Integer> countByHash = new TreeMap<>();
        long growth = 0;
        for (int k = 0; k < group.size(); k++) {
            CommitFileUploadCommand command = group.get(k);
            File file = bySpot.get(FilePath.child(command.getPath(), command.getName()));
            FileVersion current = file.getCurrentVersionId() == null ? null : currentById.get(file.getCurrentVersionId());
            files.add(file);
            if (sameContent(current, command)) {
                results[k] = CommitResult.committed(current);
                continue;
            }
            command.getBlocklist().value().forEach(hash -> countByHash.merge(hash, 1, Integer::sum));
            growth += command.getFileSize().value() - sizeOf(file);
            versions.add(FileVersion.create(new FileVersionFileId(file.getId()), new FileVersionOwnerId(ownerId),
                    command.getFileSize(), command.getUploadId(), command.getBlocklist()));
        }

        referenceBlocksPort.referenceBlocks(ownerId, sizeByHash, countByHash);
        List<FileVersion> saved = versions.isEmpty() ? List.of() : saveFileVersionPort.saveFileVersions(versions);
        List<File> uploadedFiles = new ArrayList<>();
        for (int k = 0, v = 0; k < group.size(); k++) {
            if (results[k] == null) {
                FileVersion version = saved.get(v++);
                files.get(k).markUploaded(version.getId(), version.getFileSize());
                uploadedFiles.add(files.get(k));
                results[k] = CommitResult.committed(version);
            }
        }
        saveFilePort.markUploaded(uploadedFiles);
        // 업로드도 최근 문서함에는 파일을 연 것으로 남긴다
        saveFileAccessPort.recordAccesses(ownerId, files.stream().map(File::getId).toList(), LocalDateTime.now());
        if (growth != 0 && !updateNamespaceUsagePort.addUsedBytes(namespaceId, growth)) {
            throw new NotTogether();
        }
        return List.of(results);
    }

    /** null이면 아직 커밋되지 않은 요청이므로 블록을 확인해야 한다 */
    private CommitResult alreadyDone(CommitFileUploadCommand command, UUID ownerId, FileVersion done) {
        requireSpot(command.getPath(), command.getName());

        if (done != null) {
            if (!done.getOwnerId().equals(ownerId)
                    || !done.getHashes().equals(command.getBlocklist().value())
                    || !done.getFileSize().equals(command.getFileSize().value())) {
                throw new BusinessException(FileExceptionCase.INVALID_BLOCKLIST);
            }
            return CommitResult.committed(done);
        }

        long fileSize = command.getFileSize().value();
        if (fileSize > FileVersion.MAX_FILE_SIZE_BYTES) {
            throw new BusinessException(FileExceptionCase.FILE_TOO_LARGE);
        }
        if (command.getBlocklist().value().size() != FileVersion.blockCountFor(fileSize)) {
            throw new BusinessException(FileExceptionCase.INVALID_BLOCKLIST);
        }
        return null;
    }

    /** 정리 작업이 곧 참조할 블록을 지우지 못하도록 블록 행부터 잠근다 */
    private CommitResult commitLocked(CommitFileUploadCommand command, Namespace namespace,
                                      Set<String> distinct, Map<String, Integer> uploaded) {
        UUID ownerId = command.getCallerId();
        long fileSize = command.getFileSize().value();
        List<String> blocklist = command.getBlocklist().value();
        Map<String, Integer> sizeByHash = new HashMap<>(lockCommittedBlocksPort.lockCommittedBlocks(ownerId, distinct));
        List<String> gone = distinct.stream()
                .filter(h -> !sizeByHash.containsKey(h) && !uploaded.containsKey(h))
                .toList();
        if (!gone.isEmpty()) {
            return CommitResult.need(gone);
        }
        uploaded.forEach(sizeByHash::putIfAbsent);
        requireShape(blocklist, sizeByHash, fileSize);

        String path = command.getPath();
        String name = command.getName();
        NamespaceId namespaceId = new NamespaceId(namespace.getId());
        File file = fileAt(namespaceId, path, name, ownerId);

        long replaced = sizeOf(file);
        // 내용이 같으면 새 버전을 만들지 않는다
        FileVersion current = file.getCurrentVersionId() == null ? null
                : findFileVersionsPort.findAllByIds(List.of(file.getCurrentVersionId())).stream().findFirst().orElse(null);
        if (sameContent(current, command)) {
            saveFileAccessPort.recordAccesses(ownerId, List.of(file.getId()), LocalDateTime.now());
            return CommitResult.committed(current);
        }

        Map<String, Integer> countByHash = new HashMap<>();
        blocklist.forEach(hash -> countByHash.merge(hash, 1, Integer::sum));
        referenceBlocksPort.referenceBlocks(ownerId, sizeByHash, countByHash);

        FileVersion version = saveFileVersionPort.saveFileVersion(FileVersion.create(
                new FileVersionFileId(file.getId()),
                new FileVersionOwnerId(ownerId),
                command.getFileSize(),
                command.getUploadId(),
                command.getBlocklist()));
        file.markUploaded(version.getId(), version.getFileSize());
        saveFilePort.saveFile(file);
        // 업로드도 최근 문서함에는 파일을 연 것으로 남긴다
        saveFileAccessPort.recordAccesses(ownerId, List.of(file.getId()), LocalDateTime.now());
        // 앞의 용량 확인은 원자적이지 않아 여기서 최종으로 막는다
        if (!updateNamespaceUsagePort.addUsedBytes(namespaceId, fileSize - replaced)) {
            throw new BusinessException(FileExceptionCase.QUOTA_EXCEEDED);
        }
        return CommitResult.committed(version);
    }

    private File fileAt(NamespaceId namespaceId, String path, String name, UUID ownerId) {
        Optional<File> existing = findFilePort.lockActiveByNamespaceIdAndPathAndName(namespaceId, path, name);
        if (existing.isPresent()) {
            File file = existing.get();
            if (file.isDirectory()) {
                throw new BusinessException(FileExceptionCase.FILE_ALREADY_EXISTS);
            }
            return file;
        }
        folderAt(namespaceId, path, ownerId, new HashMap<>());
        return saveFilePort.saveFile(File.create(new FileNamespaceId(namespaceId.value()), new FileName(name),
                new FilePath(path), new FileOwnerId(ownerId), new FileIsDirectory(false)));
    }

    /** 루트면 null을 반환하며 {@code known}에는 이미 잠근 폴더를 담는다 */
    private File folderAt(NamespaceId namespaceId, String path, UUID ownerId, Map<String, File> known) {
        FileNamespaceId fileNamespaceId = new FileNamespaceId(namespaceId.value());
        FileOwnerId fileOwnerId = new FileOwnerId(ownerId);
        String parent = "/";
        File folder = null;

        for (String segment : "/".equals(path) ? new String[0] : path.substring(1).split("/")) {
            // 그사이 휴지통으로 가지 않도록 위에서 아래로 잠근다
            String at = parent;
            parent = FilePath.child(parent, segment);
            folder = known.get(parent);
            if (folder != null) {
                continue;
            }
            Optional<File> found = findFilePort.lockActiveByNamespaceIdAndPathAndName(namespaceId, at, segment);
            if (found.isEmpty()) {
                // 다른 커밋이 먼저 만들었으면 그 폴더를 잠근다
                found = saveFilePort.saveDirectoryIfAbsent(
                                File.createDirectory(fileNamespaceId, new FileName(segment), new FilePath(at), fileOwnerId))
                        .or(() -> findFilePort.lockActiveByNamespaceIdAndPathAndName(namespaceId, at, segment));
            }
            if (found.isEmpty() || !found.get().isDirectory()) {
                throw new BusinessException(FileExceptionCase.FILE_ALREADY_EXISTS);
            }
            folder = found.get();
            known.put(parent, folder);
        }
        return folder;
    }

    private Map<String, File> activeFilesAt(NamespaceId namespaceId, List<CommitFileUploadCommand> commands) {
        Map<String, File> bySpot = new HashMap<>();
        commands.stream().collect(Collectors.groupingBy(CommitFileUploadCommand::getPath,
                        Collectors.mapping(CommitFileUploadCommand::getName, Collectors.toSet())))
                .forEach((path, names) -> findFilePort.findActiveByNamespaceIdAndPathAndNames(namespaceId, path, names)
                        .forEach(file -> bySpot.put(FilePath.child(file.getPath(), file.getName()), file)));
        return bySpot;
    }

    private static long sizeOf(File existing) {
        return existing == null || existing.isDirectory() || existing.getFileSize() == null
                ? 0 : existing.getFileSize();
    }

    private static boolean sameContent(FileVersion current, CommitFileUploadCommand command) {
        return current != null && current.getFileSize().equals(command.getFileSize().value())
                && current.getHashes().equals(command.getBlocklist().value());
    }

    private static void requireSpot(String path, String name) {
        if (!FilePath.isCanonical(path) || !FileName.isValid(name)
                || path.length() > FilePath.MAX_LENGTH || name.length() > FileName.MAX_LENGTH) {
            throw new BusinessException(FileExceptionCase.INVALID_BATCH_ITEM);
        }
    }

    /** 크기는 클라이언트의 주장이 아니라 storage-service가 받은 값을 쓴다 */
    private static void requireShape(List<String> blocklist, Map<String, Integer> sizeByHash, long fileSize) {
        long total = 0;
        for (int i = 0; i < blocklist.size(); i++) {
            int size = sizeByHash.get(blocklist.get(i));
            boolean last = i == blocklist.size() - 1;
            if (last ? size < 1 || size > FileVersion.BLOCK_SIZE : size != FileVersion.BLOCK_SIZE) {
                throw new BusinessException(FileExceptionCase.INVALID_BLOCKLIST);
            }
            total += size;
        }
        if (total != fileSize) {
            throw new BusinessException(FileExceptionCase.INVALID_BLOCKLIST);
        }
    }
}

package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.file.application.port.in.usecase.PurgeExpiredTrashUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.domain.model.File;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@UseCase
@RequiredArgsConstructor
class PurgeExpiredTrashService implements PurgeExpiredTrashUseCase {

    private static final int TRASH_RETENTION_DAYS = 30;

    private final FindFilePort findFilePort;
    private final FilePurger filePurger;

    // 휴지통 항목마다 따로 커밋하도록 @Transactional을 붙이지 않는다
    @Override
    public void purgeExpiredTrash() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(TRASH_RETENTION_DAYS);
        List<File> expired = findFilePort.findExpiredTrash(cutoff);

        // 폴더를 지우면 하위도 함께 지워지므로 최상위 항목만 고른다
        expired.stream()
                .collect(Collectors.groupingBy(File::getNamespaceId))
                .forEach(this::purgeRootsInNamespace);
    }

    private void purgeRootsInNamespace(UUID namespaceId, List<File> expiredInNamespace) {
        Set<String> expiredDirectoryFullPaths = expiredInNamespace.stream()
                .filter(File::isDirectory)
                .map(File::fullPath)
                .collect(Collectors.toSet());

        expiredInNamespace.stream()
                .filter(file -> !expiredDirectoryFullPaths.contains(file.getPath()))
                .forEach(this::purgeRootSkippingFailures);
    }

    private void purgeRootSkippingFailures(File root) {
        try {
            filePurger.purgeRoot(root, null);
        } catch (RuntimeException e) {
            log.error("Failed to purge expired trash root fileId={} namespaceId={}", root.getId(), root.getNamespaceId(), e);
        }
    }
}

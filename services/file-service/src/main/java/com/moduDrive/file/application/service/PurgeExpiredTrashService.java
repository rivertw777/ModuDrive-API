package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.file.application.port.in.usecase.PurgeExpiredTrashUseCase;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.domain.model.File;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;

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
        findFilePort.findExpiredTrashRoots(cutoff).forEach(this::purgeRootSkippingFailures);
    }

    private void purgeRootSkippingFailures(File root) {
        try {
            filePurger.purgeRoot(root, null);
        } catch (RuntimeException e) {
            log.error("Failed to purge expired trash root fileId={} namespaceId={}", root.getId(), root.getNamespaceId(), e);
        }
    }
}

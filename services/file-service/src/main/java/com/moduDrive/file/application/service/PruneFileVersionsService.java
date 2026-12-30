package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.file.application.port.in.usecase.PruneFileVersionsUseCase;
import com.moduDrive.file.application.port.out.FindFileVersionsPort;
import com.moduDrive.file.domain.model.File.FileId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** 현재 버전은 항상 남기고, 나머지는 최신 5개 안에 들면서 30일이 지나지 않은 것만 남긴다 */
@Slf4j
@UseCase
@RequiredArgsConstructor
class PruneFileVersionsService implements PruneFileVersionsUseCase {

    static final Duration RETENTION = Duration.ofDays(30);
    static final int KEEP = 5;
    static final int BATCH_SIZE = 500;

    private final FindFileVersionsPort findFileVersionsPort;
    private final FileVersionPruner fileVersionPruner;

    // 파일마다 따로 커밋하도록 @Transactional을 붙이지 않는다
    @Override
    public void pruneFileVersions() {
        LocalDateTime cutoff = LocalDateTime.now().minus(RETENTION);
        UUID after = new UUID(0, 0);
        int pruned = 0;
        List<UUID> fileIds;
        do {
            fileIds = findFileVersionsPort.findFileIdsWithVersionsToPrune(cutoff, KEEP, after, BATCH_SIZE);
            for (UUID fileId : fileIds) {
                pruned += pruneSkippingFailures(new FileId(fileId), cutoff);
            }
            if (!fileIds.isEmpty()) {
                after = fileIds.getLast();
            }
        } while (fileIds.size() == BATCH_SIZE);
        if (pruned > 0) {
            log.info("Pruned {} file version(s) past retention", pruned);
        }
    }

    private int pruneSkippingFailures(FileId fileId, LocalDateTime cutoff) {
        try {
            return fileVersionPruner.prune(fileId, cutoff, KEEP);
        } catch (PessimisticLockingFailureException e) {
            // 교착으로 실패한 파일은 다음 실행에서 다시 처리한다
            log.warn("Pruning versions of fileId={} lost a lock race; retried next run", fileId.value());
            return 0;
        } catch (RuntimeException e) {
            log.error("Failed to prune versions of fileId={}", fileId.value(), e);
            return 0;
        }
    }
}

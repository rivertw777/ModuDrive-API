package com.moduDrive.file.adapter.in.scheduler;

import com.moduDrive.file.application.port.in.usecase.PruneFileVersionsUseCase;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Under ShedLock, since the sweep walks every file and concurrent instances would only repeat each other. */
@Component
@RequiredArgsConstructor
class FileVersionRetentionScheduler {

    private final PruneFileVersionsUseCase pruneFileVersionsUseCase;

    @Scheduled(fixedDelay = 60 * 60 * 1000, initialDelay = 2 * 60 * 1000)
    @SchedulerLock(name = "pruneFileVersions", lockAtMostFor = "PT50M", lockAtLeastFor = "PT1M")
    public void pruneFileVersions() {
        pruneFileVersionsUseCase.pruneFileVersions();
    }
}

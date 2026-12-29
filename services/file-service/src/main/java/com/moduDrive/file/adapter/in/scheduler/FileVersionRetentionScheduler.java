package com.moduDrive.file.adapter.in.scheduler;

import com.moduDrive.file.application.port.in.usecase.PruneFileVersionsUseCase;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 모든 파일을 훑는 작업이라 여러 인스턴스가 반복하지 않도록 ShedLock을 건다 */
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

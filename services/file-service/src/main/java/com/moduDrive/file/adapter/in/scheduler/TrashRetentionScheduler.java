package com.moduDrive.file.adapter.in.scheduler;

import com.moduDrive.file.application.port.in.usecase.PurgeExpiredTrashUseCase;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** ShedLock lets only one instance run the sweep per tick. */
@Component
@RequiredArgsConstructor
class TrashRetentionScheduler {

    private final PurgeExpiredTrashUseCase purgeExpiredTrashUseCase;

    // Runs at noon KST because demo is stopped at night.
    @Scheduled(cron = "0 0 12 * * *")
    @SchedulerLock(name = "purgeExpiredTrash", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpiredTrash() {
        purgeExpiredTrashUseCase.purgeExpiredTrash();
    }
}

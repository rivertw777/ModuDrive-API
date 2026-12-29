package com.moduDrive.file.adapter.in.scheduler;

import com.moduDrive.file.application.port.in.usecase.PurgeExpiredTrashUseCase;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class TrashRetentionScheduler {

    private final PurgeExpiredTrashUseCase purgeExpiredTrashUseCase;

    // demo가 밤에 정지하므로 정오(KST)에 실행한다
    @Scheduled(cron = "0 0 12 * * *")
    @SchedulerLock(name = "purgeExpiredTrash", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpiredTrash() {
        purgeExpiredTrashUseCase.purgeExpiredTrash();
    }
}

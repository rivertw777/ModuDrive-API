package com.moduDrive.file.adapter.in.scheduler;

import com.moduDrive.file.application.port.in.usecase.PurgeUnreferencedBlocksUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** SKIP LOCKED로 행을 나눠 가져가므로 ShedLock이 필요 없다 */
@Component
@RequiredArgsConstructor
class UnreferencedBlockScheduler {

    private final PurgeUnreferencedBlocksUseCase purgeUnreferencedBlocksUseCase;

    @Scheduled(fixedDelay = 60 * 60 * 1000, initialDelay = 60 * 1000)
    public void purgeUnreferencedBlocks() {
        int batchSize;
        do {
            batchSize = purgeUnreferencedBlocksUseCase.purgeUnreferencedBlocks();
        } while (batchSize >= PurgeUnreferencedBlocksUseCase.BATCH_SIZE);
    }
}

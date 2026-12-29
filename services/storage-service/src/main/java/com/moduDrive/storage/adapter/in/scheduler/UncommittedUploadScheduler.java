package com.moduDrive.storage.adapter.in.scheduler;

import com.moduDrive.storage.application.port.in.usecase.PurgeUncommittedUploadsUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 블록마다 Redis에서 원자적으로 선점하므로 ShedLock이 필요 없다 */
@Component
@RequiredArgsConstructor
class UncommittedUploadScheduler {

    private final PurgeUncommittedUploadsUseCase purgeUncommittedUploadsUseCase;

    @Scheduled(fixedDelay = 60 * 60 * 1000)
    public void purgeUncommittedUploads() {
        purgeUncommittedUploadsUseCase.purgeUncommittedUploads();
    }
}

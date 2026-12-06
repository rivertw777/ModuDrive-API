package com.moduDrive.storage.adapter.in.scheduler;

import com.moduDrive.storage.application.port.in.usecase.PurgeUncommittedUploadsUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** No ShedLock needed. Each block is claimed atomically in Redis, so instances split the work. */
@Component
@RequiredArgsConstructor
class UncommittedUploadScheduler {

    private final PurgeUncommittedUploadsUseCase purgeUncommittedUploadsUseCase;

    @Scheduled(fixedDelay = 60 * 60 * 1000)
    public void purgeUncommittedUploads() {
        purgeUncommittedUploadsUseCase.purgeUncommittedUploads();
    }
}

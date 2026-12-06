package com.moduDrive.storage.adapter.in.warmup;

import com.moduDrive.storage.application.port.in.usecase.FindUploadedBlocksUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** Looks up an unknown owner's blocks before readiness turns ready, so the first commit doesn't open the Redis connection. */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class StorageWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;
    private static final List<String> UNKNOWN_BLOCK = List.of("0".repeat(64));

    private final FindUploadedBlocksUseCase findUploadedBlocksUseCase;

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            for (int i = 0; i < ROUNDS; i++) {
                findUploadedBlocksUseCase.findUploadedBlocks(UUID.randomUUID(), UNKNOWN_BLOCK);
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }
}

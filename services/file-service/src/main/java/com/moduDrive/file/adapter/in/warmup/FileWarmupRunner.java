package com.moduDrive.file.adapter.in.warmup;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.ListDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.ListDirectoryUseCase;
import com.moduDrive.file.domain.model.DirectorySort;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Lists an unknown member's drive before readiness turns ready, so the first real list doesn't pay for the first query. */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class FileWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;

    private final ListDirectoryUseCase listDirectoryUseCase;

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            for (int i = 0; i < ROUNDS; i++) {
                try {
                    listDirectoryUseCase.listDirectory(
                            new ListDirectoryCommand(UUID.randomUUID(), "/", DirectorySort.NAME_ASC, null, 0));
                } catch (BusinessException e) {
                    if (e.getExceptionCase() != FileExceptionCase.NAMESPACE_NOT_FOUND) {
                        throw e;
                    }
                }
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }
}

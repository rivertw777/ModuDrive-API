package com.moduDrive.file.adapter.in.warmup;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.CommitFileUploadCommand;
import com.moduDrive.file.application.port.in.command.ListDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase.CommitResult;
import com.moduDrive.file.application.port.in.usecase.ListDirectoryUseCase;
import com.moduDrive.file.domain.model.DirectorySort;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Lists the warmup account's drive and commits a file whose block was never uploaded, before readiness turns
 * ready. That commit only answers needBlocks, so it writes nothing but still runs the queries and the
 * storage-service call of a real upload.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "modudrive.warmup.enabled", matchIfMissing = true)
class FileWarmupRunner implements ApplicationRunner {

    static final int ROUNDS = 10;

    private final ListDirectoryUseCase listDirectoryUseCase;
    private final CommitFileUploadUseCase commitFileUploadUseCase;
    private final UUID warmupMemberId;

    FileWarmupRunner(ListDirectoryUseCase listDirectoryUseCase, CommitFileUploadUseCase commitFileUploadUseCase,
                     @Value("${modudrive.warmup.member-id:#{null}}") UUID warmupMemberId) {
        this.listDirectoryUseCase = listDirectoryUseCase;
        this.commitFileUploadUseCase = commitFileUploadUseCase;
        this.warmupMemberId = warmupMemberId;
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        try {
            for (int i = 0; i < ROUNDS; i++) {
                if (warmupMemberId == null) {
                    listUnknownMember();
                    continue;
                }
                listDirectoryUseCase.listDirectory(
                        new ListDirectoryCommand(warmupMemberId, "/", DirectorySort.NAME_ASC, null, 0));
                CommitResult result = commitFileUploadUseCase.commit(List.of(new CommitFileUploadCommand(
                        warmupMemberId, "/", "warmup", UUID.randomUUID(), 1, List.of(unknownHash())))).getFirst();
                // A failure, such as storage-service being down, stops here so the circuit breaker doesn't
                // count a burst of failures.
                if (result.error() != null) {
                    throw new IllegalStateException("Warmup commit failed with " + result.error());
                }
            }
            log.info("JVM warmup finished in {}ms", System.currentTimeMillis() - start);
        } catch (RuntimeException e) {
            // A failed warmup only leaves the first requests slow, so the task still starts.
            log.warn("JVM warmup failed", e);
        }
    }

    private void listUnknownMember() {
        try {
            listDirectoryUseCase.listDirectory(
                    new ListDirectoryCommand(UUID.randomUUID(), "/", DirectorySort.NAME_ASC, null, 0));
        } catch (BusinessException e) {
            if (e.getExceptionCase() != FileExceptionCase.NAMESPACE_NOT_FOUND) {
                throw e;
            }
        }
    }

    // Two random UUIDs make the 64 hex characters of a block hash nobody has.
    private static String unknownHash() {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
    }
}

package com.moduDrive.file.adapter.in.warmup;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.infrastructure.resilience4j.CircuitBreakerExceptionCase;
import com.moduDrive.file.application.port.in.command.CommitFileUploadCommand;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase.CommitResult;
import com.moduDrive.file.application.port.in.usecase.ListDirectoryUseCase;
import com.moduDrive.file.exception.FileExceptionCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class FileWarmupRunnerTest {

    private final UUID warmupMemberId = UUID.randomUUID();

    @Mock
    private ListDirectoryUseCase listDirectoryUseCase;
    @Mock
    private CommitFileUploadUseCase commitFileUploadUseCase;

    @Nested
    @DisplayName("웜업 계정이 설정돼 있을 때")
    class WhenAccountIsSet {

        @Test
        void listsAndCommitsAnUnknownBlockEveryRound() {
            given(commitFileUploadUseCase.commit(anyList())).willReturn(List.of(CommitResult.need(List.of("hash"))));

            new FileWarmupRunner(listDirectoryUseCase, commitFileUploadUseCase, warmupMemberId).run(null);

            then(listDirectoryUseCase).should(times(FileWarmupRunner.ROUNDS)).listDirectory(any());
            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<CommitFileUploadCommand>> commits = ArgumentCaptor.forClass(List.class);
            then(commitFileUploadUseCase).should(times(FileWarmupRunner.ROUNDS)).commit(commits.capture());
            assertThat(commits.getAllValues())
                    .flatExtracting(commands -> commands)
                    .allSatisfy(command -> {
                        assertThat(command.getCallerId()).isEqualTo(warmupMemberId);
                        assertThat(command.getBlocklist().value()).singleElement().asString().matches("[0-9a-f]{64}");
                    });
        }

        @Test
        void stopsWhenTheCommitFails() {
            given(commitFileUploadUseCase.commit(anyList()))
                    .willReturn(List.of(CommitResult.failed(CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE)));

            assertThatCode(() -> new FileWarmupRunner(listDirectoryUseCase, commitFileUploadUseCase, warmupMemberId).run(null))
                    .doesNotThrowAnyException();

            then(commitFileUploadUseCase).should(times(1)).commit(anyList());
        }
    }

    @Nested
    @DisplayName("웜업 계정이 없을 때")
    class WhenAccountIsNotSet {

        @Test
        void onlyListsAnUnknownMember() {
            given(listDirectoryUseCase.listDirectory(any()))
                    .willThrow(new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));

            new FileWarmupRunner(listDirectoryUseCase, commitFileUploadUseCase, null).run(null);

            then(listDirectoryUseCase).should(times(FileWarmupRunner.ROUNDS)).listDirectory(any());
            then(commitFileUploadUseCase).shouldHaveNoInteractions();
        }
    }
}

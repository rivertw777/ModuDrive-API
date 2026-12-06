package com.moduDrive.file.adapter.in.warmup;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.usecase.ListDirectoryUseCase;
import com.moduDrive.file.exception.FileExceptionCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class FileWarmupRunnerTest {

    @Mock
    private ListDirectoryUseCase listDirectoryUseCase;
    @InjectMocks
    private FileWarmupRunner fileWarmupRunner;

    @Nested
    @DisplayName("없는 회원이라 네임스페이스가 없을 때")
    class WhenNamespaceIsMissing {

        @Test
        void runsEveryRound() {
            given(listDirectoryUseCase.listDirectory(any()))
                    .willThrow(new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));

            fileWarmupRunner.run(null);

            then(listDirectoryUseCase).should(times(FileWarmupRunner.ROUNDS)).listDirectory(any());
        }
    }

    @Nested
    @DisplayName("예상하지 못한 실패가 날 때")
    class WhenSomethingElseFails {

        @Test
        void stopsWithoutFailingStartup() {
            given(listDirectoryUseCase.listDirectory(any())).willThrow(new IllegalStateException("db down"));

            assertThatCode(() -> fileWarmupRunner.run(null)).doesNotThrowAnyException();

            then(listDirectoryUseCase).should(times(1)).listDirectory(any());
        }
    }
}

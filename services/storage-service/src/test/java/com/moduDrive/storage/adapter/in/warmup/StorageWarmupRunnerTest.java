package com.moduDrive.storage.adapter.in.warmup;

import com.moduDrive.storage.application.port.in.usecase.FindUploadedBlocksUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class StorageWarmupRunnerTest {

    @Mock
    private FindUploadedBlocksUseCase findUploadedBlocksUseCase;
    @InjectMocks
    private StorageWarmupRunner storageWarmupRunner;

    @Nested
    @DisplayName("조회가 성공할 때")
    class WhenFound {

        @Test
        void runsEveryRound() {
            storageWarmupRunner.run(null);

            then(findUploadedBlocksUseCase).should(times(StorageWarmupRunner.ROUNDS)).findUploadedBlocks(any(), anyList());
        }
    }

    @Nested
    @DisplayName("Redis가 응답하지 않을 때")
    class WhenRedisIsDown {

        @Test
        void stopsWithoutFailingStartup() {
            given(findUploadedBlocksUseCase.findUploadedBlocks(any(), anyList()))
                    .willThrow(new IllegalStateException("redis down"));

            assertThatCode(() -> storageWarmupRunner.run(null)).doesNotThrowAnyException();

            then(findUploadedBlocksUseCase).should(times(1)).findUploadedBlocks(any(), anyList());
        }
    }
}

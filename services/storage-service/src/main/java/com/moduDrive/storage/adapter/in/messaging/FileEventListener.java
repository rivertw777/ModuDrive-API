package com.moduDrive.storage.adapter.in.messaging;

import com.moduDrive.common.core.annotation.EventListener;
import com.moduDrive.common.event.file.BlocksPurgeRequested;
import com.moduDrive.common.event.file.FileQueues;
import com.moduDrive.storage.application.port.in.command.PurgeBlocksCommand;
import com.moduDrive.storage.application.port.in.usecase.PurgeBlocksUseCase;
import com.moduDrive.storage.domain.vo.BlockOwnerId;
import io.awspring.cloud.sqs.annotation.SqsListener;
import lombok.RequiredArgsConstructor;

@EventListener
@RequiredArgsConstructor
class FileEventListener {

    private final PurgeBlocksUseCase purgeBlocksUseCase;

    /** 없는 블록을 지워도 달라지는 것이 없어 중복 확인을 하지 않는다 */
    @SqsListener(FileQueues.BLOCKS_PURGE_REQUESTED)
    void onBlocksPurgeRequested(BlocksPurgeRequested event) {
        purgeBlocksUseCase.purgeBlocks(new PurgeBlocksCommand(
                new BlockOwnerId(event.ownerId()), event.hashes(),
                event.decidedAt()));
    }
}

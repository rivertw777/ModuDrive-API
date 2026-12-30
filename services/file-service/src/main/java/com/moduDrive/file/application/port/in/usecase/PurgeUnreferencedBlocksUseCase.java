package com.moduDrive.file.application.port.in.usecase;

public interface PurgeUnreferencedBlocksUseCase {

    int BATCH_SIZE = 500;

    /** 처리한 개수를 반환하며 배치가 꽉 찼으면 더 남았을 수 있다 */
    int purgeUnreferencedBlocks();
}

package com.moduDrive.file.application.port.in.usecase;

public interface PurgeUnreferencedBlocksUseCase {

    int BATCH_SIZE = 500;

    /** Returns how many it claimed; a full batch means there may be more. */
    int purgeUnreferencedBlocks();
}

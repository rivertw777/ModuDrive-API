package com.moduDrive.file.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PurgeStorageBlocksPort {

    /** 행을 지우는 트랜잭션 안에서 호출해야 한다 */
    void purgeBlocks(UUID ownerId, List<String> hashes, Instant decidedAt);
}

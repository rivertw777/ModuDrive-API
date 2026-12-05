package com.moduDrive.file.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PurgeStorageBlocksPort {

    /** Call it inside the transaction that deletes the rows (outbox). */
    void purgeBlocks(UUID ownerId, List<String> hashes, Instant decidedAt);
}

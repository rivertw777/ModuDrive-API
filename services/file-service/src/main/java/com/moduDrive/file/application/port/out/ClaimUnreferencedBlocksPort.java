package com.moduDrive.file.application.port.out;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ClaimUnreferencedBlocksPort {

    /** Concurrent claims never return the same row; rows a commit holds are skipped. */
    List<UnreferencedBlock> claimUnreferenced(LocalDateTime cutoff, int limit);

    record UnreferencedBlock(UUID ownerId, String hash) {}
}

package com.moduDrive.file.application.port.out;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface LockCommittedBlocksPort {

    /** Locked so the unreferenced-block sweep can't delete one this commit is about to reference. */
    Map<String, Integer> lockCommittedBlocks(UUID ownerId, Collection<String> hashes);
}

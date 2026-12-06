package com.moduDrive.file.application.port.out;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public interface FindCommittedBlocksPort {

    Set<String> findCommittedHashes(UUID ownerId, Collection<String> hashes);
}

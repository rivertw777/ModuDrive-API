package com.moduDrive.storage.application.port.out;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface FindCommittedBlocksPort {

    Set<String> findCommitted(UUID ownerId, List<String> hashes);
}

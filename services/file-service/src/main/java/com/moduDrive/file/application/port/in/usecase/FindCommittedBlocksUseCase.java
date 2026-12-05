package com.moduDrive.file.application.port.in.usecase;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface FindCommittedBlocksUseCase {

    Set<String> findCommittedBlocks(UUID ownerId, List<String> hashes);
}

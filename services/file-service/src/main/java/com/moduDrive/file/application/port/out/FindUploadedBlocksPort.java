package com.moduDrive.file.application.port.out;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface FindUploadedBlocksPort {

    Map<String, Integer> findUploadedBlocks(UUID ownerId, Collection<String> hashes);
}

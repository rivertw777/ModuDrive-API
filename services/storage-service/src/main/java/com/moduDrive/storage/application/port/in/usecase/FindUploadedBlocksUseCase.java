package com.moduDrive.storage.application.port.in.usecase;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface FindUploadedBlocksUseCase {

    Map<String, Integer> findUploadedBlocks(UUID ownerId, List<String> hashes);
}

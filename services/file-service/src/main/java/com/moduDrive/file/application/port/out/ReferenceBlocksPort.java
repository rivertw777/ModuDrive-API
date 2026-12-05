package com.moduDrive.file.application.port.out;

import java.util.Map;
import java.util.UUID;

public interface ReferenceBlocksPort {

    void referenceBlocks(UUID ownerId, Map<String, Integer> sizeByHash, Map<String, Integer> countByHash);
}

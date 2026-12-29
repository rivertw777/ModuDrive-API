package com.moduDrive.file.application.port.out;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface LockCommittedBlocksPort {

    /** 정리 작업이 이 커밋이 참조할 블록을 지우지 못하도록 행을 잠근다 */
    Map<String, Integer> lockCommittedBlocks(UUID ownerId, Collection<String> hashes);
}

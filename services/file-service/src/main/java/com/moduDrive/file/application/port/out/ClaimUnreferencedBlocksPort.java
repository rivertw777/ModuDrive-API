package com.moduDrive.file.application.port.out;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ClaimUnreferencedBlocksPort {

    /** 동시에 호출해도 같은 행을 반환하지 않으며 커밋이 잡은 행은 건너뛴다 */
    List<UnreferencedBlock> claimUnreferenced(LocalDateTime cutoff, int limit);

    record UnreferencedBlock(UUID ownerId, String hash) {}
}

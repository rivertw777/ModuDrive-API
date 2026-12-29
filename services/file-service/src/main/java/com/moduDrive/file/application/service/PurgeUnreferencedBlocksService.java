package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.file.application.port.in.usecase.PurgeUnreferencedBlocksUseCase;
import com.moduDrive.file.application.port.out.ClaimUnreferencedBlocksPort;
import com.moduDrive.file.application.port.out.ClaimUnreferencedBlocksPort.UnreferencedBlock;
import com.moduDrive.file.application.port.out.PurgeStorageBlocksPort;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** 같은 내용을 다시 올리면 재사용할 수 있도록 참조 없는 블록을 하루 동안 둔다 */
@UseCase
@RequiredArgsConstructor
class PurgeUnreferencedBlocksService implements PurgeUnreferencedBlocksUseCase {

    static final Duration GRACE = Duration.ofHours(24);

    private final ClaimUnreferencedBlocksPort claimUnreferencedBlocksPort;
    private final PurgeStorageBlocksPort purgeStorageBlocksPort;

    @Transactional
    @Override
    public int purgeUnreferencedBlocks() {
        Instant decidedAt = Instant.now();
        List<UnreferencedBlock> claimed = claimUnreferencedBlocksPort.claimUnreferenced(
                LocalDateTime.now().minus(GRACE), BATCH_SIZE);
        Map<UUID, List<String>> hashesByOwner = claimed.stream().collect(Collectors.groupingBy(
                UnreferencedBlock::ownerId, Collectors.mapping(UnreferencedBlock::hash, Collectors.toList())));
        hashesByOwner.forEach((ownerId, hashes) -> purgeStorageBlocksPort.purgeBlocks(ownerId, hashes, decidedAt));
        return claimed.size();
    }
}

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

/** An unreferenced block is kept for a day, so re-committing the same bytes just references it again. */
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

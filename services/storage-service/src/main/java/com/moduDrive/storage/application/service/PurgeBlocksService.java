package com.moduDrive.storage.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.storage.application.port.in.command.PurgeBlocksCommand;
import com.moduDrive.storage.application.port.in.usecase.PurgeBlocksUseCase;
import com.moduDrive.storage.application.port.out.DeleteBlocksPort;
import com.moduDrive.storage.application.port.out.FindScheduledUploadsPort;
import com.moduDrive.storage.domain.model.Blocks;
import lombok.RequiredArgsConstructor;

import java.time.Instant;
import java.util.Set;

/** Skips blocks whose upload URL was signed within {@link Blocks#UPLOAD_TTL}: a commit may still take them. */
@UseCase
@RequiredArgsConstructor
class PurgeBlocksService implements PurgeBlocksUseCase {

    private final DeleteBlocksPort deleteBlocksPort;
    private final FindScheduledUploadsPort findScheduledUploadsPort;

    @Override
    public void purgeBlocks(PurgeBlocksCommand command) {
        Set<String> live = findScheduledUploadsPort.findScheduledSince(
                command.getOwnerId(), command.getHashes(), Instant.now().minus(Blocks.UPLOAD_TTL));
        command.getHashes().stream()
                .filter(hash -> !live.contains(hash))
                .forEach(hash -> deleteBlocksPort.deleteUnlessRewritten(
                        Blocks.key(command.getOwnerId(), hash), command.getDecidedAt()));
    }
}

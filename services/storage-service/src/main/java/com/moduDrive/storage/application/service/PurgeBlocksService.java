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

/** 서명한 지 {@link Blocks#UPLOAD_TTL}이 지나지 않은 블록은 곧 커밋될 수 있어 남긴다 */
@UseCase
@RequiredArgsConstructor
class PurgeBlocksService implements PurgeBlocksUseCase {

    private final DeleteBlocksPort deleteBlocksPort;
    private final FindScheduledUploadsPort findScheduledUploadsPort;

    @Override
    public void purgeBlocks(PurgeBlocksCommand command) {
        Set<String> live = findScheduledUploadsPort.findScheduledSince(
                command.getOwnerId().value(), command.getHashes(), Instant.now().minus(Blocks.UPLOAD_TTL));
        command.getHashes().stream()
                .filter(hash -> !live.contains(hash))
                .forEach(hash -> deleteBlocksPort.deleteUnlessRewritten(
                        Blocks.key(command.getOwnerId().value(), hash), command.getDecidedAt()));
    }
}

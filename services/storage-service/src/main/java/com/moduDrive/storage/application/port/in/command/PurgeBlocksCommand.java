package com.moduDrive.storage.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.storage.domain.vo.BlockOwnerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.time.Instant;
import java.util.List;


@Getter
@EqualsAndHashCode(callSuper = false)
public class PurgeBlocksCommand extends SelfValidating<PurgeBlocksCommand> {

    @NotNull
    private final BlockOwnerId ownerId;

    @NotNull
    private final List<String> hashes;

    @NotNull
    private final Instant decidedAt;

    public PurgeBlocksCommand(BlockOwnerId ownerId, List<String> hashes, Instant decidedAt) {
        this.ownerId = ownerId;
        this.hashes = List.copyOf(hashes);
        this.decidedAt = decidedAt;
        this.validateSelf();
    }
}

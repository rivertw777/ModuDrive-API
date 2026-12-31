package com.moduDrive.storage.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.storage.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.List;

@Getter
@EqualsAndHashCode(callSuper = false)
public class PresignBlockUploadsCommand extends SelfValidating<PresignBlockUploadsCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final List<Block> blocks;

    public PresignBlockUploadsCommand(CallerId callerId, List<Block> blocks) {
        this.callerId = callerId;
        this.blocks = List.copyOf(blocks);
        this.validateSelf();
    }

    public record Block(String hash, int size) {}
}

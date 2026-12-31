package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class EmptyTrashCommand extends SelfValidating<EmptyTrashCommand> {

    @NotNull
    private final CallerId callerId;

    public EmptyTrashCommand(CallerId callerId) {
        this.callerId = callerId;
        this.validateSelf();
    }
}

package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class RestoreFileCommand extends SelfValidating<RestoreFileCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final CallerId callerId;

    public RestoreFileCommand(FileId fileId, CallerId callerId) {
        this.fileId = fileId;
        this.callerId = callerId;
        this.validateSelf();
    }
}

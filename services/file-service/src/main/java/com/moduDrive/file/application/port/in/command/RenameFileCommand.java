package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File.FileName;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class RenameFileCommand extends SelfValidating<RenameFileCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FileName name;

    public RenameFileCommand(FileId fileId, CallerId callerId, FileName name) {
        this.fileId = fileId;
        this.callerId = callerId;
        this.name = name;
        this.validateSelf();
    }
}

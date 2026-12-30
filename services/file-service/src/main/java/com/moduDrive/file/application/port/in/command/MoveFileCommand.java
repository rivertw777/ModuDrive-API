package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class MoveFileCommand extends SelfValidating<MoveFileCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FilePath path;

    public MoveFileCommand(FileId fileId, CallerId callerId, FilePath path) {
        this.fileId = fileId;
        this.callerId = callerId;
        this.path = path;
        this.validateSelf();
    }
}

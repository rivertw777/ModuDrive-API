package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileName;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class CreateDirectoryCommand extends SelfValidating<CreateDirectoryCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FileName name;

    @NotNull
    private final FilePath path;

    public CreateDirectoryCommand(CallerId callerId, FileName name, FilePath path) {
        this.callerId = callerId;
        this.name = name;
        this.path = path;
        this.validateSelf();
    }
}

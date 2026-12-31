package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.UploadName;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class CommitDirectoryCommand extends SelfValidating<CommitDirectoryCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FilePath path;

    @NotNull
    private final UploadName name;

    public CommitDirectoryCommand(CallerId callerId, FilePath path, UploadName name) {
        this.callerId = callerId;
        this.path = path;
        this.name = name;
        this.validateSelf();
    }
}

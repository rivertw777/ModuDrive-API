package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class ListSharedDirectoryCommand extends SelfValidating<ListSharedDirectoryCommand> {

    @NotNull
    private final FileId directoryId;

    @NotNull
    private final CallerId callerId;

    public ListSharedDirectoryCommand(FileId directoryId, CallerId callerId) {
        this.directoryId = directoryId;
        this.callerId = callerId;
        this.validateSelf();
    }
}

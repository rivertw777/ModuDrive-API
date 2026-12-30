package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare.FileShareId;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class RevokeFileShareCommand extends SelfValidating<RevokeFileShareCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final FileShareId shareId;

    @NotNull
    private final CallerId callerId;

    public RevokeFileShareCommand(FileId fileId, FileShareId shareId, CallerId callerId) {
        this.fileId = fileId;
        this.shareId = shareId;
        this.callerId = callerId;
        this.validateSelf();
    }
}

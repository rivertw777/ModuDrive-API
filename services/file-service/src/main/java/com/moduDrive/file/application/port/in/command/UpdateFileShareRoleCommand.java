package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare.FileShareId;
import com.moduDrive.file.domain.model.FileShare.FileShareRole;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class UpdateFileShareRoleCommand extends SelfValidating<UpdateFileShareRoleCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final FileShareId shareId;

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FileShareRole role;

    public UpdateFileShareRoleCommand(FileId fileId, FileShareId shareId, CallerId callerId, FileShareRole role) {
        this.fileId = fileId;
        this.shareId = shareId;
        this.callerId = callerId;
        this.role = role;
        this.validateSelf();
    }
}

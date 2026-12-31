package com.moduDrive.storage.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.storage.domain.vo.CallerId;
import com.moduDrive.storage.domain.vo.FileId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class DownloadFileCommand extends SelfValidating<DownloadFileCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final CallerId callerId;

    public DownloadFileCommand(FileId fileId, CallerId callerId) {
        this.fileId = fileId;
        this.callerId = callerId;
        this.validateSelf();
    }
}

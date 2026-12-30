package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class RecordFileAccessCommand extends SelfValidating<RecordFileAccessCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FileId fileId;

    public RecordFileAccessCommand(CallerId callerId, FileId fileId) {
        this.callerId = callerId;
        this.fileId = fileId;
        this.validateSelf();
    }
}

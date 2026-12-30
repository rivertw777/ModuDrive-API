package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.PageLimit;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class GetFileRevisionsCommand extends SelfValidating<GetFileRevisionsCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final PageLimit limit;

    public GetFileRevisionsCommand(FileId fileId, CallerId callerId, PageLimit limit) {
        this.fileId = fileId;
        this.callerId = callerId;
        this.limit = limit;
        this.validateSelf();
    }
}

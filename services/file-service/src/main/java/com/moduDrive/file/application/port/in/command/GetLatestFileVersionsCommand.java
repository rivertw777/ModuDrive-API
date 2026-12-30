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
public class GetLatestFileVersionsCommand extends SelfValidating<GetLatestFileVersionsCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final PageLimit limit;

    @NotNull
    private final CallerId callerId;

    public GetLatestFileVersionsCommand(FileId fileId, PageLimit limit, CallerId callerId) {
        this.fileId = fileId;
        this.limit = limit;
        this.callerId = callerId;
        this.validateSelf();
    }
}

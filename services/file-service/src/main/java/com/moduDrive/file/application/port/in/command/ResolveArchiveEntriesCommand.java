package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.List;

@Getter
@EqualsAndHashCode(callSuper = false)
public class ResolveArchiveEntriesCommand extends SelfValidating<ResolveArchiveEntriesCommand> {

    @NotEmpty(message = "파일은 하나 이상이어야 합니다")
    private final List<FileId> fileIds;

    @NotNull
    private final CallerId callerId;

    public ResolveArchiveEntriesCommand(List<FileId> fileIds, CallerId callerId) {
        this.fileIds = fileIds;
        this.callerId = callerId;
        this.validateSelf();
    }
}

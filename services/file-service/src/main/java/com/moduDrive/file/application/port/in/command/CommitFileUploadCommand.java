package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.FileVersion.FileVersionHashes;
import com.moduDrive.file.domain.model.FileVersion.FileVersionUploadId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.UploadName;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class CommitFileUploadCommand extends SelfValidating<CommitFileUploadCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FilePath path;

    @NotNull
    private final UploadName name;

    @NotNull
    private final FileVersionUploadId uploadId;

    @NotNull
    private final Long fileSize;

    @NotNull
    private final FileVersionHashes blocklist;

    public CommitFileUploadCommand(CallerId callerId, FilePath path, UploadName name, FileVersionUploadId uploadId,
                                   Long fileSize, FileVersionHashes blocklist) {
        this.callerId = callerId;
        this.path = path;
        this.name = name;
        this.uploadId = uploadId;
        this.fileSize = fileSize;
        this.blocklist = blocklist;
        this.validateSelf();
    }
}

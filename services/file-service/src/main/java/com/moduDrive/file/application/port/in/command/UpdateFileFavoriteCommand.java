package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class UpdateFileFavoriteCommand extends SelfValidating<UpdateFileFavoriteCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final CallerId callerId;

    private final boolean favorite;

    public UpdateFileFavoriteCommand(FileId fileId, CallerId callerId, boolean favorite) {
        this.fileId = fileId;
        this.callerId = callerId;
        this.favorite = favorite;
        this.validateSelf();
    }
}

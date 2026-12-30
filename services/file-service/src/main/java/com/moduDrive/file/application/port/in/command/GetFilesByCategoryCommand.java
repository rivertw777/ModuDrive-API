package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.FileCategory;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class GetFilesByCategoryCommand extends SelfValidating<GetFilesByCategoryCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FileCategory category;

    public GetFilesByCategoryCommand(CallerId callerId, FileCategory category) {
        this.callerId = callerId;
        this.category = category;
        this.validateSelf();
    }
}

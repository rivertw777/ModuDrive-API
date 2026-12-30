package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.RecentFileLimit;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class ListRecentFilesCommand extends SelfValidating<ListRecentFilesCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final RecentFileLimit limit;

    public ListRecentFilesCommand(CallerId callerId, RecentFileLimit limit) {
        this.callerId = callerId;
        this.limit = limit;
        this.validateSelf();
    }
}

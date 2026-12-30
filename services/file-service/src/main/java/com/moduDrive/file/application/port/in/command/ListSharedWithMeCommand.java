package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.PageLimit;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class ListSharedWithMeCommand extends SelfValidating<ListSharedWithMeCommand> {

    @NotNull
    private final CallerId callerId;

    /** 첫 페이지면 null이다 */
    private final String cursor;

    @NotNull
    private final PageLimit limit;

    public ListSharedWithMeCommand(CallerId callerId, String cursor, PageLimit limit) {
        this.callerId = callerId;
        this.cursor = cursor;
        this.limit = limit;
        this.validateSelf();
    }
}

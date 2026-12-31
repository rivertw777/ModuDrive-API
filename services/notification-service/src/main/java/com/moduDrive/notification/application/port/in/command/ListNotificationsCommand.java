package com.moduDrive.notification.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.notification.domain.vo.CallerId;
import com.moduDrive.notification.domain.vo.PageNumber;
import com.moduDrive.notification.domain.vo.PageSize;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class ListNotificationsCommand extends SelfValidating<ListNotificationsCommand> {

    @NotNull
    private final CallerId callerId;

    private final boolean unreadOnly;

    @NotNull
    private final PageNumber page;

    @NotNull
    private final PageSize size;

    public ListNotificationsCommand(CallerId callerId, boolean unreadOnly, PageNumber page, PageSize size) {
        this.callerId = callerId;
        this.unreadOnly = unreadOnly;
        this.page = page;
        this.size = size;
        this.validateSelf();
    }
}

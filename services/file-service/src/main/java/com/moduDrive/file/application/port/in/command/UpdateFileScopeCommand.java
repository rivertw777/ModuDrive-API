package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.model.ShareScope;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class UpdateFileScopeCommand extends SelfValidating<UpdateFileScopeCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final ShareScope scope;

    /** 링크를 끄는 요청이면 null이다 */
    private final Role role;

    public UpdateFileScopeCommand(FileId fileId, CallerId callerId, ShareScope scope, Role role) {
        this.fileId = fileId;
        this.callerId = callerId;
        this.scope = scope;
        this.role = role;
        this.validateSelf();
    }
}

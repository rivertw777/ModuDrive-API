package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.vo.MemberId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class CreateNamespaceCommand extends SelfValidating<CreateNamespaceCommand> {

    @NotNull
    private final MemberId memberId;

    public CreateNamespaceCommand(MemberId memberId) {
        this.memberId = memberId;
        this.validateSelf();
    }
}

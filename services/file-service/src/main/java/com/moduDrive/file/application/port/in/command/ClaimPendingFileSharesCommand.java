package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeEmail;
import com.moduDrive.file.domain.vo.MemberId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class ClaimPendingFileSharesCommand extends SelfValidating<ClaimPendingFileSharesCommand> {

    @NotNull
    private final MemberId memberId;

    @NotNull
    private final FileShareGranteeEmail granteeEmail;

    public ClaimPendingFileSharesCommand(MemberId memberId, FileShareGranteeEmail granteeEmail) {
        this.memberId = memberId;
        this.granteeEmail = granteeEmail;
        this.validateSelf();
    }
}

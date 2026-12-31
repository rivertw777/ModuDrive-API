package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileShare.FileShareGranteeEmail;
import com.moduDrive.file.domain.model.FileShare.FileShareRole;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;


@Getter
@EqualsAndHashCode(callSuper = false)
public class ShareFileCommand extends SelfValidating<ShareFileCommand> {

    @NotNull
    private final FileId fileId;

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FileShareGranteeEmail email;

    @NotNull
    private final FileShareRole role;

    /** 초대 메시지를 쓰지 않았으면 null이다 */
    private final String message;

    public ShareFileCommand(FileId fileId, CallerId callerId, FileShareGranteeEmail email, FileShareRole role,
                            String message) {
        this.fileId = fileId;
        this.callerId = callerId;
        this.email = email;
        this.role = role;
        this.message = message;
        this.validateSelf();
    }
}

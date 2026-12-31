package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.vo.PublicFileId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode(callSuper = false)
public class ListPublicDirectoryCommand extends SelfValidating<ListPublicDirectoryCommand> {

    @NotNull
    private final PublicFileId fileId;

    /** 공개 범위가 링크면 null이다 */
    private final String key;

    public ListPublicDirectoryCommand(PublicFileId fileId, String key) {
        this.fileId = fileId;
        this.key = key;
        this.validateSelf();
    }
}

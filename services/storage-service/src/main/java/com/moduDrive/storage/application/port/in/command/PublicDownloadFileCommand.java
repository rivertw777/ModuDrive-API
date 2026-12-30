package com.moduDrive.storage.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.storage.domain.vo.PublicFileId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode(callSuper = false)
public class PublicDownloadFileCommand extends SelfValidating<PublicDownloadFileCommand> {

    @NotNull
    private final PublicFileId fileId;

    /** 공개 범위가 링크면 null이다 */
    private final String key;

    public PublicDownloadFileCommand(PublicFileId fileId, String key) {
        this.fileId = fileId;
        this.key = key;
        this.validateSelf();
    }
}

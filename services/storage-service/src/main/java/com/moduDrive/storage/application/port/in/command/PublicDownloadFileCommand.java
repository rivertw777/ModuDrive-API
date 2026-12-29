package com.moduDrive.storage.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import jakarta.validation.constraints.NotBlank;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/** 잘못된 형식도 틀린 값과 같이 404가 되도록 String으로 받는다 */
@Getter
@EqualsAndHashCode(callSuper = false)
public class PublicDownloadFileCommand extends SelfValidating<PublicDownloadFileCommand> {

    @NotBlank
    private final String fileId;

    private final String key;

    public PublicDownloadFileCommand(String fileId, String key) {
        this.fileId = fileId;
        this.key = key;
        this.validateSelf();
    }
}

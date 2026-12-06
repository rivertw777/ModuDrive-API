package com.moduDrive.storage.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import jakarta.validation.constraints.NotBlank;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/** Raw Strings, so a malformed value 404s like a wrong one. */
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

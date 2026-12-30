package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.vo.PageLimit;
import com.moduDrive.file.domain.vo.PublicFileId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode(callSuper = false)
public class GetPublicFileRevisionsCommand extends SelfValidating<GetPublicFileRevisionsCommand> {

    @NotNull
    private final PublicFileId fileId;

    /** 공개 범위가 링크면 null이다 */
    private final String key;

    @NotNull
    private final PageLimit limit;

    public GetPublicFileRevisionsCommand(PublicFileId fileId, String key, PageLimit limit) {
        this.fileId = fileId;
        this.key = key;
        this.limit = limit;
        this.validateSelf();
    }
}

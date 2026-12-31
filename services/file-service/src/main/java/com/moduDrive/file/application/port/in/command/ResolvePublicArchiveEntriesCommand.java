package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.vo.PublicFileId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.List;

@Getter
@EqualsAndHashCode(callSuper = false)
public class ResolvePublicArchiveEntriesCommand extends SelfValidating<ResolvePublicArchiveEntriesCommand> {

    @NotNull
    private final List<PublicFileId> fileIds;

    /** 공개 범위가 링크면 null이다 */
    private final String key;

    public ResolvePublicArchiveEntriesCommand(List<PublicFileId> fileIds, String key) {
        this.fileIds = fileIds;
        this.key = key;
        this.validateSelf();
    }
}

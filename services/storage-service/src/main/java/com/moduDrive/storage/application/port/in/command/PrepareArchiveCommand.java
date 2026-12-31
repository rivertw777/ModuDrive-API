package com.moduDrive.storage.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.storage.domain.vo.CallerId;
import com.moduDrive.storage.domain.vo.FileId;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.List;

@Getter
@EqualsAndHashCode(callSuper = false)
public class PrepareArchiveCommand extends SelfValidating<PrepareArchiveCommand> {

    /** 공개 링크의 익명 요청이면 null이다 */
    private final CallerId callerId;

    /** 공개 범위가 링크면 null이다 */
    private final String key;

    @NotEmpty(message = "파일은 하나 이상이어야 합니다")
    @Size(max = 1000, message = "파일은 1000개까지 받을 수 있습니다")
    private final List<FileId> fileIds;

    public PrepareArchiveCommand(CallerId callerId, String key, List<FileId> fileIds) {
        this.callerId = callerId;
        this.key = key;
        this.fileIds = fileIds;
        this.validateSelf();
    }
}

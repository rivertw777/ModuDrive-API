package com.moduDrive.storage.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

/** {@code userId}가 null이면 공개 링크의 익명 요청이다 */
@Getter
@EqualsAndHashCode(callSuper = false)
public class PrepareArchiveCommand extends SelfValidating<PrepareArchiveCommand> {

    private final UUID userId;

    private final String key;

    @NotEmpty
    @Size(max = 1000)
    private final List<UUID> fileIds;

    public PrepareArchiveCommand(UUID userId, String key, List<UUID> fileIds) {
        this.userId = userId;
        this.key = key;
        this.fileIds = fileIds;
        this.validateSelf();
    }
}

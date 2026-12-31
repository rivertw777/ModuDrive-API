package com.moduDrive.file.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.vo.CallerId;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Getter
@EqualsAndHashCode(callSuper = false)
public class UploadBatchCommand extends SelfValidating<UploadBatchCommand> {

    @NotNull
    private final CallerId callerId;

    @NotNull
    private final FilePath targetPath;

    @NotNull
    private final List<Item> items;

    @NotNull
    private final Resolutions resolutions;

    public UploadBatchCommand(CallerId callerId, FilePath targetPath, List<Item> items,
                              Resolutions resolutions) {
        this.callerId = callerId;
        this.targetPath = targetPath;
        this.items = List.copyOf(items);
        this.resolutions = resolutions;
        this.validateSelf();
    }

    public record Item(String relativePath, boolean directory, Long size) {
        public Item {
            relativePath = File.nfc(relativePath);
        }
    }

    /** 이름이 겹치는 항목마다 사용자가 고른 처리 방법이다 */
    public record Resolutions(Map<String, ConflictResolution> value) {
        public Resolutions {
            value = value == null ? Map.of() : value.entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(e -> File.nfc(e.getKey()), Map.Entry::getValue));
        }
    }

    public enum ConflictResolution {
        REPLACE, KEEP_BOTH, SKIP
    }
}

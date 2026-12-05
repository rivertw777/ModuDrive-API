package com.moduDrive.file.application.port.in.command;

import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FilePath;
import lombok.Getter;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Checks a whole upload selection for name conflicts. Creates nothing. */
@Getter
public class UploadBatchCommand {

    private final UUID userId;

    private final FilePath targetPath;
    private final List<Item> items;

    private final Map<String, ConflictResolution> resolutions;

    public UploadBatchCommand(UUID userId, FilePath targetPath, List<Item> items,
                              Map<String, ConflictResolution> resolutions) {
        this.userId = userId;
        this.targetPath = targetPath;
        this.items = List.copyOf(items);
        this.resolutions = resolutions == null ? Map.of() : resolutions.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(e -> File.nfc(e.getKey()), Map.Entry::getValue));
    }

    public record Item(String relativePath, boolean directory, Long size) {
        public Item {
            relativePath = File.nfc(relativePath);
        }
    }

    public enum ConflictResolution {
        REPLACE, KEEP_BOTH, SKIP
    }
}

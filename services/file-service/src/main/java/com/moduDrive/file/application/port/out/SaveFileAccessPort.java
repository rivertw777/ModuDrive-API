package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.FileAccess;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface SaveFileAccessPort {

    void recordAccess(FileAccess fileAccess);

    void recordAccesses(UUID userId, List<UUID> fileIds, LocalDateTime accessedAt);
}

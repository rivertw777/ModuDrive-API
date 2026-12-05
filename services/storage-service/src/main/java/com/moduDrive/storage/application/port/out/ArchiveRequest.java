package com.moduDrive.storage.application.port.out;

import java.util.List;
import java.util.UUID;

/** {@code userId} null for an anonymous request through a public link. */
public record ArchiveRequest(UUID userId, String key, List<UUID> fileIds) {

    public boolean isPublic() {
        return userId == null;
    }

    public String quotaScope(UUID fileId) {
        return isPublic() ? "public:" + fileId : userId.toString();
    }
}

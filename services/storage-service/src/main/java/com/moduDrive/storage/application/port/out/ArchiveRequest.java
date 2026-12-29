package com.moduDrive.storage.application.port.out;

import java.util.List;
import java.util.UUID;

/** {@code userId}가 null이면 공개 링크의 익명 요청이다 */
public record ArchiveRequest(UUID userId, String key, List<UUID> fileIds) {

    public boolean isPublic() {
        return userId == null;
    }

    public String quotaScope(UUID fileId) {
        return isPublic() ? "public:" + fileId : userId.toString();
    }
}

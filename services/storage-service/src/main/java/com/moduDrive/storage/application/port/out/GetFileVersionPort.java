package com.moduDrive.storage.application.port.out;

import java.util.List;
import java.util.UUID;

public interface GetFileVersionPort {

    /** Also records the access in "recent": every caller is an inline preview. */
    VersionLocation getLatestVersion(UUID fileId, UUID userId);

    VersionLocation getPublicVersion(String fileId, String key);

    /** {@code fileSize} is 0 when file-service didn't say. */
    record VersionLocation(String versionKey, List<String> blockKeys, long fileSize) {}
}

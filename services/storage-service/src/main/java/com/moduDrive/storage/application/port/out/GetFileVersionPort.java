package com.moduDrive.storage.application.port.out;

import java.util.List;
import java.util.UUID;

public interface GetFileVersionPort {

    /** 최근 문서함에도 기록하므로 미리보기에만 쓴다 */
    VersionLocation getLatestVersion(UUID fileId, UUID userId);

    VersionLocation getPublicVersion(String fileId, String key);

    /** file-service가 크기를 주지 않으면 {@code fileSize}가 0이다 */
    record VersionLocation(String versionKey, List<String> blockKeys, long fileSize) {}
}

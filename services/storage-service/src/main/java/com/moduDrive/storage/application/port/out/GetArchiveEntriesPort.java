package com.moduDrive.storage.application.port.out;

import java.util.List;
import java.util.UUID;

public interface GetArchiveEntriesPort {

    List<ArchiveEntry> getArchiveEntries(ArchiveRequest request);

    /** 폴더는 {@code path}가 {@code /}로 끝나고 블록이 없다 */
    record ArchiveEntry(String path, UUID fileId, String versionKey, List<String> blockKeys, long fileSize) {

        public boolean isDirectory() {
            return blockKeys == null;
        }
    }
}

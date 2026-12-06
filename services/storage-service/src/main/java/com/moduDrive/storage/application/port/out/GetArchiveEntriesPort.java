package com.moduDrive.storage.application.port.out;

import java.util.List;
import java.util.UUID;

public interface GetArchiveEntriesPort {

    List<ArchiveEntry> getArchiveEntries(ArchiveRequest request);

    /** A directory's {@code path} ends in {@code /} and has no blocks. */
    record ArchiveEntry(String path, UUID fileId, String versionKey, List<String> blockKeys, long fileSize) {

        public boolean isDirectory() {
            return blockKeys == null;
        }
    }
}

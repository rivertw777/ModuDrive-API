package com.moduDrive.storage.application.port.out;

import java.util.Collection;
import java.util.UUID;

public interface RecordUploadedBlockPort {

    /** Call before signing the URLs: an unscheduled upload would stay in S3 forever. */
    void scheduleSweep(UUID ownerId, Collection<String> hashes);

    /** All or none. Uncommitted blocks count toward no drive quota, so this caps them. */
    boolean tryCountUploads(UUID ownerId, int count, int limit);
}

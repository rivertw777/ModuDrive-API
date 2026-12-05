package com.moduDrive.storage.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ClaimStaleUploadsPort {

    /** Concurrent claims never return the same block. */
    List<UploadedBlock> claimStale(Instant cutoff, int limit);

    /** A block uploaded again since keeps its later time. */
    void release(List<UploadedBlock> blocks, Instant uploadedAt);

    record UploadedBlock(UUID ownerId, String hash) {}
}

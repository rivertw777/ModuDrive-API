package com.moduDrive.storage.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ClaimStaleUploadsPort {

    /** 동시에 호출해도 같은 블록을 반환하지 않는다 */
    List<UploadedBlock> claimStale(Instant cutoff, int limit);

    /** 그사이 다시 올라온 블록은 더 늦은 시각을 유지한다 */
    void release(List<UploadedBlock> blocks, Instant uploadedAt);

    record UploadedBlock(UUID ownerId, String hash) {}
}

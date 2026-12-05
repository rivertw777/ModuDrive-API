package com.moduDrive.storage.application.port.out;

import java.time.Instant;

public interface DeleteBlocksPort {

    /** Keeps a block written after {@code decidedAt}: it belongs to a newer upload. */
    void deleteUnlessRewritten(String key, Instant decidedAt);
}

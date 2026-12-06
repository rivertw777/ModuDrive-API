package com.moduDrive.common.event.file;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** storage-service deletes each block only if last written at or before {@code decidedAt};
 * a later write belongs to a new upload. */
public record BlocksPurgeRequested(UUID ownerId, List<String> hashes, Instant decidedAt) {
}

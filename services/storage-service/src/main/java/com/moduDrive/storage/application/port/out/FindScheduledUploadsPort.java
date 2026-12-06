package com.moduDrive.storage.application.port.out;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public interface FindScheduledUploadsPort {

    Set<String> findScheduledSince(UUID ownerId, Collection<String> hashes, Instant since);
}

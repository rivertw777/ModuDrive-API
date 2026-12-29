package com.moduDrive.common.event.file;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** {@code decidedAt} 이후에 다시 쓰인 블록은 새 업로드의 것이므로 지우면 안 된다 */
public record BlocksPurgeRequested(UUID ownerId, List<String> hashes, Instant decidedAt) {
}

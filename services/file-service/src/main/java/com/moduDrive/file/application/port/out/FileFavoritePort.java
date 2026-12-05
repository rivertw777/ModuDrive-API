package com.moduDrive.file.application.port.out;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface FileFavoritePort {

    void favorite(UUID userId, UUID fileId);

    void unfavorite(UUID userId, UUID fileId);

    boolean isFavorite(UUID userId, UUID fileId);

    Set<UUID> favoriteFileIds(UUID userId);

    Set<UUID> favoriteFileIdsAmong(UUID userId, Collection<UUID> fileIds);

    List<FavoriteEntry> favoritesByRecency(UUID userId);

    record FavoriteEntry(UUID fileId, LocalDateTime favoritedAt) {}
}

package com.moduDrive.file.application.port.out;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

import com.moduDrive.file.application.port.in.usecase.CursorPage;

public interface FileFavoritePort {

    void favorite(UUID userId, UUID fileId);

    void unfavorite(UUID userId, UUID fileId);

    boolean isFavorite(UUID userId, UUID fileId);

    Set<UUID> favoriteFileIdsAmong(UUID userId, Collection<UUID> fileIds);

    /** Most recently starred first, without files in the trash. */
    CursorPage<FavoriteEntry> findFavoritesPage(UUID userId, String cursor, int limit);

    record FavoriteEntry(UUID fileId, LocalDateTime favoritedAt) {}
}

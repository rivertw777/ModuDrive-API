package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.MemberId;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

import com.moduDrive.file.application.port.in.usecase.CursorPage;

public interface FileFavoritePort {

    void favorite(MemberId userId, FileId fileId);

    void unfavorite(MemberId userId, FileId fileId);

    boolean isFavorite(MemberId userId, FileId fileId);

    Set<UUID> favoriteFileIdsAmong(UUID userId, Collection<UUID> fileIds);

    /** 휴지통에 있는 파일은 빠진다 */
    CursorPage<FavoriteEntry> findFavoritesPage(UUID userId, String cursor, int limit);

    record FavoriteEntry(UUID fileId, LocalDateTime favoritedAt) {}
}

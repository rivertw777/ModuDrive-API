package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.annotation.PersistenceAdapter;
import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

@PersistenceAdapter
@RequiredArgsConstructor
class FileFavoritePersistenceAdapter implements FileFavoritePort {

    private final SpringDataFileFavoriteRepository fileFavoriteRepository;

    @Transactional
    @Override
    public void favorite(UUID userId, UUID fileId) {
        if (fileFavoriteRepository.existsByUserIdAndFileId(userId, fileId)) {
            return;
        }
        try {
            fileFavoriteRepository.save(new FileFavoriteJpaEntity(userId, fileId));
        } catch (DataIntegrityViolationException ignored) {
            // Already starred by a concurrent request.
        }
    }

    @Transactional
    @Override
    public void unfavorite(UUID userId, UUID fileId) {
        fileFavoriteRepository.deleteByUserIdAndFileId(userId, fileId);
    }

    @Override
    public boolean isFavorite(UUID userId, UUID fileId) {
        return fileFavoriteRepository.existsByUserIdAndFileId(userId, fileId);
    }

    @Override
    public Set<UUID> favoriteFileIdsAmong(UUID userId, Collection<UUID> fileIds) {
        if (fileIds.isEmpty()) {
            return Set.of();
        }
        return fileFavoriteRepository.findFileIdsAmong(userId, fileIds.toArray(UUID[]::new));
    }

    @Override
    public CursorPage<FavoriteEntry> findFavoritesPage(UUID userId, String cursor, int limit) {
        RecencyCursor after = RecencyCursor.decode(cursor);
        return RecencyCursor.page(
                fileFavoriteRepository.findPageByUserId(userId, after.createdAt(), after.id(), limit + 1),
                limit, star -> new RecencyCursor(star.getCreatedAt(), star.getId()),
                star -> new FavoriteEntry(star.getFileId(), star.getCreatedAt()));
    }
}

package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.annotation.PersistenceAdapter;
import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.MemberId;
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
    public void favorite(MemberId userId, FileId fileId) {
        if (fileFavoriteRepository.existsByUserIdAndFileId(userId.value(), fileId.value())) {
            return;
        }
        try {
            fileFavoriteRepository.save(new FileFavoriteJpaEntity(userId.value(), fileId.value()));
        } catch (DataIntegrityViolationException ignored) {
            // 동시 요청이 이미 즐겨찾기에 넣었다
        }
    }

    @Transactional
    @Override
    public void unfavorite(MemberId userId, FileId fileId) {
        fileFavoriteRepository.deleteByUserIdAndFileId(userId.value(), fileId.value());
    }

    @Override
    public boolean isFavorite(MemberId userId, FileId fileId) {
        return fileFavoriteRepository.existsByUserIdAndFileId(userId.value(), fileId.value());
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

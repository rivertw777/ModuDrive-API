package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.infrastructure.jpa.config.AuditingConfig;
import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.application.port.out.FileFavoritePort.FavoriteEntry;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.vo.MemberId;
import com.moduDrive.file.exception.FileExceptionCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
// @DataJpaTest는 AuditingConfig를 불러오지 않아 직접 넣어야 createdAt이 채워진다
@Import({FileFavoritePersistenceAdapter.class, AuditingConfig.class})
class FileFavoritePersistenceAdapterTest {

    @Autowired
    private FileFavoritePersistenceAdapter fileFavoritePersistenceAdapter;

    @Autowired
    private SpringDataFileRepository fileRepository;

    private final UUID userId = UUID.randomUUID();

    @Nested
    @DisplayName("즐겨찾기를 추가/삭제할 때")
    class WhenTogglingFavorites {

        @Test
        @DisplayName("favorite는 멱등이고, unfavorite하면 사라진다")
        void favoriteIsIdempotentAndUnfavoriteClears() {
            UUID fileId = UUID.randomUUID();

            fileFavoritePersistenceAdapter.favorite(new MemberId(userId), new FileId(fileId));
            fileFavoritePersistenceAdapter.favorite(new MemberId(userId), new FileId(fileId));
            assertThat(fileFavoritePersistenceAdapter.isFavorite(new MemberId(userId), new FileId(fileId))).isTrue();

            fileFavoritePersistenceAdapter.unfavorite(new MemberId(userId), new FileId(fileId));
            assertThat(fileFavoritePersistenceAdapter.isFavorite(new MemberId(userId), new FileId(fileId))).isFalse();
        }
    }

    @Nested
    @DisplayName("즐겨찾기 목록을 조회할 때")
    class WhenListingFavorites {

        private UUID starred(FileStatus status) {
            UUID fileId = fileRepository.save(new FileJpaEntity(
                    UUID.randomUUID(), UUID.randomUUID() + ".txt", "/", UUID.randomUUID(), status, false)).getId();
            fileFavoritePersistenceAdapter.favorite(new MemberId(userId), new FileId(fileId));
            return fileId;
        }

        @Test
        @DisplayName("최근 즐겨찾기한 순으로 끊어 읽고, 휴지통 파일은 빼고, 마지막 페이지엔 커서가 없다")
        void pagesMostRecentFirst() {
            UUID first = starred(FileStatus.UPLOADED);
            UUID second = starred(FileStatus.UPLOADED);
            starred(FileStatus.TRASHED);
            UUID third = starred(FileStatus.UPLOADED);

            CursorPage<FavoriteEntry> page = fileFavoritePersistenceAdapter.findFavoritesPage(userId, null, 2);
            CursorPage<FavoriteEntry> last = fileFavoritePersistenceAdapter.findFavoritesPage(userId, page.nextCursor(), 2);

            assertThat(page.content()).extracting(FavoriteEntry::fileId).containsExactly(third, second);
            assertThat(page.content()).allMatch(entry -> entry.favoritedAt() != null);
            assertThat(last.content()).extracting(FavoriteEntry::fileId).containsExactly(first);
            assertThat(last.nextCursor()).isNull();
        }

        @Test
        @DisplayName("변조된 커서는 거부한다")
        void rejectsATamperedCursor() {
            assertThatThrownBy(() -> fileFavoritePersistenceAdapter.findFavoritesPage(userId, "not-a-cursor", 2))
                    .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getExceptionCase()).isEqualTo(FileExceptionCase.INVALID_CURSOR));
        }

        @Test
        @DisplayName("주어진 파일 중 별표한 것만 돌려준다")
        void findsStarsAmongTheGivenFiles() {
            UUID starredHere = starred(FileStatus.UPLOADED);
            starred(FileStatus.UPLOADED);

            assertThat(fileFavoritePersistenceAdapter.favoriteFileIdsAmong(userId, List.of(starredHere, UUID.randomUUID())))
                    .containsExactly(starredHere);
            assertThat(fileFavoritePersistenceAdapter.favoriteFileIdsAmong(userId, List.of())).isEmpty();
        }
    }
}

package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File.FileOwnerId;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.MemberId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class FavoriteEnricherTest {

    @Mock private FileFavoritePort fileFavoritePort;
    @InjectMocks private FavoriteEnricher favoriteEnricher;

    private final UUID callerId = UUID.randomUUID();

    private static File file() {
        return File.withId(new FileId(UUID.randomUUID()), new NamespaceId(UUID.randomUUID()),
                "report.pdf", "/", new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.UPLOADED, false);
    }

    @Test
    void marksOnlyFilesTheCallerStarred() {
        File starred = file();
        File plain = file();
        given(fileFavoritePort.favoriteFileIdsAmong(callerId, List.of(starred.getId(), plain.getId())))
                .willReturn(Set.of(starred.getId()));

        favoriteEnricher.withFavorites(new CallerId(callerId), List.of(starred, plain));

        assertThat(starred.isFavorite()).isTrue();
        assertThat(plain.isFavorite()).isFalse();
    }

    @Test
    void marksSingleFileForTheCaller() {
        File starred = file();
        given(fileFavoritePort.isFavorite(new MemberId(callerId), new FileId(starred.getId()))).willReturn(true);

        assertThat(favoriteEnricher.withFavorite(new CallerId(callerId), starred).isFavorite()).isTrue();
    }

    @Test
    void skipsTheLookupWhenThereAreNoFiles() {
        assertThat(favoriteEnricher.withFavorites(new CallerId(callerId), List.of())).isEmpty();

        then(fileFavoritePort).shouldHaveNoInteractions();
    }
}

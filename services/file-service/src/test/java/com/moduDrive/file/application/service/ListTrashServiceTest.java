package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.ListTrashCommand;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.*;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.exception.FileExceptionCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ListTrashServiceTest {

    @Mock private FindNamespacePort findNamespacePort;
    @Mock private FindFilePort findFilePort;
    @Mock private FavoriteEnricher favoriteEnricher;
    private ListTrashService listTrashService;

    @BeforeEach
    void setUp() {
        listTrashService = new ListTrashService(findNamespacePort, findFilePort, new TrashRoots(findFilePort), favoriteEnricher);
    }

    @BeforeEach
    void passThroughFavoriteEnricher() {
        lenient().when(favoriteEnricher.withFavorites(any(), any())).thenAnswer(inv -> inv.getArgument(1));
    }

    private static final long TEST_QUOTA_BYTES = 21474836480L;

    private final UUID userId = UUID.randomUUID();
    private final ListTrashCommand command = new ListTrashCommand(new CallerId(userId));
    private final Namespace namespace = Namespace.withId(
            new NamespaceId(UUID.randomUUID()), new NamespaceUserId(userId), "/1", TEST_QUOTA_BYTES, 0L);

    @Nested
    @DisplayName("네임스페이스가 존재할 때")
    class WhenNamespaceExists {

        @Test
        void returnsDeletedFileList() {
            File file = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                    "report.pdf", "/1/docs",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.TRASHED, false);

            given(findNamespacePort.findByUserId(any())).willReturn(Optional.of(namespace));
            given(findFilePort.findTrashedNotPurged(any())).willReturn(List.of(file));

            List<File> result = listTrashService.listTrash(command);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getStatus()).isEqualTo(FileStatus.TRASHED);
        }

        @Test
        void hidesDescendantsOfADeletedDirectory() {
            // 폴더와 함께 버려진 하위 파일은 휴지통 최상위에 나오지 않아야 한다
            File directory = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                    "폴더", "/1",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.TRASHED, true);
            File nestedFile = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                    "b.txt", "/1/폴더",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.TRASHED, false);

            given(findNamespacePort.findByUserId(any())).willReturn(Optional.of(namespace));
            given(findFilePort.findTrashedNotPurged(any())).willReturn(List.of(directory, nestedFile));

            List<File> result = listTrashService.listTrash(command);

            assertThat(result).containsExactly(directory);
        }
    }

    @Nested
    @DisplayName("네임스페이스가 없을 때")
    class WhenNamespaceNotFound {

        @Test
        void throwsNamespaceNotFound() {
            given(findNamespacePort.findByUserId(any())).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> listTrashService.listTrash(command));

            assertThat(thrown).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getExceptionCase())
                    .isEqualTo(FileExceptionCase.NAMESPACE_NOT_FOUND);
        }
    }
}

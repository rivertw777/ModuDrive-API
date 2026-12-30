package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

@ExtendWith(MockitoExtension.class)
class PurgeExpiredTrashServiceTest {

    @Mock private FindFilePort findFilePort;
    @Mock private FilePurger filePurger;
    private PurgeExpiredTrashService purgeExpiredTrashService;

    @BeforeEach
    void setUp() {
        purgeExpiredTrashService = new PurgeExpiredTrashService(findFilePort, new TrashRoots(findFilePort), filePurger);
    }

    @Nested
    @DisplayName("30일 넘게 휴지통에 있는 파일이 여러 네임스페이스에 걸쳐 있을 때")
    class WhenExpiredFilesSpanNamespaces {

        @Test
        void purgesOnlyTheRootsPerNamespace() {
            UUID namespaceA = UUID.randomUUID();
            UUID namespaceB = UUID.randomUUID();

            File fileInA = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespaceA),
                    "old.pdf", "/1",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.TRASHED, false);
            File directoryInA = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespaceA),
                    "폴더", "/1",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.TRASHED, true);
            File nestedFileInA = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespaceA),
                    "b.txt", "/1/폴더",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.TRASHED, false);
            File fileInB = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespaceB),
                    "stale.png", "/2",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.TRASHED, false);

            given(findFilePort.findExpiredTrash(any(LocalDateTime.class)))
                    .willReturn(List.of(fileInA, directoryInA, nestedFileInA, fileInB));

            purgeExpiredTrashService.purgeExpiredTrash();

            // 자동 정리에는 호출자가 없다
            then(filePurger).should().purgeRoot(fileInA, null);
            then(filePurger).should().purgeRoot(directoryInA, null);
            then(filePurger).should().purgeRoot(fileInB, null);
            then(filePurger).should(Mockito.never()).purgeRoot(eq(nestedFileInA), any());
        }
    }

    @Nested
    @DisplayName("한 네임스페이스의 루트 purge가 실패할 때")
    class WhenOneRootFailsToPurge {

        @Test
        void stillPurgesRootsInOtherNamespaces() {
            UUID namespaceA = UUID.randomUUID();
            UUID namespaceB = UUID.randomUUID();
            File failing = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespaceA),
                    "broken.pdf", "/1",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.TRASHED, false);
            File ok = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespaceB),
                    "fine.pdf", "/2",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.TRASHED, false);

            given(findFilePort.findExpiredTrash(any(LocalDateTime.class)))
                    .willReturn(List.of(failing, ok));
            willThrow(new RuntimeException("storage-service unreachable")).given(filePurger).purgeRoot(failing, null);

            purgeExpiredTrashService.purgeExpiredTrash();

            then(filePurger).should().purgeRoot(ok, null);
        }
    }

    @Nested
    @DisplayName("30일 넘게 휴지통에 있는 파일이 없을 때")
    class WhenNothingExpired {

        @Test
        void doesNothing() {
            given(findFilePort.findExpiredTrash(any(LocalDateTime.class)))
                    .willReturn(List.of());

            purgeExpiredTrashService.purgeExpiredTrash();

            then(filePurger).shouldHaveNoInteractions();
        }
    }
}

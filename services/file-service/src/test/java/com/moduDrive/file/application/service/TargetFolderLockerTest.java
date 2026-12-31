package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileName;
import com.moduDrive.file.domain.model.File.FileOwnerId;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.exception.FileExceptionCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;

@ExtendWith(MockitoExtension.class)
class TargetFolderLockerTest {

    @Mock private FindFilePort findFilePort;
    @InjectMocks private TargetFolderLocker targetFolderLocker;

    private final NamespaceId namespaceId = new NamespaceId(UUID.randomUUID());

    @Nested
    @DisplayName("대상이 살아 있는 폴더일 때")
    class WhenTargetIsActive {

        @Test
        void locksFromTheTopDown() {
            given(findFilePort.shareLockActiveByNamespaceIdAndPathAndName(namespaceId, "/", "a"))
                    .willReturn(Optional.of(item("a", "/", true)));
            given(findFilePort.shareLockActiveByNamespaceIdAndPathAndName(namespaceId, "/a", "b"))
                    .willReturn(Optional.of(item("b", "/a", true)));

            targetFolderLocker.lock(namespaceId, new FilePath("/a/b"));

            InOrder order = inOrder(findFilePort);
            then(findFilePort).should(order).shareLockActiveByNamespaceIdAndPathAndName(namespaceId, "/", "a");
            then(findFilePort).should(order).shareLockActiveByNamespaceIdAndPathAndName(namespaceId, "/a", "b");
        }

        @Test
        void allowsTheRoot() {
            targetFolderLocker.lock(namespaceId, new FilePath("/"));

            then(findFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("대상이 살아 있는 폴더가 아닐 때")
    class WhenTargetIsNotAnActiveFolder {

        @Test
        void rejectsAMissingFolder() {
            given(findFilePort.shareLockActiveByNamespaceIdAndPathAndName(namespaceId, "/", "a"))
                    .willReturn(Optional.empty());

            assertDirectoryNotFound("/a/b");
        }

        @Test
        void rejectsAFile() {
            given(findFilePort.shareLockActiveByNamespaceIdAndPathAndName(namespaceId, "/", "a"))
                    .willReturn(Optional.of(item("a", "/", false)));

            assertDirectoryNotFound("/a");
        }

        @ParameterizedTest
        @ValueSource(strings = {"a", "/a/", "//a", "/a//b"})
        void rejectsAMalformedPath(String path) {
            assertDirectoryNotFound(path);

            then(findFilePort).shouldHaveNoInteractions();
        }
    }

    private void assertDirectoryNotFound(String path) {
        Throwable thrown = catchThrowable(() -> targetFolderLocker.lock(namespaceId, new FilePath(path)));

        assertThat(thrown).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getExceptionCase())
                .isEqualTo(FileExceptionCase.DIRECTORY_NOT_FOUND);
    }

    private File item(String name, String path, boolean directory) {
        FileOwnerId owner = new FileOwnerId(UUID.randomUUID());
        return directory
                ? File.createDirectory(namespaceId, new FileName(name), new FilePath(path), owner)
                : File.create(namespaceId, new FileName(name), new FilePath(path), owner, false);
    }
}

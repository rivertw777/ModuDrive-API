package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.infrastructure.jpa.config.AuditingConfig;
import com.moduDrive.file.application.port.in.command.CreateDirectoryCommand;
import com.moduDrive.file.application.port.in.command.DeleteFileCommand;
import com.moduDrive.file.application.port.in.command.MoveFileCommand;
import com.moduDrive.file.application.port.in.command.RestoreFileCommand;
import com.moduDrive.file.application.port.in.usecase.CreateDirectoryUseCase;
import com.moduDrive.file.application.port.in.usecase.DeleteFileUseCase;
import com.moduDrive.file.application.port.in.usecase.MoveFileUseCase;
import com.moduDrive.file.application.port.in.usecase.RestoreFileUseCase;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File.FileName;
import com.moduDrive.file.domain.model.File.FileOwnerId;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.exception.FileExceptionCase;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

/** 단계마다 실제로 커밋되도록 테스트별 롤백 트랜잭션을 끄고 행을 직접 지운다 */
@DataJpaTest(includeFilters = @Filter(type = FilterType.REGEX, pattern = "com\\.moduDrive\\.file\\."
        + "(application\\.service\\.(MoveFileService|CreateDirectoryService|RestoreFileService|DeleteFileService"
        + "|TargetFolderLocker|FileAccessGuard|DirectoryCascader|FavoriteEnricher)"
        + "|adapter\\.out\\.persistence\\.\\w+(PersistenceAdapter|Mapper))"))
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import(AuditingConfig.class)
class TargetFolderConcurrencyTest {

    @Autowired private MoveFileUseCase moveFileUseCase;
    @Autowired private CreateDirectoryUseCase createDirectoryUseCase;
    @Autowired private RestoreFileUseCase restoreFileUseCase;
    @Autowired private DeleteFileUseCase deleteFileUseCase;
    @Autowired private FilePersistenceAdapter adapter;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoBean private FindNamespacePort findNamespacePort;

    private final NamespaceId namespaceId = new NamespaceId(UUID.randomUUID());
    private final UUID ownerId = UUID.randomUUID();
    private final CallerId caller = new CallerId(ownerId);

    @BeforeEach
    void namespace() {
        given(findNamespacePort.findByUserId(any())).willReturn(Optional.of(
                Namespace.withId(namespaceId, new NamespaceUserId(ownerId), "/", 1L, 0L)));
    }

    @AfterEach
    void cleanUp() {
        tx().executeWithoutResult(status -> entityManager.createNativeQuery("delete from file where namespace_id = :id")
                .setParameter("id", namespaceId.value()).executeUpdate());
    }

    @Test
    @DisplayName("상위 폴더가 휴지통으로 가는 중이면 그 안으로 옮기지 않는다")
    void doesNotMoveIntoAFolderBeingTrashed() throws Exception {
        UUID top = saved("A", "/", true);
        saved("B", "/A", true);
        UUID file = saved("x.pdf", "/", false);

        Throwable thrown = whileTrashing(top, () -> move(file, "/A/B"));

        assertFails(thrown, FileExceptionCase.DIRECTORY_NOT_FOUND);
        assertThat(find(file).fullPath()).isEqualTo("/x.pdf");
    }

    @Test
    @DisplayName("상위 폴더가 휴지통으로 가는 중이면 그 안에 폴더를 만들지 않는다")
    void doesNotCreateInsideAFolderBeingTrashed() throws Exception {
        UUID top = saved("A", "/", true);

        Throwable thrown = whileTrashing(top, () -> createDirectoryUseCase.createDirectory(
                new CreateDirectoryCommand(caller, new FileName("new"), new FilePath("/A"))));

        assertFails(thrown, FileExceptionCase.DIRECTORY_NOT_FOUND);
        assertThat(activeUnder("/A")).isEmpty();
    }

    @Test
    @DisplayName("상위 폴더가 휴지통으로 가는 중이면 그 안으로 복원하지 않는다")
    void doesNotRestoreIntoAFolderBeingTrashed() throws Exception {
        UUID top = saved("A", "/", true);
        UUID file = saved("x.pdf", "/A", false);
        deleteFileUseCase.deleteFile(new DeleteFileCommand(new FileId(file), caller));

        Throwable thrown = whileTrashing(top, () -> restoreFileUseCase.restoreFile(
                new RestoreFileCommand(new FileId(file), caller)));

        assertFails(thrown, FileExceptionCase.PARENT_NOT_FOUND);
        assertThat(find(file).getStatus()).isEqualTo(FileStatus.TRASHED);
    }

    @Test
    @DisplayName("살아 있는 폴더에는 옮기고 만들고 복원할 수 있다")
    void allowsAnActiveFolder() {
        saved("A", "/", true);
        saved("B", "/A", true);
        UUID file = saved("x.pdf", "/", false);

        move(file, "/A/B");
        createDirectoryUseCase.createDirectory(
                new CreateDirectoryCommand(caller, new FileName("new"), new FilePath("/A/B")));
        deleteFileUseCase.deleteFile(new DeleteFileCommand(new FileId(file), caller));
        restoreFileUseCase.restoreFile(new RestoreFileCommand(new FileId(file), caller));

        assertThat(activeUnder("/A/B")).extracting(File::getName).containsExactlyInAnyOrder("x.pdf", "new");
    }

    @Test
    @DisplayName("같은 폴더로 옮기는 다른 요청이 끝나길 기다리지 않는다")
    void movesIntoTheSameFolderTogether() {
        saved("A", "/", true);
        UUID first = saved("x.pdf", "/", false);
        UUID second = saved("y.pdf", "/", false);

        tx().executeWithoutResult(status -> {
            move(first, "/A");
            assertThat(CompletableFuture.runAsync(() -> move(second, "/A"))).succeedsWithin(2, TimeUnit.SECONDS);
        });

        assertThat(activeUnder("/A")).extracting(File::getName).containsExactlyInAnyOrder("x.pdf", "y.pdf");
    }

    private void move(UUID file, String path) {
        moveFileUseCase.moveFile(new MoveFileCommand(new FileId(file), caller, new FilePath(path)));
    }

    /** 휴지통 이동이 아직 커밋되지 않은 동안 요청을 시작한다 */
    private Throwable whileTrashing(UUID folder, Runnable request) throws Exception {
        CompletableFuture<Throwable> result = new CompletableFuture<>();
        tx().executeWithoutResult(status -> {
            deleteFileUseCase.deleteFile(new DeleteFileCommand(new FileId(folder), caller));
            CompletableFuture.runAsync(() -> result.complete(catchThrowable(request::run)));
            // 요청이 잠금을 기다리지 않으면 커밋 전에 끝난다
            catchThrowable(() -> result.get(2, TimeUnit.SECONDS));
        });
        return result.get(10, TimeUnit.SECONDS);
    }

    private static void assertFails(Throwable thrown, FileExceptionCase expected) {
        assertThat(thrown).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getExceptionCase())
                .isEqualTo(expected);
    }

    private List<File> activeUnder(String path) {
        return adapter.findActiveByNamespaceIdAndPath(namespaceId, path);
    }

    private UUID saved(String name, String path, boolean directory) {
        FileOwnerId owner = new FileOwnerId(ownerId);
        return tx().execute(status -> adapter.saveFile(directory
                ? File.createDirectory(namespaceId, new FileName(name), new FilePath(path), owner)
                : File.create(namespaceId, new FileName(name), new FilePath(path), owner, false))).getId();
    }

    private File find(UUID id) {
        return adapter.findById(new FileId(id)).orElseThrow();
    }

    private TransactionTemplate tx() {
        return new TransactionTemplate(transactionManager);
    }
}

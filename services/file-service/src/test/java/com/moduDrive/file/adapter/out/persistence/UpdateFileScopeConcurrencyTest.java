package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.infrastructure.jpa.config.AuditingConfig;
import com.moduDrive.file.application.port.in.command.RenameFileCommand;
import com.moduDrive.file.application.port.in.command.UpdateFileScopeCommand;
import com.moduDrive.file.application.port.in.usecase.RenameFileUseCase;
import com.moduDrive.file.application.port.in.usecase.UpdateFileScopeUseCase;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File.FileIsDirectory;
import com.moduDrive.file.domain.model.File.FileName;
import com.moduDrive.file.domain.model.File.FileNamespaceId;
import com.moduDrive.file.domain.model.File.FileOwnerId;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.ShareScope;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willAnswer;

/** 단계마다 실제로 커밋되도록 테스트별 롤백 트랜잭션을 끄고 행을 직접 지운다 */
@DataJpaTest(includeFilters = @Filter(type = FilterType.REGEX, pattern = "com\\.moduDrive\\.file\\."
        + "(application\\.service\\.(UpdateFileScopeService|RenameFileService|FileAccessGuard|DirectoryCascader|FavoriteEnricher)"
        + "|adapter\\.out\\.persistence\\.\\w+(PersistenceAdapter|Mapper))"))
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import(AuditingConfig.class)
class UpdateFileScopeConcurrencyTest {

    @Autowired private UpdateFileScopeUseCase updateFileScopeUseCase;
    @Autowired private RenameFileUseCase renameFileUseCase;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoSpyBean private FilePersistenceAdapter adapter;

    private final NamespaceId namespaceId = new NamespaceId(UUID.randomUUID());
    private final UUID ownerId = UUID.randomUUID();

    @AfterEach
    void cleanUp() {
        tx().executeWithoutResult(status -> entityManager.createNativeQuery("delete from file where namespace_id = :id")
                .setParameter("id", namespaceId.value()).executeUpdate());
    }

    @Test
    @DisplayName("링크를 끄는 사이 폴더 이름이 바뀌어도 하위 링크는 꺼지고 바뀐 이름은 남는다")
    void aRenameInBetweenNeitherLeavesLinksOnNorIsReverted() throws Exception {
        UUID folder = linked(saved("a", "/", true));
        UUID child = linked(saved("x.pdf", "/a", false));
        afterTheFirstRead(() -> renameFileUseCase.renameFile(
                new RenameFileCommand(folder, ownerId, "b")));

        restrict(folder);

        assertSoftly(softly -> {
            softly.assertThat(find(child).getAccessScope()).isEqualTo(ShareScope.RESTRICTED);
            softly.assertThat(find(folder).getAccessScope()).isEqualTo(ShareScope.RESTRICTED);
            softly.assertThat(find(folder).fullPath()).isEqualTo("/b");
            softly.assertThat(find(child).fullPath()).isEqualTo("/b/x.pdf");
        });
    }

    @Test
    @DisplayName("링크를 끄는 사이 새 버전이 올라와도 현재 버전을 되돌리지 않는다")
    void anUploadInBetweenIsNotReverted() throws Exception {
        linked(saved("a", "/", true));
        UUID file = saved("x.pdf", "/a", false);
        UUID uploaded = UUID.randomUUID();
        afterTheFirstRead(() -> tx().executeWithoutResult(status ->
                entityManager.createNativeQuery("update file set current_version_id = :version where id = :id")
                        .setParameter("version", uploaded).setParameter("id", file).executeUpdate()));

        restrict(file);

        assertThat(find(file).getCurrentVersionId()).isEqualTo(uploaded);
    }

    @Test
    @DisplayName("위에서 아래로 잠그는 업로드 커밋과 겹쳐도 교착되지 않는다")
    void locksTheAncestorBeforeTheFileLikeACommit() throws Exception {
        UUID folder = linked(saved("a", "/", true));
        UUID nested = saved("b", "/a", true);
        CountDownLatch folderLocked = new CountDownLatch(1);
        CountDownLatch scopeWaiting = new CountDownLatch(1);

        CompletableFuture<Void> commit = CompletableFuture.runAsync(() -> tx().executeWithoutResult(status -> {
            adapter.lockActiveByNamespaceIdAndPathAndName(namespaceId, "/", "a");
            folderLocked.countDown();
            await(scopeWaiting);
            adapter.lockActiveByNamespaceIdAndPathAndName(namespaceId, "/a", "b");
        }));
        await(folderLocked);
        CompletableFuture<Void> scope = CompletableFuture.runAsync(() -> restrict(nested));
        Thread.sleep(500);
        assertThat(scope).isNotDone();
        scopeWaiting.countDown();

        commit.get(10, TimeUnit.SECONDS);
        scope.get(10, TimeUnit.SECONDS);
        assertThat(find(folder).getAccessScope()).isEqualTo(ShareScope.RESTRICTED);
    }

    @Test
    @DisplayName("링크 폴더와 파일 사이에 있는 폴더의 이름 변경과 겹쳐도 교착되지 않는다")
    void doesNotDeadlockWithARenameOfAnUnlinkedFolderInBetween() throws Exception {
        linked(saved("G", "/", true));
        UUID middle = saved("X", "/G", true);
        UUID sibling = linked(saved("a.txt", "/G/X", false));
        UUID file = saved("f.pdf", "/G/X", false);
        AtomicReference<CompletableFuture<Void>> rename = new AtomicReference<>();
        willAnswer(inv -> {
            Object locked = inv.callRealMethod();
            rename.set(CompletableFuture.runAsync(() -> renameFileUseCase.renameFile(
                    new RenameFileCommand(middle, ownerId, "Y"))));
            // 이름 변경이 잠글 수 있는 행까지 잠그고 기다리게 한다
            Thread.sleep(500);
            return locked;
        }).given(adapter).lockById(new FileId(file));

        restrict(file);
        rename.get().get(10, TimeUnit.SECONDS);

        assertThat(find(sibling).getAccessScope()).isEqualTo(ShareScope.RESTRICTED);
        assertThat(find(file).fullPath()).isEqualTo("/G/Y/f.pdf");
    }

    /** 다른 요청이 먼저 읽은 상태를 바꾸고 커밋한 상황을 만든다 */
    private void afterTheFirstRead(Runnable otherRequest) {
        AtomicBoolean first = new AtomicBoolean(true);
        willAnswer(inv -> {
            Object read = inv.callRealMethod();
            if (first.getAndSet(false)) {
                CompletableFuture.runAsync(otherRequest).get(10, TimeUnit.SECONDS);
            }
            return read;
        }).given(adapter).findById(any());
    }

    private void restrict(UUID id) {
        updateFileScopeUseCase.updateFileScope(
                new UpdateFileScopeCommand(id, ownerId, ShareScope.RESTRICTED, null));
    }

    private UUID saved(String name, String path, boolean directory) {
        FileNamespaceId namespace = new FileNamespaceId(namespaceId.value());
        FileOwnerId owner = new FileOwnerId(ownerId);
        return tx().execute(status -> adapter.saveFile(directory
                ? File.createDirectory(namespace, new FileName(name), new FilePath(path), owner)
                : File.create(namespace, new FileName(name), new FilePath(path), owner, new FileIsDirectory(false)))).getId();
    }

    private UUID linked(UUID id) {
        tx().executeWithoutResult(status -> {
            File file = adapter.findById(new FileId(id)).orElseThrow();
            file.enableLinkSharing();
            adapter.saveFile(file);
        });
        return id;
    }

    private File find(UUID id) {
        return adapter.findById(new FileId(id)).orElseThrow();
    }

    private TransactionTemplate tx() {
        return new TransactionTemplate(transactionManager);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

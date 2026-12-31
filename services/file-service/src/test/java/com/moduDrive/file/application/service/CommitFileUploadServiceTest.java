package com.moduDrive.file.application.service;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.core.exception.ExceptionCase;
import com.moduDrive.common.infrastructure.resilience4j.CircuitBreakerExceptionCase;
import com.moduDrive.file.application.port.in.command.CommitDirectoryCommand;
import com.moduDrive.file.application.port.in.command.CommitFileUploadCommand;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase.CommitResult;
import com.moduDrive.file.application.port.in.usecase.CommitFileUploadUseCase.DirectoryResult;
import com.moduDrive.file.application.port.out.FindCommittedBlocksPort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindFileVersionsPort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.application.port.out.FindUploadedBlocksPort;
import com.moduDrive.file.application.port.out.LockCommittedBlocksPort;
import com.moduDrive.file.application.port.out.ReferenceBlocksPort;
import com.moduDrive.file.application.port.out.SaveFileAccessPort;
import com.moduDrive.file.application.port.out.SaveFilePort;
import com.moduDrive.file.application.port.out.SaveFileVersionPort;
import com.moduDrive.file.application.port.out.UpdateNamespaceUsagePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.FileVersion;
import com.moduDrive.file.domain.model.FileVersion.FileVersionHashes;
import com.moduDrive.file.domain.model.FileVersion.FileVersionUploadId;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.UploadName;
import com.moduDrive.file.exception.FileExceptionCase;
import com.moduDrive.file.fixture.FileVersionTestFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.moduDrive.file.fixture.FileVersionTestFixture.HASH_A;
import static com.moduDrive.file.fixture.FileVersionTestFixture.HASH_B;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class CommitFileUploadServiceTest {

    private static final int BLOCK = FileVersion.BLOCK_SIZE;
    private static final String HASH_C = "c".repeat(64);

    @Mock private FindNamespacePort findNamespacePort;
    @Mock private FindFilePort findFilePort;
    @Mock private SaveFilePort saveFilePort;
    @Mock private FindFileVersionsPort findFileVersionsPort;
    @Mock private SaveFileVersionPort saveFileVersionPort;
    @Mock private LockCommittedBlocksPort lockCommittedBlocksPort;
    @Mock private FindUploadedBlocksPort findUploadedBlocksPort;
    @Mock private ReferenceBlocksPort referenceBlocksPort;
    @Mock private SaveFileAccessPort saveFileAccessPort;
    @Mock private FindCommittedBlocksPort findCommittedBlocksPort;
    @Mock private UpdateNamespaceUsagePort updateNamespaceUsagePort;
    @Mock private TransactionTemplate transactionTemplate;
    @InjectMocks private CommitFileUploadService commitFileUploadService;

    private final UUID ownerId = FileVersionTestFixture.OWNER_ID;
    private final UUID uploadId = UUID.randomUUID();
    private final Namespace namespace = Namespace.withId(new NamespaceId(UUID.randomUUID()),
            new NamespaceUserId(ownerId), "/", 21474836480L, 0L);
    /** 이미 있는 파일이라 이 경로의 커밋은 새 버전이 된다 */
    private final File file = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
            "a.bin", "/사진", new FileOwnerId(ownerId), null, null,
            FileStatus.UPLOADED, false);

    /** 꽉 찬 블록 2개와 10바이트로 [A, B, A]가 된다 */
    private final long size = 2L * BLOCK + 10;
    private final List<String> blocklist = List.of(HASH_A, HASH_B, HASH_C);

    private CommitFileUploadCommand command(long fileSize, List<String> hashes) {
        return new CommitFileUploadCommand(
                new CallerId(ownerId), new FilePath("/사진"), new UploadName("a.bin"),
                new FileVersionUploadId(uploadId), fileSize, new FileVersionHashes(hashes));
    }

    /** needBlocks로 답하는 커밋은 잠그지 않아 lenient로 둔다 */
    private void givenCommitted(Map<String, Integer> sizeByHash) {
        // 빈 파일은 조회할 블록이 없어 lenient로 둔다
        lenient().when(findCommittedBlocksPort.findCommittedHashes(eq(ownerId), anyCollection())).thenReturn(sizeByHash.keySet());
        lenient().when(lockCommittedBlocksPort.lockCommittedBlocks(eq(ownerId), anyCollection())).thenReturn(sizeByHash);
        lenient().when(transactionTemplate.execute(any())).thenAnswer(inv ->
                inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
    }

    @BeforeEach
    void driveHasRoom() {
        lenient().when(updateNamespaceUsagePort.addUsedBytes(any(), anyLong())).thenReturn(true);
    }

    private void givenNamespace() {
        given(findNamespacePort.findByUserId(new NamespaceUserId(ownerId))).willReturn(Optional.of(namespace));
    }

    private void givenNamespaceUsing(long used) {
        given(findNamespacePort.findByUserId(new NamespaceUserId(ownerId))).willReturn(Optional.of(Namespace.withId(
                new NamespaceId(namespace.getId()), new NamespaceUserId(ownerId), "/",
                namespace.getQuotaBytes(), used)));
    }

    /** needBlocks로 답하는 커밋은 파일을 찾지 않아 lenient로 둔다 */
    private void fileExists() {
        givenNamespace();
        lenient().when(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/사진"), eq("a.bin")))
                .thenReturn(Optional.of(file));
    }

    private CommitResult commitOne(CommitFileUploadCommand command) {
        return commitFileUploadService.commit(List.of(command)).getFirst();
    }

    private ExceptionCase commitError(CommitFileUploadCommand command) {
        CommitResult result = commitOne(command);
        assertThat(result.version()).isNull();
        return result.error();
    }

    @Nested
    @DisplayName("서버에 없는 블록이 있을 때")
    class WhenBlocksAreMissing {

        @Test
        @DisplayName("올라온 적도 없는 블록만 needBlocks로 돌려주고 아무것도 바꾸지 않는다")
        void answersOnlyTheBlocksNeitherCommittedNorUploaded() {
            fileExists();
            givenCommitted(Map.of(HASH_A, BLOCK));
            given(findUploadedBlocksPort.findUploadedBlocks(ownerId, List.of(HASH_B, HASH_C)))
                    .willReturn(Map.of(HASH_B, BLOCK));

            CommitResult result = commitOne(command(size, blocklist));

            assertThat(result.needBlocks()).containsExactly(HASH_C);
            assertThat(result.version()).isNull();
            then(referenceBlocksPort).shouldHaveNoInteractions();
            then(saveFileVersionPort).shouldHaveNoInteractions();
            then(saveFilePort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("빠진 블록을 답할 때는 트랜잭션을 열지 않는다: storage-service가 느려도 DB를 붙잡지 않는다")
        void asksOutsideAnyTransaction() {
            fileExists();
            givenCommitted(Map.of());
            given(findUploadedBlocksPort.findUploadedBlocks(eq(ownerId), anyCollection())).willReturn(Map.of());

            commitOne(command(size, blocklist));

            then(transactionTemplate).shouldHaveNoInteractions();
            then(lockCommittedBlocksPort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("잠그기 전에 정리 작업이 지운 블록은 needBlocks로 돌려준다")
        void answersABlockPurgedBeforeTheLock() {
            fileExists();
            given(findCommittedBlocksPort.findCommittedHashes(eq(ownerId), anyCollection())).willReturn(Set.of(HASH_A, HASH_B, HASH_C));
            given(lockCommittedBlocksPort.lockCommittedBlocks(eq(ownerId), anyCollection()))
                    .willReturn(Map.of(HASH_A, BLOCK, HASH_B, BLOCK));
            given(transactionTemplate.execute(any())).willAnswer(inv ->
                    inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));

            CommitResult result = commitOne(command(size, blocklist));

            assertThat(result.needBlocks()).containsExactly(HASH_C);
            then(referenceBlocksPort).shouldHaveNoInteractions();
            then(saveFileVersionPort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("모든 블록이 서버에 있을 때")
    class WhenEveryBlockIsStored {

        @Test
        @DisplayName("참조 수를 올리고 버전을 만들어 파일을 업로드 완료로 바꾼다")
        void referencesBlocksAndMakesTheVersion() {
            fileExists();
            List<String> repeated = List.of(HASH_A, HASH_B, HASH_A);
            givenCommitted(Map.of(HASH_A, BLOCK));
            given(findUploadedBlocksPort.findUploadedBlocks(ownerId, List.of(HASH_B)))
                    .willReturn(Map.of(HASH_B, BLOCK));
            FileVersion saved = FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), 3L * BLOCK, repeated);
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class))).willReturn(saved);

            CommitResult result = commitOne(command(3L * BLOCK, repeated));

            assertThat(result.needBlocks()).isEmpty();
            assertThat(result.version()).isEqualTo(saved);
            then(referenceBlocksPort).should().referenceBlocks(ownerId,
                    Map.of(HASH_A, BLOCK, HASH_B, BLOCK), Map.of(HASH_A, 2, HASH_B, 1));
            ArgumentCaptor<FileVersion> version = ArgumentCaptor.forClass(FileVersion.class);
            then(saveFileVersionPort).should().saveFileVersion(version.capture());
            assertThat(version.getValue().getOwnerId()).isEqualTo(ownerId);
            assertThat(version.getValue().getUploadId()).isEqualTo(uploadId);
            assertThat(version.getValue().getHashes()).isEqualTo(repeated);
            assertThat(file.getStatus()).isEqualTo(FileStatus.UPLOADED);
            assertThat(file.getCurrentVersionId()).isEqualTo(saved.getId());
            then(saveFilePort).should().saveFile(file);
            then(saveFileAccessPort).should().recordAccesses(eq(ownerId), eq(List.of(file.getId())), any());
            then(updateNamespaceUsagePort).should().addUsedBytes(new NamespaceId(namespace.getId()), 3L * BLOCK);
        }

        @Test
        @DisplayName("모두 이미 커밋된 블록이면 storage-service에 묻지 않는다")
        void doesNotAskStorageWhenEveryBlockIsCommitted() {
            fileExists();
            givenCommitted(Map.of(HASH_A, BLOCK, HASH_B, BLOCK, HASH_C, 10));
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class)))
                    .willReturn(FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), size, blocklist));

            CommitResult result = commitOne(command(size, blocklist));

            assertThat(result.needBlocks()).isEmpty();
            then(findUploadedBlocksPort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("현재 버전과 내용이 같으면 새 버전 없이 현재 버전을 돌려준다")
        void makesNoNewVersionForUnchangedContent() {
            FileVersion current = FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), size, blocklist);
            file.markUploaded(current.getId(), size);
            fileExists();
            givenCommitted(Map.of(HASH_A, BLOCK, HASH_B, BLOCK, HASH_C, 10));
            given(findFileVersionsPort.findAllByIds(List.of(current.getId()))).willReturn(List.of(current));

            CommitResult result = commitOne(command(size, blocklist));

            assertThat(result.version()).isEqualTo(current);
            then(referenceBlocksPort).shouldHaveNoInteractions();
            then(saveFileVersionPort).shouldHaveNoInteractions();
            then(saveFileAccessPort).should().recordAccesses(eq(ownerId), eq(List.of(file.getId())), any());
        }

        @Test
        @DisplayName("빈 파일은 블록 없이 버전을 만든다")
        void commitsAnEmptyFileWithNoBlocks() {
            fileExists();
            givenCommitted(Map.of());
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class)))
                    .willReturn(FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), 0L, List.of()));

            CommitResult result = commitOne(command(0L, List.of()));

            assertThat(result.version()).isNotNull();
            assertThat(file.getStatus()).isEqualTo(FileStatus.UPLOADED);
        }
    }

    @Nested
    @DisplayName("응답을 못 받은 commit을 같은 uploadId로 다시 보낼 때")
    class WhenTheUploadIdWasAlreadyCommitted {

        @Test
        @DisplayName("이미 만든 버전을 그대로 돌려주고 아무것도 다시 하지 않는다")
        void returnsTheExistingVersion() {
            FileVersion done = FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), size, blocklist, uploadId);
            givenNamespace();
            given(findFileVersionsPort.findAllByUploadIds(List.of(uploadId))).willReturn(List.of(done));

            CommitResult result = commitOne(command(size, blocklist));

            assertThat(result.version()).isEqualTo(done);
            then(lockCommittedBlocksPort).shouldHaveNoInteractions();
            then(referenceBlocksPort).shouldHaveNoInteractions();
            then(saveFileVersionPort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("같은 uploadId인데 내용이 다르면 거절한다")
        void rejectsTheSameUploadIdWithOtherContent() {
            FileVersion done = FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), size, blocklist, uploadId);
            givenNamespace();
            given(findFileVersionsPort.findAllByUploadIds(List.of(uploadId))).willReturn(List.of(done));

            assertThat(commitError(command(size, List.of(HASH_A, HASH_A, HASH_C))))
                    .isEqualTo(FileExceptionCase.INVALID_BLOCKLIST);
        }

        @Test
        @DisplayName("동시에 보낸 같은 commit에 져서 자리 충돌이 나면, 이긴 쪽 버전을 돌려준다")
        void answersWithTheWinnersVersionAfterLosingTheRace() {
            fileExists();
            givenCommitted(Map.of(HASH_A, BLOCK, HASH_B, BLOCK, HASH_C, 10));
            FileVersion winner = FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), size, blocklist);
            given(findFileVersionsPort.findByUploadId(uploadId)).willReturn(Optional.of(winner));
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class)))
                    .willThrow(new DataIntegrityViolationException("uk_file_version_upload_id"));

            assertThat(commitOne(command(size, blocklist)).version()).isEqualTo(winner);
        }

        @Test
        @DisplayName("한 묶음에서 같은 uploadId를 다른 내용에 쓰면, 진 쪽은 이긴 쪽 버전이 아니라 거절로 답한다")
        void rejectsALoserWhoseContentDiffersFromTheWinner() {
            fileExists();
            givenCommitted(Map.of(HASH_A, BLOCK, HASH_B, BLOCK, HASH_C, 10));
            FileVersion winner = FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), 10L, List.of(HASH_A));
            given(findFileVersionsPort.findByUploadId(uploadId)).willReturn(Optional.of(winner));
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class)))
                    .willThrow(new DataIntegrityViolationException("uk_file_version_upload_id"));

            assertThat(commitError(command(size, blocklist))).isEqualTo(FileExceptionCase.INVALID_BLOCKLIST);
        }

        @Test
        @DisplayName("다른 사용자의 uploadId면 거절한다")
        void rejectsAnUploadIdOfAnotherUser() {
            FileVersion other = FileVersionTestFixture.aVersion(UUID.randomUUID(), UUID.randomUUID(), size, blocklist, uploadId);
            UUID stranger = UUID.randomUUID();
            given(findNamespacePort.findByUserId(new NamespaceUserId(stranger))).willReturn(Optional.of(namespace));
            given(findFileVersionsPort.findAllByUploadIds(List.of(uploadId))).willReturn(List.of(other));

            assertThat(commitError(new CommitFileUploadCommand(
                    new CallerId(stranger), new FilePath("/사진"), new UploadName("a.bin"),
                    new FileVersionUploadId(uploadId), size,
                    new FileVersionHashes(blocklist))))
                    .isEqualTo(FileExceptionCase.INVALID_BLOCKLIST);
        }
    }

    @Nested
    @DisplayName("blocklist가 파일 크기와 맞지 않을 때")
    class WhenTheBlocklistDoesNotFit {

        @Test
        @DisplayName("블록 수가 크기와 다르면 거절한다")
        void rejectsAWrongBlockCount() {
            fileExists();

            assertThat(commitError(command(size, List.of(HASH_A, HASH_B))))
                    .isEqualTo(FileExceptionCase.INVALID_BLOCKLIST);
            then(lockCommittedBlocksPort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("실제로 받은 블록 크기 합이 선언한 크기와 다르면 거절한다")
        void rejectsSizesThatDoNotAddUp() {
            fileExists();
            givenCommitted(Map.of(HASH_A, BLOCK, HASH_B, BLOCK, HASH_C, 9));

            assertThat(commitError(command(size, blocklist)))
                    .isEqualTo(FileExceptionCase.INVALID_BLOCKLIST);
            then(referenceBlocksPort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("마지막이 아닌 블록이 블록 크기보다 작으면 거절한다")
        void rejectsAShortBlockBeforeTheLast() {
            fileExists();
            // 합계는 맞지만 첫 블록이 짧다
            givenCommitted(Map.of(HASH_A, BLOCK - 1, HASH_B, BLOCK, HASH_C, 11));

            assertThat(commitError(command(size, blocklist)))
                    .isEqualTo(FileExceptionCase.INVALID_BLOCKLIST);
        }

        @Test
        @DisplayName("5GB를 넘으면 거절한다")
        void rejectsAFileOverTheLimit() {
            fileExists();

            assertThat(commitError(command(FileVersion.MAX_FILE_SIZE_BYTES + 1, blocklist)))
                    .isEqualTo(FileExceptionCase.FILE_TOO_LARGE);
        }
    }

    @Nested
    @DisplayName("그 자리에 파일이 없을 때")
    class WhenNothingIsThereYet {

        @Test
        @DisplayName("없는 상위 폴더를 위에서부터 만들고 파일 행을 새로 만든다")
        void createsMissingFoldersAndTheFile() {
            givenNamespace();
                givenCommitted(Map.of());
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/사진/2024"), eq("a.bin")))
                    .willReturn(Optional.empty());
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/"), eq("사진")))
                    .willReturn(Optional.of(File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                            "사진", "/", new FileOwnerId(ownerId), null, null,
                            FileStatus.UPLOADED, true)));
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/사진"), eq("2024")))
                    .willReturn(Optional.empty());
            UUID newId = UUID.randomUUID();
            given(saveFilePort.saveFile(any(File.class))).willAnswer(inv -> {
                File f = inv.getArgument(0);
                return f.getId() != null || f.isDirectory() ? f : File.withId(new FileId(newId),
                        new NamespaceId(f.getNamespaceId()), f.getName(), f.getPath(),
                        new FileOwnerId(f.getOwnerId()), null, null, f.getStatus(), false);
            });
            given(saveFilePort.saveDirectoryIfAbsent(any(File.class))).willAnswer(inv -> Optional.of(withNewId(inv.getArgument(0))));
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class)))
                    .willReturn(FileVersionTestFixture.aVersion(UUID.randomUUID(), newId, 0L, List.of()));

            commitOne(new CommitFileUploadCommand(
                    new CallerId(ownerId), new FilePath("/사진/2024"), new UploadName("a.bin"),
                    new FileVersionUploadId(uploadId), 0L, new FileVersionHashes(List.of())));

            ArgumentCaptor<File> folders = ArgumentCaptor.forClass(File.class);
            then(saveFilePort).should().saveDirectoryIfAbsent(folders.capture());
            assertThat(folders.getValue()).extracting(File::getPath, File::getName, File::isDirectory)
                    .containsExactly("/사진", "2024", true);
            ArgumentCaptor<File> saved = ArgumentCaptor.forClass(File.class);
            then(saveFilePort).should(times(2)).saveFile(saved.capture());
            assertThat(saved.getAllValues())
                    .extracting(File::getPath, File::getName, File::isDirectory)
                    .containsExactly(
                            tuple("/사진/2024", "a.bin", false),
                            tuple("/사진/2024", "a.bin", false));
            assertThat(saved.getAllValues().get(1).getStatus()).isEqualTo(FileStatus.UPLOADED);
        }

        @Test
        @DisplayName("빠진 블록이 있으면 폴더도 파일도 만들지 않는다")
        void createsNothingWhileBlocksAreMissing() {
            givenNamespace();
                givenCommitted(Map.of());
            given(findUploadedBlocksPort.findUploadedBlocks(eq(ownerId), any())).willReturn(Map.of());

            CommitResult result = commitOne(
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/새폴더"), new UploadName("a.bin"),
                            new FileVersionUploadId(uploadId), 10L,
                            new FileVersionHashes(List.of(HASH_A))));

            assertThat(result.needBlocks()).containsExactly(HASH_A);
            then(findFilePort).should(never()).lockActiveByNamespaceIdAndPathAndName(any(), any(), any());
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("올릴 수 없는 자리일 때")
    class WhenTheTargetIsNotUploadable {

        @Test
        @DisplayName("네임스페이스가 없으면 NAMESPACE_NOT_FOUND")
        void rejectsAMissingNamespace() {
            given(findNamespacePort.findByUserId(any())).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> commitFileUploadService.commit(List.of(command(size, blocklist))));

            assertThat(((BusinessException) thrown).getExceptionCase()).isEqualTo(FileExceptionCase.NAMESPACE_NOT_FOUND);
        }

        @Test
        @DisplayName("경로가 정규형이 아니거나 이름이 규칙에 어긋나면 블록을 보기 전에 거절한다")
        void rejectsABadPathOrName() {
            givenNamespace();
            String[][] targets = {{"//사진", "a.bin"}, {"/사진/", "a.bin"}, {"사진", "a.bin"}, {"/사진", ".."}, {"/사진", "a/b"}};
            for (String[] target : targets) {
                assertThat(commitError(new CommitFileUploadCommand(
                        new CallerId(ownerId), new FilePath(target[0]), new UploadName(target[1]),
                        new FileVersionUploadId(uploadId), size,
                        new FileVersionHashes(blocklist))))
                        .isEqualTo(FileExceptionCase.INVALID_BATCH_ITEM);
            }
            then(lockCommittedBlocksPort).should(never()).lockCommittedBlocks(any(), anyCollection());
        }

        @Test
        @DisplayName("그 자리에 폴더가 있으면 FILE_ALREADY_EXISTS")
        void rejectsAFolderAtTheTarget() {
            givenNamespace();
                givenCommitted(Map.of());
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/사진"), eq("a.bin")))
                    .willReturn(Optional.of(File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                            "a.bin", "/사진", new FileOwnerId(ownerId), null, null,
                            FileStatus.UPLOADED, true)));

            assertThat(commitError(command(0L, List.of())))
                    .isEqualTo(FileExceptionCase.FILE_ALREADY_EXISTS);
            then(referenceBlocksPort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("상위 경로 중간에 파일이 있으면 FILE_ALREADY_EXISTS")
        void rejectsAFileInTheParentPath() {
            givenNamespace();
                givenCommitted(Map.of());
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/사진"), eq("a.bin")))
                    .willReturn(Optional.empty());
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/"), eq("사진")))
                    .willReturn(Optional.of(File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                            "사진", "/", new FileOwnerId(ownerId), null, null,
                            FileStatus.UPLOADED, false)));

            assertThat(commitError(command(0L, List.of())))
                    .isEqualTo(FileExceptionCase.FILE_ALREADY_EXISTS);
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("여러 파일을 한 번에 commit할 때")
    class WhenAGroupIsCommitted {

        @Test
        @DisplayName("블록 조회는 묶음 전체에 한 번씩, 결과는 파일마다 요청 순서대로 따로 낸다")
        void looksUpOnceAndAnswersEachFileOnItsOwn() {
            fileExists();
            given(findCommittedBlocksPort.findCommittedHashes(eq(ownerId), anyCollection())).willReturn(Set.of(HASH_A));
            given(findUploadedBlocksPort.findUploadedBlocks(ownerId, List.of(HASH_B))).willReturn(Map.of());
            given(lockCommittedBlocksPort.lockCommittedBlocks(eq(ownerId), anyCollection())).willReturn(Map.of(HASH_A, 10));
            given(transactionTemplate.execute(any())).willAnswer(inv ->
                    inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
            FileVersion saved = FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), 10L, List.of(HASH_A));
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class))).willReturn(saved);

            List<CommitResult> results = commitFileUploadService.commit(List.of(
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("a.bin"),
                            new FileVersionUploadId(uploadId), 10L,
                            new FileVersionHashes(List.of(HASH_A))),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName(".."),
                            new FileVersionUploadId(UUID.randomUUID()), 10L,
                            new FileVersionHashes(List.of(HASH_A))),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("b.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 10L,
                            new FileVersionHashes(List.of(HASH_B)))));

            assertThat(results.get(0).version()).isEqualTo(saved);
            assertThat(results.get(1).error()).isEqualTo(FileExceptionCase.INVALID_BATCH_ITEM);
            assertThat(results.get(2).needBlocks()).containsExactly(HASH_B);
            then(findCommittedBlocksPort).should(times(1)).findCommittedHashes(eq(ownerId), anyCollection());
            then(findUploadedBlocksPort).should(times(1)).findUploadedBlocks(eq(ownerId), anyCollection());
        }

        @Test
        @DisplayName("storage-service가 죽어 있으면 커밋된 블록만 쓰는 파일은 버전을 만들고, 나머지 파일만 실패한다")
        void commitsWhatItCanWhileStorageIsDown() {
            fileExists();
            given(findCommittedBlocksPort.findCommittedHashes(eq(ownerId), anyCollection())).willReturn(Set.of(HASH_A));
            given(findUploadedBlocksPort.findUploadedBlocks(eq(ownerId), anyCollection()))
                    .willThrow(new BusinessException(CircuitBreakerExceptionCase.SERVICE_IS_OPEN));
            given(lockCommittedBlocksPort.lockCommittedBlocks(eq(ownerId), anyCollection())).willReturn(Map.of(HASH_A, 10));
            given(transactionTemplate.execute(any())).willAnswer(inv ->
                    inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
            FileVersion saved = FileVersionTestFixture.aVersion(UUID.randomUUID(), file.getId(), 10L, List.of(HASH_A));
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class))).willReturn(saved);

            List<CommitResult> results = commitFileUploadService.commit(List.of(
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("a.bin"),
                            new FileVersionUploadId(uploadId), 10L,
                            new FileVersionHashes(List.of(HASH_A))),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("b.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 10L,
                            new FileVersionHashes(List.of(HASH_B)))));

            assertThat(results.get(0).version()).isEqualTo(saved);
            assertThat(results.get(1).error()).isEqualTo(CircuitBreakerExceptionCase.SERVICE_IS_OPEN);
            assertThat(results.get(1).needBlocks()).isNull();
        }

        @Test
        @DisplayName("해시 합이 1,280개를 넘으면 요청 전체를 거절한다")
        void rejectsAGroupOverTheHashCap() {
            givenNamespace();
            List<String> full = Collections.nCopies(1280, HASH_A);
            CommitFileUploadCommand big = new CommitFileUploadCommand(
                    new CallerId(ownerId), new FilePath("/사진"), new UploadName("a.bin"),
                    new FileVersionUploadId(uploadId), 1280L * BLOCK,
                    new FileVersionHashes(full));
            CommitFileUploadCommand small = new CommitFileUploadCommand(
                    new CallerId(ownerId), new FilePath("/사진"), new UploadName("b.bin"),
                    new FileVersionUploadId(UUID.randomUUID()), 10L,
                    new FileVersionHashes(List.of(HASH_A)));

            Throwable thrown = catchThrowable(() -> commitFileUploadService.commit(List.of(big, small)));

            assertThat(((BusinessException) thrown).getExceptionCase()).isEqualTo(FileExceptionCase.COMMIT_TOO_LARGE);
            then(findCommittedBlocksPort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("드라이브 용량 한도에 걸릴 때")
    class WhenTheQuotaIsReached {

        private final long quota = namespace.getQuotaBytes();

        @Test
        @DisplayName("한도를 넘는 파일은 블록을 묻기 전에 QUOTA_EXCEEDED로 거절한다")
        void rejectsAFileThatWontFitBeforeAskingForBlocks() {
            givenNamespaceUsing(quota - 5);
    
            assertThat(commitError(command(10L, List.of(HASH_A)))).isEqualTo(FileExceptionCase.QUOTA_EXCEEDED);
            then(findCommittedBlocksPort).shouldHaveNoInteractions();
            then(findUploadedBlocksPort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("대체 업로드는 늘어나는 만큼만 센다")
        void countsOnlyTheGrowthOfAReplacement() {
            givenNamespaceUsing(quota - 5);
                file.markUploaded(UUID.randomUUID(), 8L);
            given(findFilePort.findActiveByNamespaceIdAndPathAndNames(any(), eq("/사진"), any())).willReturn(List.of(file));
            givenCommitted(Map.of());
            given(findUploadedBlocksPort.findUploadedBlocks(eq(ownerId), anyCollection())).willReturn(Map.of());

            // 8바이트가 10바이트로 늘어 남은 5바이트 안에 들어간다
            assertThat(commitOne(command(10L, List.of(HASH_A))).needBlocks()).containsExactly(HASH_A);
        }

        @Test
        @DisplayName("줄어드는 대체 파일은 같은 묶음의 다른 파일에 용량을 내주지 않는다")
        void aShrinkingReplacementFreesNothingForTheGroup() {
            givenNamespaceUsing(quota);
            file.markUploaded(UUID.randomUUID(), 1_000L);
            given(findFilePort.findActiveByNamespaceIdAndPathAndNames(any(), eq("/사진"), any())).willReturn(List.of(file));
            givenCommitted(Map.of());
            given(findUploadedBlocksPort.findUploadedBlocks(eq(ownerId), anyCollection())).willReturn(Map.of());

            List<CommitResult> results = commitFileUploadService.commit(List.of(
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("a.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 1L,
                            new FileVersionHashes(List.of(HASH_A))),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("b.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 10L,
                            new FileVersionHashes(List.of(HASH_B)))));

            // 드라이브가 이미 꽉 차 줄어드는 파일만 통과한다
            assertThat(results.get(0).needBlocks()).containsExactly(HASH_A);
            assertThat(results.get(1).error()).isEqualTo(FileExceptionCase.QUOTA_EXCEEDED);
        }

        @Test
        @DisplayName("묶음 안에서 앞 파일들이 남은 용량을 쓰면, 넘치는 파일만 실패한다")
        void failsOnlyTheFilesPastTheQuotaWithinAGroup() {
            givenNamespaceUsing(quota - 15);
            givenCommitted(Map.of());
            given(findUploadedBlocksPort.findUploadedBlocks(eq(ownerId), anyCollection())).willReturn(Map.of());

            List<CommitResult> results = commitFileUploadService.commit(List.of(
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("a.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 10L,
                            new FileVersionHashes(List.of(HASH_A))),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("b.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 10L,
                            new FileVersionHashes(List.of(HASH_B))),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("c.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 5L,
                            new FileVersionHashes(List.of(HASH_C)))));

            assertThat(results.get(0).needBlocks()).containsExactly(HASH_A);
            assertThat(results.get(1).error()).isEqualTo(FileExceptionCase.QUOTA_EXCEEDED);
            assertThat(results.get(2).needBlocks()).containsExactly(HASH_C);
        }

        @Test
        @DisplayName("다른 commit이 먼저 남은 용량을 쓰면, 잠근 뒤의 조건부 갱신에서 QUOTA_EXCEEDED로 실패한다")
        void failsWhenAConcurrentCommitTookTheRoomFirst() {
            fileExists();
            givenCommitted(Map.of(HASH_A, 10));
            given(updateNamespaceUsagePort.addUsedBytes(any(), anyLong())).willReturn(false);
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class))).willAnswer(inv -> inv.getArgument(0));

            // 미리 한 확인은 통과했지만 UPDATE가 막는다
            assertThat(commitError(command(10L, List.of(HASH_A)))).isEqualTo(FileExceptionCase.QUOTA_EXCEEDED);
        }

        @Test
        @DisplayName("대체 업로드는 잠근 파일의 현재 크기를 뺀 만큼만 사용량에 더한다")
        void addsOnlyTheGrowthOfTheLockedFile() {
            fileExists();
            file.markUploaded(UUID.randomUUID(), 8L);
            givenCommitted(Map.of(HASH_A, 10));
            given(saveFileVersionPort.saveFileVersion(any(FileVersion.class))).willAnswer(inv -> inv.getArgument(0));

            commitOne(command(10L, List.of(HASH_A)));

            then(updateNamespaceUsagePort).should().addUsedBytes(new NamespaceId(namespace.getId()), 2L);
        }
    }

    @Nested
    @DisplayName("빈 폴더를 commit할 때")
    class WhenDirectoriesAreCommitted {

        private File folder(String path, String name) {
            return File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                    name, path, new FileOwnerId(ownerId), null, null,
                    FileStatus.UPLOADED, true);
        }

        @BeforeEach
        void setUp() {
            givenNamespace();
            lenient().when(transactionTemplate.execute(any())).thenAnswer(inv ->
                    inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        }

        @Test
        @DisplayName("없는 폴더를 상위부터 만들고 마지막 폴더의 ID를 돌려준다")
        void createsMissingFoldersTopDown() {
            File photos = folder("/", "사진");
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/"), eq("사진"))).willReturn(Optional.of(photos));
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/사진"), eq("v1.2"))).willReturn(Optional.empty());
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/사진/v1.2"), eq("빈폴더"))).willReturn(Optional.empty());
            File created = folder("/사진/v1.2", "빈폴더");
            given(saveFilePort.saveDirectoryIfAbsent(any(File.class))).willAnswer(inv -> Optional.of(
                    "빈폴더".equals(inv.<File>getArgument(0).getName()) ? created : withNewId(inv.getArgument(0))));

            List<DirectoryResult> results = commitFileUploadService.commitDirectories(
                    List.of(new CommitDirectoryCommand(
                            new CallerId(ownerId), new FilePath("/사진/v1.2"), new UploadName("빈폴더"))));

            assertThat(results).containsExactly(DirectoryResult.created(created.getId()));
            ArgumentCaptor<File> saved = ArgumentCaptor.forClass(File.class);
            then(saveFilePort).should(times(2)).saveDirectoryIfAbsent(saved.capture());
            assertThat(saved.getAllValues())
                    .extracting(File::getPath, File::getName, File::isDirectory)
                    .containsExactly(tuple("/사진", "v1.2", true), tuple("/사진/v1.2", "빈폴더", true));
        }

        @Test
        @DisplayName("다른 commit이 같은 폴더를 동시에 만들면, 오류 없이 그 폴더를 잠가 돌려준다")
        void locksAFolderAnotherCommitMadeAtOnce() {
            File raced = folder("/", "사진");
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/"), eq("사진")))
                    .willReturn(Optional.empty(), Optional.of(raced));
            given(saveFilePort.saveDirectoryIfAbsent(any(File.class))).willReturn(Optional.empty());

            List<DirectoryResult> results = commitFileUploadService.commitDirectories(
                    List.of(new CommitDirectoryCommand(
                            new CallerId(ownerId), new FilePath("/"), new UploadName("사진"))));

            assertThat(results).containsExactly(DirectoryResult.created(raced.getId()));
        }

        @Test
        @DisplayName("잠금 교착으로 끊긴 폴더는 그 폴더만 503으로 실패한다")
        void failsOnlyTheFolderWhoseLockCycleWasBroken() {
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/"), eq("사진")))
                    .willThrow(new CannotAcquireLockException("deadlock detected"));

            List<DirectoryResult> results = commitFileUploadService.commitDirectories(
                    List.of(new CommitDirectoryCommand(
                            new CallerId(ownerId), new FilePath("/"), new UploadName("사진"))));

            assertThat(results).containsExactly(DirectoryResult.failed(CircuitBreakerExceptionCase.SERVICE_UNAVAILABLE));
        }

        @Test
        @DisplayName("이미 있는 폴더는 그대로 돌려주고, 파일이 막고 있거나 이름이 틀린 폴더만 실패한다")
        void answersEachFolderOnItsOwn() {
            File existing = folder("/", "사진");
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/"), eq("사진"))).willReturn(Optional.of(existing));
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/"), eq("a.bin"))).willReturn(Optional.of(
                    File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()), "a.bin",
                            "/", new FileOwnerId(ownerId), null, null, FileStatus.UPLOADED,
                            false)));

            List<DirectoryResult> results = commitFileUploadService.commitDirectories(List.of(
                    new CommitDirectoryCommand(new CallerId(ownerId), new FilePath("/"), new UploadName("사진")),
                    new CommitDirectoryCommand(new CallerId(ownerId), new FilePath("/"), new UploadName("a.bin")),
                    new CommitDirectoryCommand(new CallerId(ownerId), new FilePath("/"), new UploadName(".."))));

            assertThat(results).containsExactly(
                    DirectoryResult.created(existing.getId()),
                    DirectoryResult.failed(FileExceptionCase.FILE_ALREADY_EXISTS),
                    DirectoryResult.failed(FileExceptionCase.INVALID_BATCH_ITEM));
            then(saveFilePort).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("여러 파일을 한 묶음으로 commit할 때")
    class WhenCommittingAGroup {

        @Test
        @DisplayName("uploadId와 올라갈 자리는 파일마다가 아니라 묶음 전체를 한 번에 조회한다")
        void looksUpTheGroupOnce() {
            givenNamespace();
            givenCommitted(Map.of());
            given(findUploadedBlocksPort.findUploadedBlocks(eq(ownerId), anyCollection())).willReturn(Map.of());
            List<CommitFileUploadCommand> group = List.of(
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("a.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 10L,
                            new FileVersionHashes(List.of(HASH_A))),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("b.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 10L,
                            new FileVersionHashes(List.of(HASH_B))),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/문서"), new UploadName("c.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 10L,
                            new FileVersionHashes(List.of(HASH_C))));

            commitFileUploadService.commit(group);

            then(findFileVersionsPort).should().findAllByUploadIds(group.stream().map(c -> c.getUploadId().value()).toList());
            then(findFileVersionsPort).should(never()).findByUploadId(any());
            then(findFilePort).should().findActiveByNamespaceIdAndPathAndNames(any(), eq("/사진"), eq(Set.of("a.bin", "b.bin")));
            then(findFilePort).should().findActiveByNamespaceIdAndPathAndNames(any(), eq("/문서"), eq(Set.of("c.bin")));
            then(findFilePort).should(never()).findActiveByNamespaceIdAndPathAndName(any(), any(), any());
        }
    }

    @Nested
    @DisplayName("묶음에서 블록이 다 있는 파일이 둘 이상일 때")
    class WhenSeveralFilesAreReady {

        private final File photo = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                "b.bin", "/사진", new FileOwnerId(ownerId), null, null,
                FileStatus.UPLOADED, false);

        private final List<CommitFileUploadCommand> group = List.of(
                new CommitFileUploadCommand(
                        new CallerId(ownerId), new FilePath("/사진"), new UploadName("a.bin"),
                        new FileVersionUploadId(UUID.randomUUID()), 1_000L,
                        new FileVersionHashes(List.of(HASH_A))),
                new CommitFileUploadCommand(
                        new CallerId(ownerId), new FilePath("/사진"), new UploadName("b.bin"),
                        new FileVersionUploadId(UUID.randomUUID()), 1_000L,
                        new FileVersionHashes(List.of(HASH_A))),
                new CommitFileUploadCommand(
                        new CallerId(ownerId), new FilePath("/문서"), new UploadName("c.bin"),
                        new FileVersionUploadId(UUID.randomUUID()), 3_000L,
                        new FileVersionHashes(List.of(HASH_B))));

        /** 크기가 127을 넘어야 같은 값의 Long이 캐시된 같은 객체가 되지 않는다 */
        private void givenGroupSpots() {
            givenNamespace();
            givenCommitted(Map.of(HASH_A, 1_000, HASH_B, 3_000));
            photo.markUploaded(UUID.randomUUID(), 800L);
            lenient().when(findFilePort.lockActiveByNamespaceIdAndPathAndNames(any(), eq("/사진"), any()))
                    .thenReturn(List.of(photo));
            // 파일별 커밋으로 넘어가면 한 행씩 조회한다
            lenient().when(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), any(), any())).thenReturn(Optional.empty());
            lenient().when(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/사진"), eq("b.bin")))
                    .thenReturn(Optional.of(photo));
            lenient().when(saveFilePort.saveFile(any())).thenAnswer(inv -> saveFilePort.saveFiles(List.of(inv.<File>getArgument(0))).getFirst());
            lenient().when(saveFilePort.saveDirectoryIfAbsent(any())).thenAnswer(inv -> Optional.of(withNewId(inv.getArgument(0))));
            lenient().when(saveFilePort.saveFiles(any())).thenAnswer(inv -> inv.<List<File>>getArgument(0).stream()
                    .map(f -> f.getId() != null ? f : File.withId(new FileId(UUID.randomUUID()),
                            new NamespaceId(f.getNamespaceId()), f.getName(), f.getPath(),
                            new FileOwnerId(f.getOwnerId()), null, null, f.getStatus(), false))
                    .toList());
            lenient().when(saveFileVersionPort.saveFileVersions(any())).thenAnswer(inv -> inv.<List<FileVersion>>getArgument(0)
                    .stream().map(this::stored).toList());
            lenient().when(saveFileVersionPort.saveFileVersion(any())).thenAnswer(inv -> stored(inv.getArgument(0)));
        }

        private FileVersion stored(FileVersion v) {
            return FileVersionTestFixture.aVersion(UUID.randomUUID(), v.getFileId(), v.getFileSize(), v.getHashes(), v.getUploadId());
        }

        @Test
        @DisplayName("트랜잭션 하나에서 잠금·행·참조 수·사용량을 묶음 전체에 한 번씩 처리한다")
        void commitsTheGroupInOneTransaction() {
            givenGroupSpots();

            List<CommitResult> results = commitFileUploadService.commit(group);

            assertThat(results).extracting(r -> r.version().getUploadId())
                    .containsExactlyElementsOf(group.stream().map(c -> c.getUploadId().value()).toList());
            then(transactionTemplate).should(times(1)).execute(any());
            then(lockCommittedBlocksPort).should(times(1)).lockCommittedBlocks(ownerId, Set.of(HASH_A, HASH_B));
            then(referenceBlocksPort).should(times(1)).referenceBlocks(eq(ownerId), any(), eq(Map.of(HASH_A, 2, HASH_B, 1)));
            then(saveFileVersionPort).should(times(1)).saveFileVersions(any());
            then(saveFilePort).should(times(1)).markUploaded(argThat(files -> files.size() == 3));
            then(saveFileAccessPort).should(times(1)).recordAccesses(eq(ownerId), any(), any());
            // 교체되는 파일은 늘어난 만큼만 센다
            then(updateNamespaceUsagePort).should(times(1)).addUsedBytes(new NamespaceId(namespace.getId()), 4_200L);
            then(findFilePort).should(never()).lockActiveByNamespaceIdAndPathAndName(any(), any(), eq("a.bin"));
            then(saveFileVersionPort).should(never()).saveFileVersion(any());
            assertThat(photo.getFileSize()).isEqualTo(1_000L);
        }

        @Test
        @DisplayName("현재 버전과 내용이 같은 파일은 새 버전 없이 현재 버전을 돌려준다")
        void makesNoNewVersionForUnchangedContent() {
            givenGroupSpots();
            FileVersion current = FileVersionTestFixture.aVersion(UUID.randomUUID(), photo.getId(), 1_000L, List.of(HASH_A));
            photo.markUploaded(current.getId(), 1_000L);
            given(findFileVersionsPort.findAllByIds(List.of(current.getId()))).willReturn(List.of(current));

            List<CommitResult> results = commitFileUploadService.commit(group);

            assertThat(results.get(1).version()).isEqualTo(current);
            ArgumentCaptor<List<FileVersion>> versions = ArgumentCaptor.captor();
            then(saveFileVersionPort).should().saveFileVersions(versions.capture());
            assertThat(versions.getValue()).extracting(FileVersion::getFileSize).containsExactly(1_000L, 3_000L);
            then(updateNamespaceUsagePort).should().addUsedBytes(new NamespaceId(namespace.getId()), 4_000L);
        }

        @Test
        @DisplayName("한 파일의 자리에 폴더가 있으면 묶음을 되돌리고 파일마다 따로 commit해, 그 파일만 실패한다")
        void fallsBackToOneByOneWhenAFileCannotGoIn() {
            givenGroupSpots();
            File folder = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                    "c.bin", "/문서", new FileOwnerId(ownerId), null, null,
                    FileStatus.UPLOADED, true);
            given(findFilePort.lockActiveByNamespaceIdAndPathAndNames(any(), eq("/문서"), any())).willReturn(List.of(folder));
            given(findFilePort.lockActiveByNamespaceIdAndPathAndName(any(), eq("/문서"), eq("c.bin"))).willReturn(Optional.of(folder));

            List<CommitResult> results = commitFileUploadService.commit(group);

            assertThat(results.get(0).version()).isNotNull();
            assertThat(results.get(1).version()).isNotNull();
            assertThat(results.get(2).error()).isEqualTo(FileExceptionCase.FILE_ALREADY_EXISTS);
            // 묶음으로 한 번, 파일별로 세 번이다
            then(transactionTemplate).should(times(4)).execute(any());
            then(saveFileVersionPort).should(never()).saveFileVersions(any());
        }

        @Test
        @DisplayName("다른 commit이 먼저 용량을 쓰면 묶음을 되돌리고 파일마다 따로 commit해, 들어가는 파일만 들어간다")
        void fallsBackToOneByOneWhenTheQuotaWasRaced() {
            givenGroupSpots();
            // 묶음 4,200바이트는 넘치고, 파일별로는 3,000바이트인 c.bin만 넘친다
            given(updateNamespaceUsagePort.addUsedBytes(any(), anyLong())).willReturn(false, true, true, false);

            List<CommitResult> results = commitFileUploadService.commit(group);

            assertThat(results.get(0).version()).isNotNull();
            assertThat(results.get(1).version()).isNotNull();
            assertThat(results.get(2).error()).isEqualTo(FileExceptionCase.QUOTA_EXCEEDED);
        }

        @Test
        @DisplayName("두 파일이 같은 자리를 가리키면 묶음으로 처리하지 않고 파일마다 따로 commit한다")
        void goesOneByOneForTwoFilesAtOneSpot() {
            givenGroupSpots();
            List<CommitFileUploadCommand> twice = List.of(group.get(1),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("b.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 1_000L,
                            new FileVersionHashes(List.of(HASH_A))));

            commitFileUploadService.commit(twice);

            then(transactionTemplate).should(times(2)).execute(any());
            then(findFilePort).should(never()).lockActiveByNamespaceIdAndPathAndNames(any(), any(), any());
        }

        @Test
        @DisplayName("묶음 전체가 현재 버전과 내용이 같으면 버전도 사용량도 건드리지 않는다")
        void touchesNothingWhenNothingChanged() {
            givenGroupSpots();
            List<CommitFileUploadCommand> same = List.of(group.get(1),
                    new CommitFileUploadCommand(
                            new CallerId(ownerId), new FilePath("/사진"), new UploadName("d.bin"),
                            new FileVersionUploadId(UUID.randomUUID()), 1_000L,
                            new FileVersionHashes(List.of(HASH_A))));
            File other = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(namespace.getId()),
                    "d.bin", "/사진", new FileOwnerId(ownerId), null, null,
                    FileStatus.UPLOADED, false);
            FileVersion photoNow = FileVersionTestFixture.aVersion(UUID.randomUUID(), photo.getId(), 1_000L, List.of(HASH_A));
            FileVersion otherNow = FileVersionTestFixture.aVersion(UUID.randomUUID(), other.getId(), 1_000L, List.of(HASH_A));
            photo.markUploaded(photoNow.getId(), 1_000L);
            other.markUploaded(otherNow.getId(), 1_000L);
            given(findFilePort.lockActiveByNamespaceIdAndPathAndNames(any(), eq("/사진"), any())).willReturn(List.of(photo, other));
            given(findFileVersionsPort.findAllByIds(any())).willReturn(List.of(photoNow, otherNow));

            List<CommitResult> results = commitFileUploadService.commit(same);

            assertThat(results).extracting(CommitResult::version).containsExactly(photoNow, otherNow);
            then(saveFileVersionPort).shouldHaveNoInteractions();
            then(updateNamespaceUsagePort).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("잠그기 전에 정리 작업이 블록을 지웠으면 파일마다 따로 commit해, 그 블록을 쓰는 파일만 needBlocks로 답한다")
        void fallsBackToOneByOneWhenABlockWasSwept() {
            givenGroupSpots();
            given(lockCommittedBlocksPort.lockCommittedBlocks(eq(ownerId), anyCollection())).willReturn(Map.of(HASH_A, 1_000));

            List<CommitResult> results = commitFileUploadService.commit(group);

            assertThat(results.get(0).version()).isNotNull();
            assertThat(results.get(1).version()).isNotNull();
            assertThat(results.get(2).needBlocks()).containsExactly(HASH_B);
            then(saveFileVersionPort).should(never()).saveFileVersions(any());
        }

        @Test
        @DisplayName("묶음이 교착으로 끊기면 파일마다 따로 commit한다")
        void fallsBackToOneByOneOnALockCycle() {
            givenGroupSpots();
            willThrow(new CannotAcquireLockException("deadlock")).given(saveFileVersionPort).saveFileVersions(any());

            List<CommitResult> results = commitFileUploadService.commit(group);

            assertThat(results).allSatisfy(r -> assertThat(r.version()).isNotNull());
            then(saveFileVersionPort).should(times(3)).saveFileVersion(any());
        }
    }

    private static File withNewId(File f) {
        return File.withId(new FileId(UUID.randomUUID()), new NamespaceId(f.getNamespaceId()), f.getName(),
                f.getPath(), new FileOwnerId(f.getOwnerId()), null, null, f.getStatus(),
                f.isDirectory());
    }
}

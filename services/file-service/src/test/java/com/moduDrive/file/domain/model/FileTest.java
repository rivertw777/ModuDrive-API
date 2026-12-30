package com.moduDrive.file.domain.model;

import com.moduDrive.common.core.exception.InvalidValueException;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.File.FileName;
import com.moduDrive.file.domain.model.File.FileOwnerId;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.text.Normalizer;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileTest {

    @Nested
    @DisplayName("파일/디렉토리 이름을 만들 때")
    class WhenCreatingAFileName {

        @Test
        void acceptsAnOrdinaryNameWithDotsInIt() {
            // 점 하나는 거절하지만 이름 속의 점은 허용한다
            FileName name = new FileName("report.v2.pdf");

            assertThat(name.value()).isEqualTo("report.v2.pdf");
        }

        @Test
        @DisplayName("경로 구분자나 특수 경로 세그먼트가 들어가면 거부한다")
        void rejectsPathSeparatorsAndSpecialSegments() {
            for (String invalid : new String[]{"a/b", "a\\b", ".", "..", "", "   "}) {
                assertThatThrownBy(() -> new FileName(invalid))
                        .as("name '%s' should be rejected", invalid)
                        .isInstanceOf(InvalidValueException.class);
            }
        }

        @Test
        void rejectsNull() {
            assertThatThrownBy(() -> new FileName(null))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        @DisplayName("macOS의 분해된(NFD) 한글 이름과 경로를 조합형(NFC)으로 바꾼다")
        void composesDecomposedHangul() {
            String nfd = "보고서.pdf"; // macOS가 보내는 분해된 형태다

            assertThat(new FileName(nfd).value()).isEqualTo("보고서.pdf");
            assertThat(new File.FilePath("/" + nfd).value()).isEqualTo("/보고서.pdf");
        }
    }

    @Nested
    @DisplayName("옮길 위치를 확인할 때")
    class WhenCheckingAMoveTarget {

        private File at(boolean directory) {
            return File.withId(new FileId(UUID.randomUUID()), new NamespaceId(UUID.randomUUID()), "a", "/docs",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.UPLOADED, directory);
        }

        @Test
        @DisplayName("폴더는 자기 자신과 자기 하위로 옮길 수 없다")
        void rejectsItselfAndItsDescendants() {
            assertThat(at(true).canMoveTo(new FilePath("/docs/a"))).isFalse();
            assertThat(at(true).canMoveTo(new FilePath("/docs/a/b"))).isFalse();
        }

        @Test
        @DisplayName("이름의 앞부분만 같은 형제 폴더로는 옮길 수 있다")
        void acceptsSiblingWithOverlappingPrefix() {
            assertThat(at(true).canMoveTo(new FilePath("/docs/ab"))).isTrue();
            assertThat(at(true).canMoveTo(new FilePath("/"))).isTrue();
        }

        @Test
        void acceptsAnyTargetForAFile() {
            assertThat(at(false).canMoveTo(new FilePath("/docs/a"))).isTrue();
        }
    }

    @Nested
    @DisplayName("분해된(NFD) 한글 이름으로 저장된 폴더를 옮길 때")
    class WhenMovingAFolderStoredDecomposed {

        @Test
        @DisplayName("조합형(NFC)으로 받은 자기 자신과 하위 경로를 막는다")
        void refusesItselfAndItsDescendants() {
            String stored = Normalizer.normalize("보고서", Normalizer.Form.NFD);
            File folder = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(UUID.randomUUID()), stored, "/",
                    new FileOwnerId(UUID.randomUUID()), null, null, FileStatus.UPLOADED, true);

            assertThat(folder.canMoveTo(new FilePath("/보고서"))).isFalse();
            assertThat(folder.canMoveTo(new FilePath("/보고서/하위"))).isFalse();
            assertThat(folder.canMoveTo(new FilePath("/다른 폴더"))).isTrue();
        }
    }

    @Nested
    @DisplayName("경로를 다룰 때")
    class WhenHandlingAPath {

        @Test
        @DisplayName("루트 아래와 폴더 아래 자식 경로를 만든다")
        void joinsAChildPath() {
            assertThat(FilePath.child("/", "a")).isEqualTo("/a");
            assertThat(FilePath.child("/a/b", "c")).isEqualTo("/a/b/c");
        }

        @Test
        void acceptsCanonicalPaths() {
            for (String canonical : new String[]{"/", "/a", "/a/b.txt"}) {
                assertThat(FilePath.isCanonical(canonical)).as(canonical).isTrue();
            }
        }

        @Test
        @DisplayName("빈 세그먼트, 끝 슬래시, 상대 경로, 특수 세그먼트는 정규 경로가 아니다")
        void rejectsNonCanonicalPaths() {
            for (String invalid : new String[]{"", "a", "//a", "/a/", "/a//b", "/a/..", "/./a", null}) {
                assertThat(FilePath.isCanonical(invalid)).as("path '%s'", invalid).isFalse();
            }
        }
    }

    @Nested
    @DisplayName("이름 충돌로 번호를 붙일 때")
    class WhenNumberingAConflictingName {

        @Test
        void putsTheNumberBeforeAFileExtension() {
            assertThat(new FileName("report.v2.pdf").numbered(1, false).value()).isEqualTo("report.v2 (1).pdf");
        }

        @Test
        void putsTheNumberLastForAFileWithoutExtension() {
            assertThat(new FileName("README").numbered(2, false).value()).isEqualTo("README (2)");
        }

        @Test
        @DisplayName("점으로 시작하는 파일은 확장자가 아니므로 끝에 붙인다")
        void putsTheNumberLastForADotfile() {
            assertThat(new FileName(".env").numbered(1, false).value()).isEqualTo(".env (1)");
        }

        @Test
        @DisplayName("폴더는 이름에 점이 있어도 끝에 붙인다")
        void putsTheNumberLastForADirectory() {
            assertThat(new FileName("v1.2").numbered(1, true).value()).isEqualTo("v1.2 (1)");
        }
    }

    @Nested
    @DisplayName("링크 공유를 켤 때")
    class WhenEnablingLinkSharing {

        @Test
        @DisplayName("역할은 언제나 뷰어로 고정된다: 편집자 링크는 표현할 수 없다")
        void alwaysGrantsViewerOnly() {
            File file = File.create(
                    new Namespace.NamespaceId(UUID.randomUUID()),
                    new FileName("public.pdf"),
                    new File.FilePath("/"),
                    new File.FileOwnerId(UUID.randomUUID()),
                    false);

            file.enableLinkSharing();

            assertThat(file.getAccessScope()).isEqualTo(ShareScope.LINK);
            assertThat(file.getLinkRole()).isEqualTo(Role.VIEWER);
        }
    }
}

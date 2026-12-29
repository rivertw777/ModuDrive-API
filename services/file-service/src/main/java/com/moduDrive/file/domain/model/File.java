package com.moduDrive.file.domain.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.UUID;

@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class File {

    private final UUID id;
    private final UUID namespaceId;
    private String name;
    private String path;
    private final UUID ownerId;
    private UUID currentVersionId;
    private Long fileSize;
    private FileStatus status;
    private final boolean directory;
    private boolean favorite;
    private LocalDateTime updatedAt;
    private ShareScope accessScope;

    private Role linkRole;

    private LocalDateTime trashedAt;

    private LocalDateTime deletedAt;

    public static File create(FileNamespaceId namespaceId,
                              FileName name,
                              FilePath path,
                              FileOwnerId ownerId,
                              FileIsDirectory isDirectory) {
        return new File(
                null,
                namespaceId.value(),
                name.value(),
                path.value(),
                ownerId.value(),
                null,
                null,
                FileStatus.UPLOADED,
                isDirectory.value(),
                false,
                null,
                ShareScope.RESTRICTED,
                null,
                null,
                null
        );
    }

    public static File createDirectory(FileNamespaceId namespaceId,
                                       FileName name,
                                       FilePath path,
                                       FileOwnerId ownerId) {
        return new File(
                null,
                namespaceId.value(),
                name.value(),
                path.value(),
                ownerId.value(),
                null,
                0L,
                FileStatus.UPLOADED,
                true,
                false,
                null,
                ShareScope.RESTRICTED,
                null,
                null,
                null
        );
    }

    public static File withId(FileId id,
                              FileNamespaceId namespaceId,
                              FileName name,
                              FilePath path,
                              FileOwnerId ownerId,
                              FileCurrentVersionId currentVersionId,
                              FileSize fileSize,
                              FileStatus status,
                              FileIsDirectory isDirectory) {
        return new File(
                id.value(),
                namespaceId.value(),
                name.value(),
                path.value(),
                ownerId.value(),
                currentVersionId != null ? currentVersionId.value() : null,
                fileSize != null ? fileSize.value() : null,
                status,
                isDirectory.value(),
                false,
                null,
                ShareScope.RESTRICTED,
                null,
                null,
                null
        );
    }

    public void markUploaded(UUID versionId, Long size) {
        this.status = FileStatus.UPLOADED;
        this.currentVersionId = versionId;
        this.fileSize = size;
    }

    /** 하위 항목은 같은 {@code trashedAt}을 써야 {@code DirectoryCascader.purge}가 찾는다 */
    public void softDelete(LocalDateTime trashedAt) {
        this.status = FileStatus.TRASHED;
        this.trashedAt = trashedAt;
    }

    public void restore() {
        this.status = FileStatus.UPLOADED;
        this.trashedAt = null;
    }

    public boolean isRemoved() {
        return FileStatus.REMOVED.contains(status);
    }

    public void rename(FileName name) {
        this.name = name.value();
    }

    public void move(FilePath path) {
        this.path = path.value();
    }

    public String fullPath() {
        return FilePath.child(path, name);
    }

    public void markFavorite(boolean favorite) {
        this.favorite = favorite;
    }

    public void markUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public void markTrashedAt(LocalDateTime trashedAt) {
        this.trashedAt = trashedAt;
    }

    public void markDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }

    /** 링크는 가진 사람이면 누구나 쓰므로 VIEWER만 준다 */
    public void enableLinkSharing() {
        this.accessScope = ShareScope.LINK;
        this.linkRole = Role.VIEWER;
    }

    public void disableLinkSharing() {
        this.accessScope = ShareScope.RESTRICTED;
        this.linkRole = null;
    }

    /** macOS는 한글 이름을 분해된 형태(NFD)로 보낸다 */
    public static String nfc(String value) {
        return value == null ? null : Normalizer.normalize(value, Normalizer.Form.NFC);
    }

    public record FileId(UUID value) {}
    public record FileNamespaceId(UUID value) {}
    public record FileName(String value) {

        // 컬럼이 varchar(255)라서 DB 오류 대신 400으로 답한다
        public static final int MAX_LENGTH = 255;

        public FileName {
            if (!isValid(value)) {
                throw new IllegalArgumentException("파일/디렉토리 이름에 /, \\, ., .. 는 사용할 수 없습니다.");
            }
            value = nfc(value);
        }

        public static boolean isValid(String value) {
            return value != null && !value.isBlank()
                    && !value.contains("/") && !value.contains("\\")
                    && !value.equals(".") && !value.equals("..");
        }

        /** 폴더와 점으로 시작하는 파일은 확장자로 나누지 않고 끝에 번호를 붙인다 */
        public FileName numbered(int n, boolean directory) {
            int dot = value.lastIndexOf('.');
            return !directory && dot > 0
                    ? new FileName(value.substring(0, dot) + " (" + n + ")" + value.substring(dot))
                    : new FileName(value + " (" + n + ")");
        }
    }
    public record FilePath(String value) {

        public static final int MAX_LENGTH = FileName.MAX_LENGTH;

        public FilePath {
            value = nfc(value);
        }

        public static String child(String parent, String name) {
            return "/".equals(parent) ? "/" + name : parent + "/" + name;
        }

        /** //a나 a/를 허용하면 어느 목록에도 보이지 않는 행이 생긴다 */
        public static boolean isCanonical(String path) {
            return "/".equals(path) || (path != null && path.startsWith("/")
                    && Arrays.stream(path.substring(1).split("/", -1)).allMatch(FileName::isValid));
        }
    }
    public record FileOwnerId(UUID value) {}
    public record FileCurrentVersionId(UUID value) {}
    public record FileSize(Long value) {}
    public record FileIsDirectory(boolean value) {}
}

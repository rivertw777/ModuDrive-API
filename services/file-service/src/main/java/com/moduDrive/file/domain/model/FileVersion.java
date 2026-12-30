package com.moduDrive.file.domain.model;

import com.moduDrive.common.core.exception.InvalidValueException;
import com.moduDrive.file.domain.model.File.FileId;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

/** 4MB 블록의 SHA-256 해시를 순서대로 담으며, 블록은 소유자의 파일끼리 공유한다 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class FileVersion {

    // storage-service의 storage.block-size, WEB의 CHUNK_SIZE와 같아야 한다
    public static final int BLOCK_SIZE = 4 * 1024 * 1024;
    // WEB의 MAX_FILE_SIZE와 같아야 한다
    public static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024 * 1024;

    private final UUID id;
    private final UUID fileId;
    private final UUID ownerId;
    private final Long fileSize;
    private final UUID uploadId;
    private final List<String> hashes;

    public static FileVersion create(FileId fileId,
                                     FileVersionOwnerId ownerId,
                                     Long fileSize,
                                     FileVersionUploadId uploadId,
                                     FileVersionHashes hashes) {
        return new FileVersion(null, fileId.value(), ownerId.value(), fileSize, uploadId.value(),
                List.copyOf(hashes.value()));
    }

    public static FileVersion withId(FileVersionId id,
                                     FileId fileId,
                                     FileVersionOwnerId ownerId,
                                     Long fileSize,
                                     FileVersionUploadId uploadId,
                                     List<String> hashes) {
        return new FileVersion(id.value(), fileId.value(), ownerId.value(), fileSize, uploadId.value(),
                List.copyOf(hashes));
    }

    public static long blockCountFor(long size) {
        return (size + BLOCK_SIZE - 1) / BLOCK_SIZE;
    }

    public record FileVersionId(UUID value) {}
    public record FileVersionOwnerId(UUID value) {}
    /** 클라이언트가 업로드마다 정하며, 다시 보낸 커밋이 이미 만든 버전을 돌려받게 한다 */
    public record FileVersionUploadId(UUID value) {

        public FileVersionUploadId {
            if (value == null) {
                throw new InvalidValueException("업로드 id는 필수입니다");
            }
        }
    }
    public record FileVersionHashes(List<String> value) {

        public FileVersionHashes {
            if (value == null) {
                throw new InvalidValueException("블록 목록은 필수입니다");
            }
        }
    }
}

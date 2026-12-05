package com.moduDrive.file.domain.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

/** A version is its blocklist: the ordered SHA-256 hashes of its 4MB blocks, shared across the owner's files. */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class FileVersion {

    // Must equal storage-service's storage.block-size and WEB's CHUNK_SIZE.
    public static final int BLOCK_SIZE = 4 * 1024 * 1024;
    // Must equal WEB's MAX_FILE_SIZE.
    public static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024 * 1024;

    private final UUID id;
    private final UUID fileId;
    private final UUID ownerId;
    private final Long fileSize;
    private final UUID uploadId;
    private final List<String> hashes;

    public static FileVersion create(FileVersionFileId fileId,
                                     FileVersionOwnerId ownerId,
                                     FileVersionFileSize fileSize,
                                     FileVersionUploadId uploadId,
                                     FileVersionHashes hashes) {
        return new FileVersion(null, fileId.value(), ownerId.value(), fileSize.value(), uploadId.value(),
                List.copyOf(hashes.value()));
    }

    public static FileVersion withId(FileVersionId id,
                                     FileVersionFileId fileId,
                                     FileVersionOwnerId ownerId,
                                     FileVersionFileSize fileSize,
                                     FileVersionUploadId uploadId,
                                     FileVersionHashes hashes) {
        return new FileVersion(id.value(), fileId.value(), ownerId.value(), fileSize.value(), uploadId.value(),
                List.copyOf(hashes.value()));
    }

    public static long blockCountFor(long size) {
        return (size + BLOCK_SIZE - 1) / BLOCK_SIZE;
    }

    public record FileVersionId(UUID value) {}
    public record FileVersionFileId(UUID value) {}
    public record FileVersionOwnerId(UUID value) {}
    public record FileVersionFileSize(Long value) {}
    /** Client-picked per upload, so a resent commit gets back the version it already made. */
    public record FileVersionUploadId(UUID value) {}
    public record FileVersionHashes(List<String> value) {}
}

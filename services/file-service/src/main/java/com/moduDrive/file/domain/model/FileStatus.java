package com.moduDrive.file.domain.model;

import java.util.Set;

public enum FileStatus {
    UPLOADED,

    TRASHED,
    /** 영구 삭제된 뒤 남는 tombstone이다 */
    DELETED;

    public static final Set<FileStatus> REMOVED = Set.of(TRASHED, DELETED);
}

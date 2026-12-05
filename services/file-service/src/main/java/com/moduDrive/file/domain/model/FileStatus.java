package com.moduDrive.file.domain.model;

import java.util.Set;

public enum FileStatus {
    UPLOADED,

    TRASHED,
    /** A tombstone row. */
    DELETED;

    public static final Set<FileStatus> REMOVED = Set.of(TRASHED, DELETED);
}

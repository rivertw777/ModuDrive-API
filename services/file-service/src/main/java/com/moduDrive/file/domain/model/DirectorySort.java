package com.moduDrive.file.domain.model;

/** Each value must map to a non-null column. No size sort: {@code file_size} can be null. */
public enum DirectorySort {

    NAME_ASC,
    NAME_DESC,
    MODIFIED_ASC,
    MODIFIED_DESC;

    /** An unknown field falls back to name. */
    public static DirectorySort from(String field, String direction) {
        boolean desc = "desc".equalsIgnoreCase(direction);
        return switch (field == null ? "name" : field.toLowerCase()) {
            case "date", "modified", "updatedat" -> desc ? MODIFIED_DESC : MODIFIED_ASC;
            default -> desc ? NAME_DESC : NAME_ASC;
        };
    }
}

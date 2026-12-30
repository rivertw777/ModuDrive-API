package com.moduDrive.file.domain.model;

/** {@code file_size}는 null일 수 있어 크기 정렬을 두지 않는다 */
public enum DirectorySort {

    NAME_ASC,
    NAME_DESC,
    MODIFIED_ASC,
    MODIFIED_DESC;

    /** 모르는 필드는 이름순으로 본다 */
    public static DirectorySort from(String field, String direction) {
        boolean desc = "desc".equalsIgnoreCase(direction);
        return switch (field == null ? "name" : field.toLowerCase()) {
            case "date", "modified", "updatedat" -> desc ? MODIFIED_DESC : MODIFIED_ASC;
            default -> desc ? NAME_DESC : NAME_ASC;
        };
    }
}

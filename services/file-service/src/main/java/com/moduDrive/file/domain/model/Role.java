package com.moduDrive.file.domain.model;

import java.util.Set;

/** OWNER 역할은 없으며 소유자는 {@code file.owner_id}로 확인한다 */
public enum Role {

    VIEWER(Set.of(Permission.READ, Permission.DOWNLOAD)),
    EDITOR(Set.of(Permission.READ, Permission.DOWNLOAD, Permission.RENAME));

    private final Set<Permission> permissions;

    Role(Set<Permission> permissions) {
        this.permissions = permissions;
    }

    public Set<Permission> permissions() {
        return permissions;
    }
}

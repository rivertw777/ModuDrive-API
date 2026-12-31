package com.moduDrive.file.adapter.out.persistence;

import com.moduDrive.common.infrastructure.jpa.audit.BaseTimeEntity;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.model.ShareScope;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
// 휴지통 파일이 이전 이름을 막지 않도록 active_slot_name은 휴지통에서 NULL이 된다
@Table(name = "file", uniqueConstraints = {
        @UniqueConstraint(name = "uk_file_namespace_path_active_name", columnNames = {"namespace_id", "path", "active_slot_name"})
}, indexes = {

        @Index(name = "ix_file_status_trashed_at", columnList = "status, trashed_at")
})
@Entity
// 이름 변경이나 이동이 동시 커밋이 바꾼 현재 버전을 되돌려 쓰지 않게 한다
@DynamicUpdate
class FileJpaEntity extends BaseTimeEntity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID namespaceId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String path;

    @Column(nullable = false)
    private UUID ownerId;

    private UUID currentVersionId;

    private Long fileSize;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FileStatus status;

    @Column(name = "is_directory", nullable = false)
    private boolean directory;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ShareScope accessScope;

    @Enumerated(EnumType.STRING)
    private Role linkRole;

    @Column(name = "active_slot_name")
    private String activeSlotName;

    private LocalDateTime trashedAt;

    private UUID trashRootId;

    FileJpaEntity(UUID namespaceId, String name, String path, UUID ownerId, FileStatus status, boolean directory) {
        this.namespaceId = namespaceId;
        this.name = name;
        this.path = path;
        this.ownerId = ownerId;
        this.status = status;
        this.directory = directory;
        this.accessScope = ShareScope.RESTRICTED;
        this.activeSlotName = activeSlotName(name, status);
    }

    void applyChanges(String name, String path, UUID currentVersionId, Long fileSize, FileStatus status,
                      ShareScope accessScope, Role linkRole, LocalDateTime trashedAt, UUID trashRootId) {
        this.name = name;
        this.path = path;
        this.currentVersionId = currentVersionId;
        this.fileSize = fileSize;
        this.status = status;
        this.accessScope = accessScope;
        this.linkRole = linkRole;
        this.trashedAt = trashedAt;
        this.trashRootId = trashRootId;
        this.activeSlotName = activeSlotName(name, status);
    }

    private static String activeSlotName(String name, FileStatus status) {
        return FileStatus.REMOVED.contains(status) ? null : name;
    }
}

package com.moduDrive.file.domain.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class FileShare {

    private final UUID id;
    private final UUID fileId;
    private final UUID ownerId;
    /** 회원이 초대를 받을 때까지 null이다 */
    private UUID sharedWithUserId;
    private Role role;
    /** 메일로 보낸 링크가 계속 열리도록 {@link #claim} 뒤에도 남긴다 */
    private UUID token;

    private String granteeEmail;

    private LocalDateTime createdAt;

    public static FileShare create(FileShareFileId fileId,
                                   FileShareOwnerId ownerId,
                                   FileShareSharedWithUserId sharedWithUserId,
                                   FileShareRole role) {
        return new FileShare(null, fileId.value(), ownerId.value(), sharedWithUserId.value(), role.value(),
                null, null, null);
    }

    public static FileShare createPending(FileShareFileId fileId,
                                          FileShareOwnerId ownerId,
                                          FileShareGranteeEmail granteeEmail,
                                          FileShareRole role) {
        return new FileShare(null, fileId.value(), ownerId.value(), null, role.value(),
                UUID.randomUUID(), granteeEmail.value(), null);
    }

    public static FileShare withId(FileShareId id,
                                   FileShareFileId fileId,
                                   FileShareOwnerId ownerId,
                                   FileShareSharedWithUserId sharedWithUserId,
                                   FileShareRole role) {
        return new FileShare(id.value(), fileId.value(), ownerId.value(), sharedWithUserId.value(), role.value(),
                null, null, null);
    }

    public static FileShare withId(FileShareId id,
                                   FileShareFileId fileId,
                                   FileShareOwnerId ownerId,
                                   FileShareSharedWithUserId sharedWithUserId,
                                   FileShareRole role,
                                   LocalDateTime createdAt) {
        return new FileShare(id.value(), fileId.value(), ownerId.value(), sharedWithUserId.value(), role.value(),
                null, null, createdAt);
    }

    public static FileShare withId(FileShareId id,
                            FileShareFileId fileId,
                            FileShareOwnerId ownerId,
                            FileShareSharedWithUserId sharedWithUserId,
                            FileShareRole role,
                            UUID token,
                            String granteeEmail,
                            LocalDateTime createdAt) {
        return new FileShare(id.value(), fileId.value(), ownerId.value(),
                sharedWithUserId != null ? sharedWithUserId.value() : null, role.value(), token, granteeEmail, createdAt);
    }

    public void changeRole(FileShareRole role) {
        this.role = role.value();
    }

    public void claim(UUID memberId) {
        this.sharedWithUserId = memberId;
        this.granteeEmail = null;
    }

    public record FileShareId(UUID value) {}
    public record FileShareFileId(UUID value) {}
    public record FileShareOwnerId(UUID value) {}
    public record FileShareSharedWithUserId(UUID value) {}
    public record FileShareGranteeEmail(String value) {}
    public record FileShareRole(Role value) {}
}

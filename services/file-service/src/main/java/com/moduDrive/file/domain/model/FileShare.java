package com.moduDrive.file.domain.model;

import com.moduDrive.common.core.exception.InvalidValueException;
import com.moduDrive.file.domain.model.File.FileId;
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
    private UUID granteeId;
    private Role role;
    /** 메일로 보낸 링크가 계속 열리도록 {@link #claim} 뒤에도 남긴다 */
    private UUID token;

    private String granteeEmail;

    private LocalDateTime createdAt;

    public static FileShare create(FileId fileId,
                                   FileShareOwnerId ownerId,
                                   FileShareGranteeId granteeId,
                                   FileShareRole role) {
        return new FileShare(null, fileId.value(), ownerId.value(), granteeId.value(), role.value(),
                null, null, null);
    }

    public static FileShare createPending(FileId fileId,
                                          FileShareOwnerId ownerId,
                                          FileShareGranteeEmail granteeEmail,
                                          FileShareRole role) {
        return new FileShare(null, fileId.value(), ownerId.value(), null, role.value(),
                UUID.randomUUID(), granteeEmail.value(), null);
    }

    public static FileShare withId(FileShareId id,
                                   FileId fileId,
                                   FileShareOwnerId ownerId,
                                   FileShareGranteeId granteeId,
                                   Role role,
                                   FileShareToken token,
                                   String granteeEmail,
                                   LocalDateTime createdAt) {
        return new FileShare(id.value(), fileId.value(), ownerId.value(),
                granteeId != null ? granteeId.value() : null, role,
                token != null ? token.value() : null,
                granteeEmail, createdAt);
    }

    public void changeRole(FileShareRole role) {
        this.role = role.value();
    }

    public void claim(UUID memberId) {
        this.granteeId = memberId;
        this.granteeEmail = null;
    }

    public record FileShareId(UUID value) {

        public FileShareId {
            if (value == null) {
                throw new InvalidValueException("공유 id는 필수입니다");
            }
        }
    }
    public record FileShareOwnerId(UUID value) {}
    public record FileShareGranteeId(UUID value) {}
    public record FileShareToken(UUID value) {}
    public record FileShareGranteeEmail(String value) {

        public FileShareGranteeEmail {
            if (value == null || value.isBlank()) {
                throw new InvalidValueException("이메일은 필수입니다");
            }
        }
    }
    public record FileShareRole(Role value) {

        public FileShareRole {
            if (value == null) {
                throw new InvalidValueException("권한은 필수입니다");
            }
        }
    }
}

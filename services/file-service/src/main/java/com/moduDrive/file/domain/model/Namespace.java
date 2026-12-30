package com.moduDrive.file.domain.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.UUID;

@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Namespace {

    private final UUID id;
    private final UUID userId;
    private final String rootPath;
    private final long quotaBytes;
    /** 휴지통을 포함한 참고 값이며 실제 한도는 조건부 UPDATE가 막는다 */
    private final long usedBytes;

    public static Namespace create(NamespaceUserId userId, long quotaBytes) {
        return new Namespace(
                null,
                userId.value(),
                "/" + userId.value(),
                quotaBytes,
                0L
        );
    }

    public static Namespace withId(NamespaceId id, NamespaceUserId userId, String rootPath,
                                   long quotaBytes, long usedBytes) {
        return new Namespace(id.value(), userId.value(), rootPath, quotaBytes, usedBytes);
    }

    public record NamespaceId(UUID value) {}
    public record NamespaceUserId(UUID value) {}
}

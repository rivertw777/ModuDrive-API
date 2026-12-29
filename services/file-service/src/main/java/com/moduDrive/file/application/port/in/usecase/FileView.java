package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.Role;

import java.time.LocalDateTime;

/** 호출자가 소유자면 공유 관련 필드는 null이다 */
public record FileView(
        File file,
        Role callerRole,
        String sharedByName,
        String sharedByEmail,
        LocalDateTime sharedAt,
        LocalDateTime accessedAt,
        LocalDateTime favoritedAt
) {

    public static FileView owned(File file) {
        return new FileView(file, null, null, null, null, null, null);
    }

    public static FileView shared(File file, Role callerRole) {
        return new FileView(file, callerRole, null, null, null, null, null);
    }

    public FileView withAccessedAt(LocalDateTime accessedAt) {
        return new FileView(file, callerRole, sharedByName, sharedByEmail, sharedAt, accessedAt, favoritedAt);
    }

    public FileView withFavoritedAt(LocalDateTime favoritedAt) {
        return new FileView(file, callerRole, sharedByName, sharedByEmail, sharedAt, accessedAt, favoritedAt);
    }
}

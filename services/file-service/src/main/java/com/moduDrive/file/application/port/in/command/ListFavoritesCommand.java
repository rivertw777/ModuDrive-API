package com.moduDrive.file.application.port.in.command;

import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import lombok.Getter;

import java.util.UUID;

@Getter
public class ListFavoritesCommand {

    private final NamespaceUserId userId;
    private final String cursor;
    private final int limit;

    public ListFavoritesCommand(UUID userId, String cursor, int limit) {
        this.userId = new NamespaceUserId(userId);
        this.cursor = cursor;
        this.limit = ListDirectoryCommand.clampLimit(limit);
    }
}

package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.ListFavoritesCommand;


public interface ListFavoritesUseCase {

    CursorPage<FileView> listFavorites(ListFavoritesCommand command);
}

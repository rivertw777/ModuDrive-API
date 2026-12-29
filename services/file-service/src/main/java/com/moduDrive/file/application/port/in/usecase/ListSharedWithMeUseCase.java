package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.ListSharedWithMeCommand;


public interface ListSharedWithMeUseCase {

    CursorPage<FileView> listSharedWithMe(ListSharedWithMeCommand command);
}

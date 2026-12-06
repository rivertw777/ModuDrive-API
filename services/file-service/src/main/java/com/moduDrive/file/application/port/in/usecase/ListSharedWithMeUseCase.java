package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.ListSharedWithMeCommand;

import java.util.List;

public interface ListSharedWithMeUseCase {

    List<FileView> listSharedWithMe(ListSharedWithMeCommand command);
}

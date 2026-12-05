package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.ListSharedDirectoryCommand;

import java.util.List;

public interface ListSharedDirectoryUseCase {

    List<FileView> listSharedDirectory(ListSharedDirectoryCommand command);
}

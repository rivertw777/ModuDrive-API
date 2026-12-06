package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.ListPublicDirectoryCommand;
import com.moduDrive.file.domain.model.File;

import java.util.List;

public interface ListPublicDirectoryUseCase {

    List<File> listPublicDirectory(ListPublicDirectoryCommand command);
}

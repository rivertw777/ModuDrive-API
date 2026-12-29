package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.ShareFileCommand;
import com.moduDrive.file.domain.model.FileShare;

import java.util.Optional;

public interface ShareFileUseCase {

    /** 비회원 초대면 비어 있다 */
    Optional<FileShare> shareFile(ShareFileCommand command);
}

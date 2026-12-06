package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.UploadBatchCommand;

import java.util.List;
import java.util.UUID;

public interface UploadBatchUseCase {

    /** Parents before children, including intermediate folders. Creates nothing. */
    List<UploadedItem> uploadBatch(UploadBatchCommand command);

    record UploadedItem(String relativePath, UUID fileId, String name, String path,
                        boolean directory, boolean replaced) {}
}

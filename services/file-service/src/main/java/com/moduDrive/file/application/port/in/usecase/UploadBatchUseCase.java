package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.application.port.in.command.UploadBatchCommand;

import java.util.List;
import java.util.UUID;

public interface UploadBatchUseCase {

    /** 중간 폴더까지 포함해 부모를 먼저 담으며 아무것도 만들지 않는다 */
    List<UploadedItem> uploadBatch(UploadBatchCommand command);

    record UploadedItem(String relativePath, UUID fileId, String name, String path,
                        boolean directory, boolean replaced) {}
}

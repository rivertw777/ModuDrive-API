package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.FileShare.FileShareId;

import java.util.Collection;

public interface DeleteFileSharePort {

    void deleteFileShares(Collection<FileShareId> shareIds);
}

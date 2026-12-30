package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.GetStorageUsageCommand;
import com.moduDrive.file.application.port.in.usecase.GetStorageUsageUseCase;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.domain.model.Namespace;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
class GetStorageUsageService implements GetStorageUsageUseCase {

    private final FindNamespacePort findNamespacePort;

    @Transactional(readOnly = true)
    @Override
    public StorageUsage getStorageUsage(GetStorageUsageCommand command) {
        Namespace namespace = findNamespacePort.findByUserId(new NamespaceUserId(command.getCallerId().value()))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));
        return new StorageUsage(namespace.getUsedBytes(), namespace.getQuotaBytes());
    }
}

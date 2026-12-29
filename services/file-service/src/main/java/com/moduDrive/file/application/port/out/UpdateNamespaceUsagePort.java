package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.Namespace.NamespaceId;

public interface UpdateNamespaceUsagePort {

    /** 한도를 넘으면 false다. namespace 행을 잠그므로 트랜잭션의 마지막에 호출한다. */
    boolean addUsedBytes(NamespaceId namespaceId, long delta);
}

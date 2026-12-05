package com.moduDrive.file.application.port.out;

import com.moduDrive.file.domain.model.Namespace.NamespaceId;

public interface UpdateNamespaceUsagePort {

    /** False if it would exceed the quota. Locks the namespace row, so call it last in a transaction. */
    boolean addUsedBytes(NamespaceId namespaceId, long delta);
}

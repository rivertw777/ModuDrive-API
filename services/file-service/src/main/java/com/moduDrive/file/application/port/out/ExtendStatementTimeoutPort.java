package com.moduDrive.file.application.port.out;

public interface ExtendStatementTimeoutPort {

    /** Lifts the statement timeout for the current transaction, for folder cascades. */
    void extendStatementTimeout();
}

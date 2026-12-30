package com.moduDrive.file.application.port.out;

public interface ExtendStatementTimeoutPort {

    /** 현재 트랜잭션에만 적용된다 */
    void extendStatementTimeout();
}

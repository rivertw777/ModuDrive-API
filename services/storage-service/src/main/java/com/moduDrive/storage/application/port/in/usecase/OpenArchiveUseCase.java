package com.moduDrive.storage.application.port.in.usecase;

import java.io.IOException;
import java.io.OutputStream;

public interface OpenArchiveUseCase {

    /** 바이트를 쓰기 전에 실패해야 오류로 답할 수 있다. 파일 하나만 고르면 압축하지 않는다. */
    Archive open(String token);

    record Archive(String fileName, String contentType, Long contentLength, Writer writer) {}

    @FunctionalInterface
    interface Writer {
        void writeTo(OutputStream out) throws IOException;
    }
}

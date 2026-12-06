package com.moduDrive.storage.application.port.in.usecase;

import java.io.IOException;
import java.io.OutputStream;

public interface OpenArchiveUseCase {

    /** Fails here, before any byte is written, wherever it can. A single picked file isn't zipped. */
    Archive open(String token);

    record Archive(String fileName, String contentType, Long contentLength, Writer writer) {}

    @FunctionalInterface
    interface Writer {
        void writeTo(OutputStream out) throws IOException;
    }
}

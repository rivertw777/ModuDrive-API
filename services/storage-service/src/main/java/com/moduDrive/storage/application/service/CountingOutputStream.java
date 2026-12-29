package com.moduDrive.storage.application.service;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** {@code StreamingResponseBody}가 한 스레드에서만 쓰므로 동기화하지 않는다 */
final class CountingOutputStream extends FilterOutputStream {

    private long count;

    CountingOutputStream(OutputStream out) {
        super(out);
    }

    @Override
    public void write(int b) throws IOException {
        try {
            out.write(b);
        } finally {
            count++;
        }
    }

    @Override
    public void write(byte[] b, int off, int len) throws IOException {
        // FilterOutputStream의 기본 구현은 한 바이트씩 쓴다
        try {
            out.write(b, off, len);
        } finally {
            count += len;
        }
    }

    long count() {
        return count;
    }
}

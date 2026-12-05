package com.moduDrive.storage.application.port.in.usecase;

public record RangeContent(byte[] data, long start, long totalLength) {
}

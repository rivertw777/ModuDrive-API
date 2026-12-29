package com.moduDrive.file.application.port.in.usecase;

import java.util.List;

/** {@code nextCursor} is opaque, and null on the last page. */
public record CursorPage<T>(List<T> content, String nextCursor) {
}

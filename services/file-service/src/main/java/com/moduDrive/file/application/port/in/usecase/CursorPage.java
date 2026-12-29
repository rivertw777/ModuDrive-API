package com.moduDrive.file.application.port.in.usecase;

import java.util.List;

/** 마지막 페이지면 {@code nextCursor}가 null이다 */
public record CursorPage<T>(List<T> content, String nextCursor) {
}

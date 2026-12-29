package com.moduDrive.file.adapter.in.web.dto;

import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.application.port.in.usecase.FileView;

import java.util.List;

public record FilePageResponse(List<FileResponse> content, String nextCursor, boolean hasNext) {

    public static FilePageResponse from(CursorPage<FileView> page) {
        return new FilePageResponse(
                page.content().stream().map(FileResponse::from).toList(),
                page.nextCursor(),
                page.nextCursor() != null);
    }
}

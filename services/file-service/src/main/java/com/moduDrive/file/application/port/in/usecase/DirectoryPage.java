package com.moduDrive.file.application.port.in.usecase;

import com.moduDrive.file.domain.model.File;

import java.util.List;

public record DirectoryPage(List<File> content, String nextCursor, boolean hasNext) {
}

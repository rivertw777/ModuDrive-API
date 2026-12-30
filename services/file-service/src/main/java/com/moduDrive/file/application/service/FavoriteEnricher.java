package com.moduDrive.file.application.service;

import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.MemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class FavoriteEnricher {

    private final FileFavoritePort fileFavoritePort;

    List<File> withFavorites(CallerId callerId, List<File> files) {
        if (files.isEmpty()) {
            return files;
        }
        Set<UUID> starred = fileFavoritePort.favoriteFileIdsAmong(
                callerId.value(), files.stream().map(File::getId).toList());
        files.forEach(file -> file.markFavorite(starred.contains(file.getId())));
        return files;
    }

    File withFavorite(CallerId callerId, File file) {
        file.markFavorite(fileFavoritePort.isFavorite(new MemberId(callerId.value()), new FileId(file.getId())));
        return file;
    }
}

package com.moduDrive.file.application.service;

import com.moduDrive.common.core.annotation.UseCase;
import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.file.application.port.in.command.ListFavoritesCommand;
import com.moduDrive.file.application.port.in.usecase.CursorPage;
import com.moduDrive.file.application.port.in.usecase.FileView;
import com.moduDrive.file.application.port.in.usecase.ListFavoritesUseCase;
import com.moduDrive.file.application.port.out.FileFavoritePort.FavoriteEntry;
import com.moduDrive.file.application.port.out.FileFavoritePort;
import com.moduDrive.file.application.port.out.FindFilePort;
import com.moduDrive.file.application.port.out.FindNamespacePort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.FileId;
import com.moduDrive.file.domain.model.Namespace.NamespaceUserId;
import com.moduDrive.file.domain.model.Role;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.exception.FileExceptionCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@UseCase
@RequiredArgsConstructor
class ListFavoritesService implements ListFavoritesUseCase {

    private final FindNamespacePort findNamespacePort;
    private final FindFilePort findFilePort;
    private final FileFavoritePort fileFavoritePort;
    private final FileAccessGuard fileAccessGuard;

    @Transactional(readOnly = true)
    @Override
    public CursorPage<FileView> listFavorites(ListFavoritesCommand command) {
        UUID callerId = command.getCallerId().value();
        findNamespacePort.findByUserId(new NamespaceUserId(command.getCallerId().value()))
                .orElseThrow(() -> new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND));

        List<FileView> views;
        String cursor = command.getCursor();
        // 접근할 수 없는 항목을 뺀 빈 페이지는 목록의 끝으로 보이므로 계속 읽는다
        do {
            CursorPage<FavoriteEntry> page = fileFavoritePort.findFavoritesPage(
                    callerId, cursor, command.getLimit().value());
            views = reachableViews(page.content(), command.getCallerId());
            cursor = page.nextCursor();
        } while (views.isEmpty() && cursor != null);
        return new CursorPage<>(views, cursor);
    }

    private List<FileView> reachableViews(List<FavoriteEntry> favorites, CallerId callerId) {
        Map<UUID, File> files = findFilePort
                .findFilesByIds(favorites.stream().map(entry -> new FileId(entry.fileId())).toList())
                .stream()
                .filter(file -> !file.isRemoved())
                .collect(Collectors.toMap(File::getId, file -> file));
        // 공유가 해제돼도 즐겨찾기는 남으므로 권한을 다시 확인한다
        Map<UUID, Role> roles = fileAccessGuard.effectiveRoles(files.values(), callerId);

        return favorites.stream()
                .filter(entry -> files.containsKey(entry.fileId()))
                .filter(entry -> files.get(entry.fileId()).getOwnerId().equals(callerId.value()) || roles.containsKey(entry.fileId()))
                .map(entry -> {
                    File file = files.get(entry.fileId());
                    file.markFavorite(true);
                    FileView view = file.getOwnerId().equals(callerId.value())
                            ? FileView.owned(file)
                            : FileView.shared(file, roles.get(file.getId()));
                    return view.withFavoritedAt(entry.favoritedAt());
                })
                .toList();
    }
}

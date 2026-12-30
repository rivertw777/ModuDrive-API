package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.FilePageResponse;
import com.moduDrive.file.application.port.in.command.ListFavoritesCommand;
import com.moduDrive.file.application.port.in.usecase.ListFavoritesUseCase;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.PageLimit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@WebAdapter
@RestController
@RequiredArgsConstructor
class ListFavoritesController {

    private final ListFavoritesUseCase listFavoritesUseCase;

    @GetMapping("/api/v1/files/favorites")
    public ApiResponse<FilePageResponse> listFavorites(
            @RequestHeader("X_USER_ID") UUID callerId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "100") int size) {
        var command = new ListFavoritesCommand(new CallerId(callerId), cursor, new PageLimit(size));
        return ApiResponse.success(FilePageResponse.from(listFavoritesUseCase.listFavorites(command)));
    }
}

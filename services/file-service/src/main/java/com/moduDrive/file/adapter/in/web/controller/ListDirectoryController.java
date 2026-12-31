package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.file.adapter.in.web.dto.DirectoryPageResponse;
import com.moduDrive.file.application.port.in.command.ListDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.ListDirectoryUseCase;
import com.moduDrive.file.domain.model.DirectorySort;
import com.moduDrive.file.domain.model.File.FilePath;
import com.moduDrive.file.domain.vo.CallerId;
import com.moduDrive.file.domain.vo.PageLimit;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@WebAdapter
@RestController
@RequiredArgsConstructor
class ListDirectoryController {

    private final ListDirectoryUseCase listDirectoryUseCase;

    @GetMapping("/api/v1/directories")
    public ApiResponse<DirectoryPageResponse> listDirectory(
            @RequestHeader("X_USER_ID") UUID callerId,
            @RequestParam @NotBlank String path,
            @RequestParam(defaultValue = "name") String sort,
            @RequestParam(defaultValue = "asc") String direction,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "100") int size) {
        var command = new ListDirectoryCommand(
                new CallerId(callerId), new FilePath(path), DirectorySort.from(sort, direction), cursor,
                new PageLimit(size));
        return ApiResponse.success(DirectoryPageResponse.from(listDirectoryUseCase.listDirectory(command)));
    }
}

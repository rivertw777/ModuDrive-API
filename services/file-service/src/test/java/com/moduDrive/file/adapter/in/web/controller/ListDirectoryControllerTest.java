package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.core.web.GlobalExceptionHandler;
import com.moduDrive.file.application.port.in.command.ListDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.DirectoryPage;
import com.moduDrive.file.application.port.in.usecase.ListDirectoryUseCase;
import com.moduDrive.file.domain.model.DirectorySort;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import com.moduDrive.file.exception.FileExceptionCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ListDirectoryController.class)
@Import(GlobalExceptionHandler.class)
class ListDirectoryControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ListDirectoryUseCase listDirectoryUseCase;

    private static final String USER_ID = "11111111-1111-1111-1111-111111111111";

    private final File dirFile = File.withId(
            new FileId(UUID.randomUUID()), new NamespaceId(UUID.randomUUID()),
            "docs", "/1",
            new FileOwnerId(UUID.fromString(USER_ID)), null, null,
            FileStatus.UPLOADED, true);

    @Nested
    @DisplayName("GET /api/v1/directories")
    class ListDirectory {

        @Test
        void returnsFilePage() throws Exception {
            given(listDirectoryUseCase.listDirectory(any(ListDirectoryCommand.class)))
                    .willReturn(new DirectoryPage(List.of(dirFile), "next-cursor", true));

            mockMvc.perform(get("/api/v1/directories")
                            .header("X_USER_ID", USER_ID)
                            .param("path", "/1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.content[0].name").value("docs"))
                    .andExpect(jsonPath("$.data.content[0].directory").value(true))
                    .andExpect(jsonPath("$.data.nextCursor").value("next-cursor"))
                    .andExpect(jsonPath("$.data.hasNext").value(true));
        }

        @Test
        void passesCursorSortAndSizeParamsIntoTheCommand() throws Exception {
            given(listDirectoryUseCase.listDirectory(any(ListDirectoryCommand.class)))
                    .willReturn(new DirectoryPage(List.of(), null, false));

            mockMvc.perform(get("/api/v1/directories")
                            .header("X_USER_ID", USER_ID)
                            .param("path", "/1")
                            .param("sort", "date")
                            .param("direction", "desc")
                            .param("cursor", "abc")
                            .param("size", "25"))
                    .andExpect(status().isOk());

            ArgumentCaptor<ListDirectoryCommand> captor = ArgumentCaptor.forClass(ListDirectoryCommand.class);
            then(listDirectoryUseCase).should().listDirectory(captor.capture());
            assertThat(captor.getValue().getSort()).isEqualTo(DirectorySort.MODIFIED_DESC);
            assertThat(captor.getValue().getCursor()).isEqualTo("abc");
            assertThat(captor.getValue().getLimit().value()).isEqualTo(25);
        }

        @Test
        void returnsBadRequestWhenPathIsBlank() throws Exception {
            mockMvc.perform(get("/api/v1/directories")
                            .header("X_USER_ID", USER_ID)
                            .param("path", " "))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void returnsNotFoundWhenNamespaceMissing() throws Exception {
            willThrow(new BusinessException(FileExceptionCase.NAMESPACE_NOT_FOUND))
                    .given(listDirectoryUseCase).listDirectory(any(ListDirectoryCommand.class));

            mockMvc.perform(get("/api/v1/directories")
                            .header("X_USER_ID", USER_ID)
                            .param("path", "/1"))
                    .andExpect(status().isNotFound());
        }
    }
}

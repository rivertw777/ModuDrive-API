package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.web.GlobalExceptionHandler;
import com.moduDrive.file.application.port.in.command.CreateDirectoryCommand;
import com.moduDrive.file.application.port.in.usecase.CreateDirectoryUseCase;
import com.moduDrive.file.domain.model.File;
import com.moduDrive.file.domain.model.File.*;
import com.moduDrive.file.domain.model.FileStatus;
import com.moduDrive.file.domain.model.Namespace.NamespaceId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CreateDirectoryController.class)
@Import(GlobalExceptionHandler.class)
class CreateDirectoryControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private CreateDirectoryUseCase createDirectoryUseCase;

    private static final String USER_ID = "11111111-1111-1111-1111-111111111111";

    private final File dirFile = File.withId(
            new FileId(UUID.randomUUID()), new NamespaceId(UUID.randomUUID()),
            "docs", "/1",
            new FileOwnerId(UUID.fromString(USER_ID)), null, null,
            FileStatus.UPLOADED, true);

    @Nested
    @DisplayName("POST /api/v1/directories")
    class CreateDirectory {

        @Test
        void returnsCreatedDirectory() throws Exception {
            given(createDirectoryUseCase.createDirectory(any(CreateDirectoryCommand.class))).willReturn(dirFile);

            mockMvc.perform(post("/api/v1/directories")
                            .header("X_USER_ID", USER_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"name":"docs","path":"/1"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.directory").value(true));
        }

        @Test
        void returnsBadRequestOnMissingField() throws Exception {
            mockMvc.perform(post("/api/v1/directories")
                            .header("X_USER_ID", USER_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest());
        }
    }
}

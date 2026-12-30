package com.moduDrive.file.adapter.in.web.controller;

import com.moduDrive.common.core.web.GlobalExceptionHandler;
import com.moduDrive.file.application.port.in.command.ListAllFilesCommand;
import com.moduDrive.file.application.port.in.usecase.ListAllFilesUseCase;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ListAllFilesController.class)
@Import(GlobalExceptionHandler.class)
class ListAllFilesControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ListAllFilesUseCase listAllFilesUseCase;

    private static final String USER_ID = "11111111-1111-1111-1111-111111111111";

    @Nested
    @DisplayName("GET /api/v1/files/all")
    class ListAllFiles {

        @Test
        void returnsAllFileList() throws Exception {
            File file = File.withId(new FileId(UUID.randomUUID()), new NamespaceId(UUID.randomUUID()),
                    "report.pdf", "/1/docs",
                    new FileOwnerId(UUID.fromString(USER_ID)), null, null, FileStatus.UPLOADED,
                    false);
            given(listAllFilesUseCase.listAllFiles(any(ListAllFilesCommand.class))).willReturn(List.of(file));

            mockMvc.perform(get("/api/v1/files/all").header("X_USER_ID", USER_ID))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].name").value("report.pdf"));
        }
    }
}

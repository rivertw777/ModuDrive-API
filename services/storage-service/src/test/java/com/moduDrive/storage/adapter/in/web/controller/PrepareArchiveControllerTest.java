package com.moduDrive.storage.adapter.in.web.controller;

import com.moduDrive.common.core.web.GlobalExceptionHandler;
import com.moduDrive.storage.application.port.in.command.PrepareArchiveCommand;
import com.moduDrive.storage.application.port.in.usecase.PrepareArchiveUseCase;
import com.moduDrive.storage.domain.vo.CallerId;
import com.moduDrive.storage.domain.vo.FileId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PrepareArchiveControllerTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID FILE_ID = UUID.randomUUID();

    private MockMvc mockMvc;

    @Mock private PrepareArchiveUseCase prepareArchiveUseCase;
    @InjectMocks private PrepareArchiveController prepareArchiveController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(prepareArchiveController)
                .setControllerAdvice(new GlobalExceptionHandler(new JsonMapper()))
                .build();
    }

    @Nested
    @DisplayName("POST /api/v1/storage/archive")
    class Prepare {

        @Test
        void returnsATokenForTheSignedInCaller() throws Exception {
            given(prepareArchiveUseCase.prepare(new PrepareArchiveCommand(
                    new CallerId(USER_ID), null, List.of(new FileId(FILE_ID))))).willReturn("tok");

            mockMvc.perform(post("/api/v1/storage/archive")
                            .header("X_USER_ID", USER_ID.toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"fileIds\":[\"" + FILE_ID + "\"]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.token").value("tok"));
        }

        @Test
        void rejectsAnEmptySelection() throws Exception {
            mockMvc.perform(post("/api/v1/storage/archive")
                            .header("X_USER_ID", USER_ID.toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"fileIds\":[]}"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("POST /api/v1/storage/public/archive")
    class PreparePublic {

        @Test
        void returnsATokenWithoutAUserHeader() throws Exception {
            given(prepareArchiveUseCase.prepare(new PrepareArchiveCommand(
                    null, "k", List.of(new FileId(FILE_ID))))).willReturn("tok");

            mockMvc.perform(post("/api/v1/storage/public/archive")
                            .param("key", "k")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"fileIds\":[\"" + FILE_ID + "\"]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.token").value("tok"));
        }
    }
}

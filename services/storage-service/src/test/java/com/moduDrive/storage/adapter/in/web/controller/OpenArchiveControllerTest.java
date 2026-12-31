package com.moduDrive.storage.adapter.in.web.controller;

import com.moduDrive.common.core.exception.BusinessException;
import com.moduDrive.common.core.web.GlobalExceptionHandler;
import com.moduDrive.storage.application.port.in.usecase.OpenArchiveUseCase.Archive;
import com.moduDrive.storage.application.port.in.usecase.OpenArchiveUseCase;
import com.moduDrive.storage.exception.StorageExceptionCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class OpenArchiveControllerTest {

    private MockMvc mockMvc;

    @Mock private OpenArchiveUseCase openArchiveUseCase;
    @InjectMocks private OpenArchiveController openArchiveController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(openArchiveController)
                .setControllerAdvice(new GlobalExceptionHandler(new JsonMapper()))
                .build();
    }

    @Nested
    @DisplayName("GET /api/v1/storage/public/archive/{token}")
    class Download {

        @Test
        void streamsTheZipAsAnAttachmentWithAUtf8Name() throws Exception {
            given(openArchiveUseCase.open("tok")).willReturn(
                    new Archive("사진.zip", "application/zip", null, out -> out.write("zip".getBytes())));

            MvcResult async = mockMvc.perform(get("/api/v1/storage/public/archive/tok"))
                    .andExpect(request().asyncStarted())
                    .andReturn();

            mockMvc.perform(asyncDispatch(async))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/zip"))
                    .andExpect(header().string("Content-Disposition", containsString("filename*=UTF-8''%EC%82%AC%EC%A7%84.zip")))
                    .andExpect(header().doesNotExist("Content-Length"))
                    .andExpect(result -> assertThat(result.getResponse().getContentAsString()).isEqualTo("zip"));
        }

        @Test
        void streamsASingleFileUnderItsOwnNameWithItsLength() throws Exception {
            given(openArchiveUseCase.open("tok")).willReturn(
                    new Archive("보고서.pdf", "application/octet-stream", 5L, out -> out.write("hello".getBytes())));

            MvcResult async = mockMvc.perform(get("/api/v1/storage/public/archive/tok"))
                    .andExpect(request().asyncStarted())
                    .andReturn();

            mockMvc.perform(asyncDispatch(async))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/octet-stream"))
                    .andExpect(header().string("Content-Disposition", containsString("attachment;")))
                    .andExpect(header().string("Content-Disposition", containsString("filename*=UTF-8''%EB%B3%B4%EA%B3%A0%EC%84%9C.pdf")))
                    .andExpect(header().string("Content-Length", "5"));
        }

        @Test
        void answersNotFoundForAnExpiredToken() throws Exception {
            given(openArchiveUseCase.open("old")).willThrow(new BusinessException(StorageExceptionCase.ARCHIVE_TOKEN_INVALID));

            mockMvc.perform(get("/api/v1/storage/public/archive/old"))
                    .andExpect(status().isNotFound());
        }
    }
}

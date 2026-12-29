package com.moduDrive.member.adapter.in.web.controller;

import com.moduDrive.common.core.web.GlobalExceptionHandler;
import com.moduDrive.member.adapter.in.web.mapper.MemberResponseMapper;
import com.moduDrive.member.application.port.in.command.FindMembersCommand;
import com.moduDrive.member.application.port.in.usecase.FindMembersUseCase;
import com.moduDrive.member.domain.model.Member.MemberId;
import com.moduDrive.member.fixture.MemberTestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FindMembersInternalController.class)
@Import({GlobalExceptionHandler.class, MemberResponseMapper.class})
class FindMembersInternalControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private FindMembersUseCase findMembersUseCase;

    @Nested
    @DisplayName("여러 ID로 조회할 때")
    class WhenFindingByIds {

        @Test
        void returnsIdNameEmailOnly() throws Exception {
            MemberId memberId = new MemberId(UUID.randomUUID());
            given(findMembersUseCase.findMembers(new FindMembersCommand(List.of(memberId))))
                    .willReturn(List.of(MemberTestFixture.aMemberWithId(memberId)));

            mockMvc.perform(post("/internal/v1/member/by-ids").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"ids\":[\"" + memberId.idValue() + "\"]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].id").value(memberId.idValue().toString()))
                    .andExpect(jsonPath("$.data[0].email").value("river@modudrive.com"))
                    .andExpect(jsonPath("$.data[0].password").doesNotExist());
        }

        @Test
        void rejectsAnEmptyIdList() throws Exception {
            mockMvc.perform(post("/internal/v1/member/by-ids").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"ids\":[]}"))
                    .andExpect(status().isBadRequest());
        }
    }
}

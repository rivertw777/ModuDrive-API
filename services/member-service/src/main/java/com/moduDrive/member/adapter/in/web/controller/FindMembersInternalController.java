package com.moduDrive.member.adapter.in.web.controller;

import com.moduDrive.common.api.dto.member.FindMembersRequest;
import com.moduDrive.common.api.dto.member.MemberResponse;
import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.member.adapter.in.web.mapper.MemberResponseMapper;
import com.moduDrive.member.application.port.in.command.FindMembersCommand;
import com.moduDrive.member.application.port.in.usecase.FindMembersUseCase;
import com.moduDrive.member.domain.model.Member.MemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Internal only. The gateway doesn't route /internal/**. */
@WebAdapter
@RestController
@RequiredArgsConstructor
class FindMembersInternalController {

    private final FindMembersUseCase findMembersUseCase;
    private final MemberResponseMapper memberResponseMapper;

    // POST, because a long id list doesn't fit in a URL.
    @PostMapping("/internal/v1/member/by-ids")
    public ApiResponse<List<MemberResponse>> findMembers(@Valid @RequestBody FindMembersRequest request) {
        val command = new FindMembersCommand(request.ids().stream().map(MemberId::new).toList());
        val response = findMembersUseCase.findMembers(command).stream()
                .map(memberResponseMapper::toMemberResponse)
                .toList();
        return ApiResponse.success(response);
    }
}

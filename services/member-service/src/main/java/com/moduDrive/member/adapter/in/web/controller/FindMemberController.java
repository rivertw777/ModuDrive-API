package com.moduDrive.member.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.member.adapter.in.web.dto.FindMemberResponse;
import com.moduDrive.member.application.port.in.command.FindMemberCommand;
import com.moduDrive.member.application.port.in.usecase.FindMemberUseCase;
import com.moduDrive.member.domain.model.Member.MemberId;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@WebAdapter
@RestController
@RequiredArgsConstructor
class FindMemberController {

    private final FindMemberUseCase findMemberUseCase;

    @GetMapping("/api/v1/member/find")
    public ApiResponse<FindMemberResponse> findMember(@RequestHeader(name = "X_USER_ID") UUID callerId) {
        val command = new FindMemberCommand(
                new MemberId(callerId)
        );
        val member = findMemberUseCase.findMember(command);

        val response = FindMemberResponse.from(member);
        return ApiResponse.success(response);
    }

}

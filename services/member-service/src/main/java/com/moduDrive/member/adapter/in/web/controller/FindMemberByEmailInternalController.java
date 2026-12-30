package com.moduDrive.member.adapter.in.web.controller;

import com.moduDrive.common.api.dto.member.MemberResponse;
import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.member.adapter.in.web.mapper.MemberResponseMapper;
import com.moduDrive.member.application.port.in.command.FindMemberByEmailCommand;
import com.moduDrive.member.application.port.in.usecase.FindMemberByEmailUseCase;
import com.moduDrive.member.domain.model.Member.MemberEmail;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** gateway가 노출하지 않는 내부 경로다 */
@WebAdapter
@RestController
@RequiredArgsConstructor
class FindMemberByEmailInternalController {

    private final FindMemberByEmailUseCase findMemberByEmailUseCase;
    private final MemberResponseMapper memberResponseMapper;

    @GetMapping("/internal/v1/member/by-email")
    public ApiResponse<MemberResponse> findMemberByEmail(@RequestParam String email) {
        val member = findMemberByEmailUseCase.findMemberByEmail(new FindMemberByEmailCommand(new MemberEmail(email)));
        return ApiResponse.success(memberResponseMapper.toMemberResponse(member));
    }
}

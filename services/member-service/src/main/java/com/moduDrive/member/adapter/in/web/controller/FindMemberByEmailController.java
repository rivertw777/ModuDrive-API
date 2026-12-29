package com.moduDrive.member.adapter.in.web.controller;

import com.moduDrive.common.core.annotation.WebAdapter;
import com.moduDrive.common.core.web.ApiResponse;
import com.moduDrive.member.application.port.in.command.FindMemberByEmailCommand;
import com.moduDrive.member.application.port.in.usecase.FindMemberByEmailUseCase;
import com.moduDrive.member.domain.model.Member.MemberEmail;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@WebAdapter
@RestController
@RequiredArgsConstructor
class FindMemberByEmailController {

    private final FindMemberByEmailUseCase findMemberByEmailUseCase;

    /** 로그인한 누구나 호출하므로 회원인지 여부만 답한다 */
    @GetMapping("/api/v1/member/find-by-email")
    public ApiResponse<Void> findMemberByEmail(@RequestParam String email) {
        findMemberByEmailUseCase.findMemberByEmail(new FindMemberByEmailCommand(new MemberEmail(email)));
        return ApiResponse.success();
    }

}

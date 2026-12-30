package com.moduDrive.member.adapter.in.web.dto;

import com.moduDrive.member.domain.model.Member;

public record FindMemberResponse(
        String id,
        String name,
        String email,
        boolean isValid
) {

    public static FindMemberResponse from(Member member) {
        return new FindMemberResponse(
                member.getId().toString(),
                member.getName(),
                member.getEmail(),
                member.isValid()
        );
    }
}

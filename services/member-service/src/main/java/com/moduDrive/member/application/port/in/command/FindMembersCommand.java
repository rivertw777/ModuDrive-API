package com.moduDrive.member.application.port.in.command;

import com.moduDrive.common.core.validation.SelfValidating;
import com.moduDrive.member.domain.model.Member.MemberId;
import jakarta.validation.constraints.NotEmpty;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.List;

@Getter
@EqualsAndHashCode(callSuper = false)
public class FindMembersCommand extends SelfValidating<FindMembersCommand> {

    @NotEmpty(message = "회원 id는 하나 이상이어야 합니다")
    private final List<MemberId> memberIds;

    public FindMembersCommand(List<MemberId> memberIds) {
        this.memberIds = memberIds;
        this.validateSelf();
    }
}

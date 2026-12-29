package com.moduDrive.member.application.service;

import com.moduDrive.member.application.port.in.command.FindMembersCommand;
import com.moduDrive.member.application.port.out.FindMemberPort;
import com.moduDrive.member.domain.model.Member;
import com.moduDrive.member.domain.model.Member.MemberId;
import com.moduDrive.member.fixture.MemberTestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class FindMembersServiceTest {

    @Mock private FindMemberPort findMemberPort;
    @InjectMocks private FindMembersService findMembersService;

    @Nested
    @DisplayName("여러 회원을 조회할 때")
    class WhenFindingMembers {

        @Test
        void returnsMembersFromPort() {
            MemberId memberId = new MemberId(UUID.randomUUID());
            Member member = MemberTestFixture.aMemberWithId(memberId);
            given(findMemberPort.findMembersByIds(List.of(memberId))).willReturn(List.of(member));

            assertThat(findMembersService.findMembers(new FindMembersCommand(List.of(memberId))))
                    .containsExactly(member);
        }
    }
}

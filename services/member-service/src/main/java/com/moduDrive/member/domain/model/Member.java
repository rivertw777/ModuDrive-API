package com.moduDrive.member.domain.model;

import com.moduDrive.common.core.exception.InvalidValueException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Member {

    private final UUID id;
    private final String name;
    private final String email;
    private final String password;
    private final List<Role> roles;
    private final boolean isValid;

    public static Member create(MemberName memberName,
                                MemberEmail memberEmail,
                                MemberPassword memberPassword,
                                List<Role> memberRoles,
                                boolean isValid) {
        return new Member(
                null,
                memberName.value,
                memberEmail.value,
                memberPassword.value,
                memberRoles,
                isValid
        );
    }

    public static Member withId(MemberId memberId,
                                String name,
                                String email,
                                String password,
                                List<Role> roles,
                                boolean isValid) {
        return new Member(
                memberId.value,
                name,
                email,
                password,
                roles,
                isValid
        );
    }

    public record MemberId(UUID value) {

        public MemberId {
            if (value == null) {
                throw new InvalidValueException("회원 id는 필수입니다");
            }
        }
    }

    public record MemberName(String value) {

        public MemberName {
            if (value == null || value.isBlank()) {
                throw new InvalidValueException("이름은 필수입니다");
            }
        }
    }

    public record MemberEmail(String value) {

        public MemberEmail {
            if (value == null || value.isBlank()) {
                throw new InvalidValueException("이메일은 필수입니다");
            }
        }
    }

    public record MemberPassword(String value) {

        public MemberPassword {
            if (value == null || value.isBlank()) {
                throw new InvalidValueException("비밀번호는 필수입니다");
            }
        }

        @Override
        public String toString() {
            return "MemberPassword[***]";
        }
    }

}

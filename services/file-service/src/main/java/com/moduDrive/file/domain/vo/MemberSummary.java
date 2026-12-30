package com.moduDrive.file.domain.vo;

public record MemberSummary(String name, String email) {

    /** 회원을 찾지 못했거나 조회에 실패했을 때 쓴다 */
    public static final MemberSummary UNKNOWN = new MemberSummary(null, null);
}

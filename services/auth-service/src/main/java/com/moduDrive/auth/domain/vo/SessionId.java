package com.moduDrive.auth.domain.vo;

public record SessionId(String value) {

    // 세션 id가 로그에 남지 않게 한다
    @Override
    public String toString() {
        return "SessionId[***]";
    }
}

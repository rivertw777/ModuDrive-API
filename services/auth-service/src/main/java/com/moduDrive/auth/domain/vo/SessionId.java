package com.moduDrive.auth.domain.vo;

public record SessionId(String value) {

    // Keep the credential out of logs.
    @Override
    public String toString() {
        return "SessionId[***]";
    }
}

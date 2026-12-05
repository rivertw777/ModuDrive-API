package com.moduDrive.common.event.auth;

public record LoginVerificationMailRequested(String email, String verificationCode) {
}

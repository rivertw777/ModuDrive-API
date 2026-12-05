package com.moduDrive.common.event.member;

public record SignUpVerificationMailRequested(String email, String verificationCode) {
}

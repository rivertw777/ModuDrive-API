package com.moduDrive.common.core.exception;

import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {

    private final ExceptionCase exceptionCase;
    /** 오류 응답에 함께 내려갈 값이며 없으면 null이다 */
    private final Object data;

    public BusinessException(ExceptionCase exceptionCase) {
        this(exceptionCase, null);
    }

    public BusinessException(ExceptionCase exceptionCase, Object data) {
        super(exceptionCase.getMessage());
        this.exceptionCase = exceptionCase;
        this.data = data;
    }

}
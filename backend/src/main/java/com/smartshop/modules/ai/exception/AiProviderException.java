package com.smartshop.modules.ai.exception;

import lombok.Getter;

@Getter
public class AiProviderException extends RuntimeException {

    private final String errorCode;

    public AiProviderException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public AiProviderException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }
}

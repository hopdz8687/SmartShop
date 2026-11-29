package com.smartshop.modules.ai.exception;

import lombok.Getter;

@Getter
public class AiProviderException extends RuntimeException {

    private final String errorCode;
    private final boolean fallbackEligible;

    public AiProviderException(String errorCode, String message) {
        this(errorCode, message, false, null);
    }

    public AiProviderException(String errorCode, String message, Throwable cause) {
        this(errorCode, message, false, cause);
    }

    public AiProviderException(String errorCode, String message, boolean fallbackEligible) {
        this(errorCode, message, fallbackEligible, null);
    }

    public AiProviderException(String errorCode, String message, boolean fallbackEligible, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.fallbackEligible = fallbackEligible;
    }
}

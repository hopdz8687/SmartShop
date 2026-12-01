package com.smartshop.modules.media.storage;

import com.smartshop.common.exception.BusinessException;
import org.springframework.http.HttpStatus;

public class MediaStorageException extends BusinessException {

    public MediaStorageException(HttpStatus status, String errorCode, String message) {
        super(status, errorCode, message);
    }

    public MediaStorageException(HttpStatus status, String errorCode, String message, Throwable cause) {
        super(status, errorCode, message);
        initCause(cause);
    }
}

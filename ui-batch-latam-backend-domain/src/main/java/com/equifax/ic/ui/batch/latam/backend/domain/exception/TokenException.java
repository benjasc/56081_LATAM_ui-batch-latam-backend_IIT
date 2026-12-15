package com.equifax.ic.ui.batch.latam.backend.domain.exception;

/**
 * Exception pojo for token errors
 */
public class TokenException extends RuntimeException {

    public TokenException(String message) {
        super(message);
    }

    public TokenException(String message, Throwable cause) {
        super(message, cause);
    }
}

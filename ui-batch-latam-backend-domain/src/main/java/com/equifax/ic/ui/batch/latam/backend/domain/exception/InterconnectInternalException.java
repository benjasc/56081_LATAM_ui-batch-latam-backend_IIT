package com.equifax.ic.ui.batch.latam.backend.domain.exception;

public class InterconnectInternalException extends Exception {

    private static final long serialVersionUID = 1L;

    public InterconnectInternalException(String message) {
        super(message, null, false, true);
    }

    public InterconnectInternalException(String message, Throwable cause) {
        super(message, cause, false, true);
    }
}
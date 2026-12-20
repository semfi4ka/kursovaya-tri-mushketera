package com.example.kursach.api.service;

public class ServiceException extends RuntimeException {
    public enum Reason {
        INVALID_INPUT,
        UNAUTHORIZED,
        FORBIDDEN,
        CONFLICT,
        NOT_FOUND,
        PAYLOAD_TOO_LARGE,
        UNSUPPORTED_MEDIA_TYPE
    }

    private final Reason reason;

    public ServiceException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}

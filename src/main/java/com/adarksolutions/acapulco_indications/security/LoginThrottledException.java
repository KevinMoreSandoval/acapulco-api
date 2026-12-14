package com.adarksolutions.acapulco_indications.security;

public class LoginThrottledException extends RuntimeException {
    private final long retryAfter;

    public LoginThrottledException(long retryAfter) {
        super("Demasiados intentos. Inténtalo más tarde.");
        this.retryAfter = retryAfter;
    }

    public long getRetryAfter() {
        return retryAfter;
    }
}

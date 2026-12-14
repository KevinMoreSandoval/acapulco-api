package com.adarksolutions.acapulco_indications.dto.response;

import java.time.Instant;

public record LoginResponse(String accessToken, String tokenType, Instant expiresAt, long expiresIn) {
    @Override
    public String toString() {
        return "LoginResponse[REDACTED]";
    }
}

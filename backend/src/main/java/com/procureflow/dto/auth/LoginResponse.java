package com.procureflow.dto.auth;

public record LoginResponse(String token, long expiresInSeconds, UserProfile user) {
}

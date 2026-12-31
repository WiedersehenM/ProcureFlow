package com.procureflow.dto.auth;

import java.util.List;

public record UserProfile(
        Long id,
        String username,
        String displayName,
        String email,
        Long departmentId,
        String departmentName,
        List<String> roles,
        List<String> permissions) {
}

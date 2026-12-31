package com.procureflow.controller;

import com.procureflow.common.ApiResponse;
import com.procureflow.dto.auth.LoginRequest;
import com.procureflow.dto.auth.LoginResponse;
import com.procureflow.dto.auth.UserProfile;
import com.procureflow.security.SecurityUtils;
import com.procureflow.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok("登录成功", authService.login(request));
    }

    @GetMapping("/me")
    public ApiResponse<UserProfile> me() {
        return ApiResponse.ok(authService.toProfile(SecurityUtils.currentUser()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        // JWT is stateless; the client discards the token.
        return ApiResponse.ok();
    }
}

package com.procureflow.service;

import com.procureflow.common.BusinessException;
import com.procureflow.dto.auth.LoginRequest;
import com.procureflow.dto.auth.LoginResponse;
import com.procureflow.dto.auth.UserProfile;
import com.procureflow.entity.User;
import com.procureflow.mapper.UserMapper;
import com.procureflow.security.AuthUser;
import com.procureflow.security.JwtService;
import com.procureflow.security.UserDetailsServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserDetailsServiceImpl userDetailsService;

    public LoginResponse login(LoginRequest request) {
        User user = userMapper.findByUsername(request.username().trim());
        if (user == null || user.getEnabled() == null || user.getEnabled() != 1
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
        AuthUser authUser = (AuthUser) userDetailsService.loadUserByUsername(user.getUsername());
        return new LoginResponse(jwtService.generateToken(authUser), jwtService.getExpirationSeconds(), toProfile(authUser));
    }

    public UserProfile toProfile(AuthUser user) {
        return new UserProfile(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getEmail(),
                user.getDepartmentId(),
                user.getDepartmentName(),
                List.copyOf(user.getRoles()),
                List.copyOf(user.getPermissions()));
    }
}

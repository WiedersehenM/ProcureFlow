package com.procureflow.security;

import com.procureflow.domain.Roles;
import com.procureflow.entity.Department;
import com.procureflow.entity.User;
import com.procureflow.mapper.DepartmentMapper;
import com.procureflow.mapper.RoleMapper;
import com.procureflow.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final DepartmentMapper departmentMapper;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userMapper.findByUsername(username);
        if (user == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return build(user);
    }

    public AuthUser build(User user) {
        List<String> roles = roleMapper.findCodesByUserId(user.getId());
        Department department = user.getDepartmentId() == null ? null : departmentMapper.findById(user.getDepartmentId());
        return new AuthUser(
                user.getId(),
                user.getUsername(),
                user.getPasswordHash(),
                user.getDisplayName(),
                user.getEmail(),
                user.getDepartmentId(),
                department == null ? null : department.getName(),
                roles,
                Roles.permissionsOf(Set.copyOf(roles)),
                user.getEnabled() != null && user.getEnabled() == 1);
    }
}

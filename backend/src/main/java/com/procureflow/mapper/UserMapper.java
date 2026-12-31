package com.procureflow.mapper;

import com.procureflow.entity.User;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface UserMapper {

    @Select("SELECT * FROM users WHERE username = #{username}")
    User findByUsername(@Param("username") String username);

    @Select("SELECT * FROM users WHERE id = #{id}")
    User findById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM users")
    long count();

    @Insert("INSERT INTO users (username, password_hash, display_name, email, department_id, enabled, created_at, updated_at) " +
            "VALUES (#{username}, #{passwordHash}, #{displayName}, #{email}, #{departmentId}, #{enabled}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);
}

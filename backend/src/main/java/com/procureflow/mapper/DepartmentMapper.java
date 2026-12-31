package com.procureflow.mapper;

import com.procureflow.entity.Department;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface DepartmentMapper {

    @Select("SELECT * FROM departments ORDER BY id")
    List<Department> findAll();

    @Select("SELECT * FROM departments WHERE id = #{id}")
    Department findById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM departments")
    long count();

    @Insert("INSERT INTO departments (code, name, manager_id, created_at, updated_at) " +
            "VALUES (#{code}, #{name}, #{managerId}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Department department);

    @Update("UPDATE departments SET manager_id = #{managerId}, updated_at = #{now} WHERE id = #{id}")
    int updateManager(@Param("id") Long id, @Param("managerId") Long managerId, @Param("now") java.time.LocalDateTime now);
}

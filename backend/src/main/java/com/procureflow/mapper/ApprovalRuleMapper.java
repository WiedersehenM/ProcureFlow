package com.procureflow.mapper;

import com.procureflow.entity.ApprovalRule;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface ApprovalRuleMapper {

    @Select("SELECT * FROM approval_rule ORDER BY CASE WHEN department_id IS NULL THEN 1 ELSE 0 END, department_id, min_amount, id")
    List<ApprovalRule> findAll();

    @Select("SELECT * FROM approval_rule WHERE enabled = 1 ORDER BY CASE WHEN department_id IS NULL THEN 1 ELSE 0 END, version DESC, id DESC")
    List<ApprovalRule> findEnabled();

    @Select("SELECT * FROM approval_rule WHERE id = #{id}")
    ApprovalRule findById(@Param("id") Long id);

    @Insert("INSERT INTO approval_rule (name, department_id, min_amount, max_amount, enabled, version, created_by, updated_by, created_at, updated_at) " +
            "VALUES (#{name}, #{departmentId}, #{minAmount}, #{maxAmount}, #{enabled}, #{version}, #{createdBy}, #{updatedBy}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ApprovalRule rule);

    @Update("UPDATE approval_rule SET name = #{name}, department_id = #{departmentId}, min_amount = #{minAmount}, max_amount = #{maxAmount}, " +
            "enabled = #{enabled}, version = version + 1, updated_by = #{updatedBy}, updated_at = #{updatedAt} " +
            "WHERE id = #{id} AND version = #{version}")
    int update(ApprovalRule rule);

    @Update("UPDATE approval_rule SET enabled = #{enabled}, version = version + 1, updated_by = #{updatedBy}, updated_at = #{updatedAt} " +
            "WHERE id = #{id} AND version = #{expectedVersion}")
    int updateStatus(@Param("id") Long id, @Param("enabled") Integer enabled, @Param("expectedVersion") Integer version,
                     @Param("updatedBy") Long updatedBy, @Param("updatedAt") LocalDateTime updatedAt);
}

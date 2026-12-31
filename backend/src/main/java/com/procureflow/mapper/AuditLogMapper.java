package com.procureflow.mapper;

import com.procureflow.entity.AuditLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface AuditLogMapper {

    @Insert("INSERT INTO audit_log (request_id, entity_type, entity_id, action, actor_id, actor_name, actor_role, detail, trace_id, created_at) " +
            "VALUES (#{requestId}, #{entityType}, #{entityId}, #{action}, #{actorId}, #{actorName}, #{actorRole}, #{detail}, #{traceId}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AuditLog log);

    @Select("SELECT * FROM audit_log WHERE request_id = #{requestId} ORDER BY created_at ASC, id ASC")
    List<AuditLog> findByRequestId(@Param("requestId") Long requestId);

    @Select("""
            <script>
            SELECT * FROM audit_log
            <where>
              <if test="action != null and action != ''">AND action = #{action}</if>
              <if test="requestId != null">AND request_id = #{requestId}</if>
              <if test="keyword != null and keyword != ''">
                AND (detail LIKE CONCAT('%', #{keyword}, '%') OR actor_name LIKE CONCAT('%', #{keyword}, '%')
                     OR action LIKE CONCAT('%', #{keyword}, '%') OR CAST(request_id AS CHAR) LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="dateFrom != null">AND created_at &gt;= #{dateFrom}</if>
              <if test="dateTo != null">AND created_at &lt; #{dateTo}</if>
            </where>
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<AuditLog> search(@Param("action") String action, @Param("requestId") Long requestId, @Param("keyword") String keyword,
                          @Param("dateFrom") LocalDateTime dateFrom, @Param("dateTo") LocalDateTime dateTo,
                          @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            <script>
            SELECT COUNT(*) FROM audit_log
            <where>
              <if test="action != null and action != ''">AND action = #{action}</if>
              <if test="requestId != null">AND request_id = #{requestId}</if>
              <if test="keyword != null and keyword != ''">
                AND (detail LIKE CONCAT('%', #{keyword}, '%') OR actor_name LIKE CONCAT('%', #{keyword}, '%')
                     OR action LIKE CONCAT('%', #{keyword}, '%') OR CAST(request_id AS CHAR) LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="dateFrom != null">AND created_at &gt;= #{dateFrom}</if>
              <if test="dateTo != null">AND created_at &lt; #{dateTo}</if>
            </where>
            </script>
            """)
    long countSearch(@Param("action") String action, @Param("requestId") Long requestId, @Param("keyword") String keyword,
                     @Param("dateFrom") LocalDateTime dateFrom, @Param("dateTo") LocalDateTime dateTo);
}

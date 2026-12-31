package com.procureflow.mapper;

import com.procureflow.dto.approval.ApprovalTaskView;
import com.procureflow.entity.ApprovalTask;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface ApprovalTaskMapper {

    @Insert("""
            INSERT INTO approval_task
            (request_id, round_no, node_order, node_name, required_role, assignee_id, status, comment, acted_by, acted_at, created_at, updated_at)
            VALUES
            (#{requestId}, #{roundNo}, #{nodeOrder}, #{nodeName}, #{requiredRole}, #{assigneeId}, #{status}, #{comment}, #{actedBy}, #{actedAt}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ApprovalTask task);

    @Select("SELECT * FROM approval_task WHERE id = #{id}")
    ApprovalTask findById(@Param("id") Long id);

    @Select("SELECT * FROM approval_task WHERE request_id = #{requestId} ORDER BY round_no, node_order")
    List<ApprovalTask> findByRequestId(@Param("requestId") Long requestId);

    @Select("SELECT * FROM approval_task WHERE request_id = #{requestId} AND round_no = #{roundNo} AND node_order = #{nodeOrder}")
    ApprovalTask findByNode(@Param("requestId") Long requestId, @Param("roundNo") Integer roundNo, @Param("nodeOrder") Integer nodeOrder);

    @Update("""
            UPDATE approval_task
            SET status = #{toStatus}, comment = #{comment}, acted_by = #{actedBy}, acted_at = #{actedAt},
                assignee_id = COALESCE(assignee_id, #{actedBy}), updated_at = #{actedAt}
            WHERE id = #{id} AND status = 'PENDING'
            """)
    int markProcessed(@Param("id") Long id, @Param("toStatus") String toStatus, @Param("comment") String comment,
                      @Param("actedBy") Long actedBy, @Param("actedAt") LocalDateTime actedAt);

    @Update("""
            UPDATE approval_task SET status = 'CANCELLED', updated_at = #{now}
            WHERE request_id = #{requestId} AND round_no = #{roundNo} AND status = 'PENDING'
            """)
    int cancelPending(@Param("requestId") Long requestId, @Param("roundNo") Integer roundNo, @Param("now") LocalDateTime now);

    @Select("""
            <script>
            SELECT t.id, t.request_id, r.request_no, r.title, d.name AS department_name, u.display_name AS applicant_name,
                   r.total_amount, r.currency, t.node_name, t.node_order, t.round_no, t.required_role,
                   t.status AS task_status, t.comment, t.acted_at, r.submitted_at
            FROM approval_task t
            JOIN purchase_request r ON r.id = t.request_id
            JOIN departments d ON d.id = r.department_id
            JOIN users u ON u.id = r.applicant_id
            WHERE t.status = 'PENDING' AND r.status = 'PENDING_APPROVAL'
              AND r.current_node_order = t.node_order AND r.submission_round = t.round_no
              AND (t.assignee_id = #{userId}
                   OR (t.assignee_id IS NULL AND t.required_role IN
                       <choose>
                         <when test="roles != null and roles.size() &gt; 0">
                           <foreach collection="roles" item="role" open="(" separator="," close=")">#{role}</foreach>
                         </when>
                         <otherwise>('__NO_ROLE__')</otherwise>
                       </choose>
                   ))
            <if test="keyword != null and keyword != ''">
              AND (r.title LIKE CONCAT('%', #{keyword}, '%') OR r.request_no LIKE CONCAT('%', #{keyword}, '%')
                   OR u.display_name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY r.submitted_at ASC, t.id ASC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<ApprovalTaskView> findTodo(@Param("userId") Long userId, @Param("roles") List<String> roles,
                                    @Param("keyword") String keyword, @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM approval_task t
            JOIN purchase_request r ON r.id = t.request_id
            JOIN users u ON u.id = r.applicant_id
            WHERE t.status = 'PENDING' AND r.status = 'PENDING_APPROVAL'
              AND r.current_node_order = t.node_order AND r.submission_round = t.round_no
              AND (t.assignee_id = #{userId}
                   OR (t.assignee_id IS NULL AND t.required_role IN
                       <choose>
                         <when test="roles != null and roles.size() &gt; 0">
                           <foreach collection="roles" item="role" open="(" separator="," close=")">#{role}</foreach>
                         </when>
                         <otherwise>('__NO_ROLE__')</otherwise>
                       </choose>
                   ))
            <if test="keyword != null and keyword != ''">
              AND (r.title LIKE CONCAT('%', #{keyword}, '%') OR r.request_no LIKE CONCAT('%', #{keyword}, '%')
                   OR u.display_name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            </script>
            """)
    long countTodo(@Param("userId") Long userId, @Param("roles") List<String> roles, @Param("keyword") String keyword);

    @Select("""
            <script>
            SELECT t.id, t.request_id, r.request_no, r.title, d.name AS department_name, u.display_name AS applicant_name,
                   r.total_amount, r.currency, t.node_name, t.node_order, t.round_no, t.required_role,
                   t.status AS task_status, t.comment, t.acted_at, r.submitted_at
            FROM approval_task t
            JOIN purchase_request r ON r.id = t.request_id
            JOIN departments d ON d.id = r.department_id
            JOIN users u ON u.id = r.applicant_id
            WHERE t.acted_by = #{userId} AND t.status IN ('APPROVED', 'REJECTED', 'RETURNED')
            <if test="keyword != null and keyword != ''">
              AND (r.title LIKE CONCAT('%', #{keyword}, '%') OR r.request_no LIKE CONCAT('%', #{keyword}, '%')
                   OR u.display_name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY t.acted_at DESC, t.id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<ApprovalTaskView> findHistory(@Param("userId") Long userId, @Param("keyword") String keyword,
                                       @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM approval_task t
            JOIN purchase_request r ON r.id = t.request_id
            JOIN users u ON u.id = r.applicant_id
            WHERE t.acted_by = #{userId} AND t.status IN ('APPROVED', 'REJECTED', 'RETURNED')
            <if test="keyword != null and keyword != ''">
              AND (r.title LIKE CONCAT('%', #{keyword}, '%') OR r.request_no LIKE CONCAT('%', #{keyword}, '%')
                   OR u.display_name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            </script>
            """)
    long countHistory(@Param("userId") Long userId, @Param("keyword") String keyword);
}

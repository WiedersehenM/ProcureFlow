package com.procureflow.mapper;

import com.procureflow.dto.dashboard.StatusAggregate;
import com.procureflow.dto.request.RequestSummaryView;
import com.procureflow.entity.PurchaseRequest;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface PurchaseRequestMapper {

    @Insert("""
            INSERT INTO purchase_request
            (request_no, title, purpose, department_id, applicant_id, total_amount, currency, status, current_node_order,
             rule_id, rule_version, rule_snapshot, submission_round, version, payee_name, payee_bank, payee_account,
             submitted_at, approved_at, paid_at, created_at, updated_at)
            VALUES
            (#{requestNo}, #{title}, #{purpose}, #{departmentId}, #{applicantId}, #{totalAmount}, #{currency}, #{status}, #{currentNodeOrder},
             #{ruleId}, #{ruleVersion}, #{ruleSnapshot}, #{submissionRound}, #{version}, #{payeeName}, #{payeeBank}, #{payeeAccount},
             #{submittedAt}, #{approvedAt}, #{paidAt}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(PurchaseRequest request);

    @Update("UPDATE purchase_request SET request_no = #{requestNo} WHERE id = #{id}")
    int updateRequestNo(@Param("id") Long id, @Param("requestNo") String requestNo);

    @Select("SELECT * FROM purchase_request WHERE id = #{id}")
    PurchaseRequest findById(@Param("id") Long id);

    @Update("""
            UPDATE purchase_request
            SET title = #{title}, purpose = #{purpose}, total_amount = #{totalAmount}, payee_name = #{payeeName},
                payee_bank = #{payeeBank}, payee_account = #{payeeAccount}, version = version + 1, updated_at = #{updatedAt}
            WHERE id = #{id} AND version = #{version} AND status IN ('DRAFT', 'RETURNED')
            """)
    int updateContent(PurchaseRequest request);

    @Update("""
            UPDATE purchase_request
            SET status = #{status}, current_node_order = #{currentNodeOrder}, total_amount = #{totalAmount},
                rule_id = #{ruleId}, rule_version = #{ruleVersion}, rule_snapshot = #{ruleSnapshot},
                submission_round = #{submissionRound}, submitted_at = #{submittedAt}, approved_at = NULL, paid_at = NULL,
                version = version + 1, updated_at = #{updatedAt}
            WHERE id = #{id} AND version = #{version} AND status = #{expectedStatus}
            """)
    int submit(@Param("id") Long id, @Param("title") String title, @Param("purpose") String purpose,
               @Param("totalAmount") java.math.BigDecimal totalAmount, @Param("status") String status,
               @Param("currentNodeOrder") Integer currentNodeOrder, @Param("ruleId") Long ruleId,
               @Param("ruleVersion") Integer ruleVersion, @Param("ruleSnapshot") String ruleSnapshot,
               @Param("submissionRound") Integer submissionRound, @Param("submittedAt") LocalDateTime submittedAt,
               @Param("updatedAt") LocalDateTime updatedAt, @Param("expectedStatus") String expectedStatus,
               @Param("version") Integer version);

    @Update("""
            UPDATE purchase_request
            SET status = 'WITHDRAWN', current_node_order = NULL, version = version + 1, updated_at = #{now}
            WHERE id = #{id} AND version = #{expectedVersion} AND status = 'PENDING_APPROVAL'
            """)
    int withdraw(@Param("id") Long id, @Param("expectedVersion") Integer expectedVersion, @Param("now") LocalDateTime now);

    @Update("""
            UPDATE purchase_request
            SET status = #{newStatus}, current_node_order = #{nextNodeOrder}, approved_at = #{approvedAt},
                version = version + 1, updated_at = #{now}
            WHERE id = #{id} AND version = #{expectedVersion} AND status = 'PENDING_APPROVAL'
            """)
    int advanceApproval(@Param("id") Long id, @Param("newStatus") String newStatus,
                        @Param("nextNodeOrder") Integer nextNodeOrder, @Param("approvedAt") LocalDateTime approvedAt,
                        @Param("now") LocalDateTime now, @Param("expectedVersion") Integer expectedVersion);

    @Update("""
            UPDATE purchase_request
            SET status = #{toStatus}, paid_at = COALESCE(#{paidAt}, paid_at), version = version + 1, updated_at = #{now}
            WHERE id = #{id} AND version = #{expectedVersion} AND status = #{fromStatus}
            """)
    int updatePaymentStatus(@Param("id") Long id, @Param("fromStatus") String fromStatus, @Param("toStatus") String toStatus,
                            @Param("expectedVersion") Integer expectedVersion, @Param("now") LocalDateTime now,
                            @Param("paidAt") LocalDateTime paidAt);

    @Select("""
            <script>
            SELECT r.id, r.request_no, r.title, r.status, r.department_id, d.name AS department_name,
                   r.applicant_id, u.display_name AS applicant_name, r.total_amount, r.currency,
                   t.node_name AS current_node_name, r.submission_round, r.version,
                   p.status AS payment_status, p.payment_no, p.attempt_no AS payment_attempt_no,
                   r.submitted_at, r.approved_at, r.paid_at, r.created_at, r.updated_at
            FROM purchase_request r
            JOIN departments d ON d.id = r.department_id
            JOIN users u ON u.id = r.applicant_id
            LEFT JOIN approval_task t ON t.request_id = r.id AND t.round_no = r.submission_round AND t.node_order = r.current_node_order
            LEFT JOIN payment_order p ON p.request_id = r.id
            WHERE r.applicant_id = #{applicantId}
            <if test="status != null and status != ''">AND r.status = #{status}</if>
            <if test="keyword != null and keyword != ''">
              AND (r.title LIKE CONCAT('%', #{keyword}, '%') OR r.request_no LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="dateFrom != null">AND r.created_at &gt;= #{dateFrom}</if>
            <if test="dateTo != null">AND r.created_at &lt; #{dateTo}</if>
            ORDER BY r.updated_at DESC, r.id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<RequestSummaryView> searchMine(@Param("applicantId") Long applicantId, @Param("status") String status,
                                        @Param("keyword") String keyword, @Param("dateFrom") LocalDateTime dateFrom,
                                        @Param("dateTo") LocalDateTime dateTo, @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            <script>
            SELECT COUNT(*) FROM purchase_request r
            WHERE r.applicant_id = #{applicantId}
            <if test="status != null and status != ''">AND r.status = #{status}</if>
            <if test="keyword != null and keyword != ''">
              AND (r.title LIKE CONCAT('%', #{keyword}, '%') OR r.request_no LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="dateFrom != null">AND r.created_at &gt;= #{dateFrom}</if>
            <if test="dateTo != null">AND r.created_at &lt; #{dateTo}</if>
            </script>
            """)
    long countMine(@Param("applicantId") Long applicantId, @Param("status") String status,
                   @Param("keyword") String keyword, @Param("dateFrom") LocalDateTime dateFrom, @Param("dateTo") LocalDateTime dateTo);

    @Select("""
            SELECT status, COUNT(*) AS cnt, COALESCE(SUM(total_amount), 0) AS amount
            FROM purchase_request WHERE applicant_id = #{applicantId} GROUP BY status
            """)
    List<StatusAggregate> aggregateMine(@Param("applicantId") Long applicantId);

    @Select("SELECT COUNT(*) FROM audit_log WHERE request_id = #{requestId}")
    long countAuditForSanity(@Param("requestId") Long requestId);
}

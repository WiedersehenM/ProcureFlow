package com.procureflow.mapper;

import com.procureflow.dto.payment.PaymentQueueView;
import com.procureflow.entity.PaymentOrder;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface PaymentOrderMapper {

    @Insert("""
            INSERT INTO payment_order
            (payment_no, request_id, amount, payee_name, payee_bank, payee_account, status, attempt_no, max_attempts,
             failure_code, failure_reason, last_error, last_checked_at, initiated_by, completed_at, version, created_at, updated_at)
            VALUES
            (#{paymentNo}, #{requestId}, #{amount}, #{payeeName}, #{payeeBank}, #{payeeAccount}, #{status}, #{attemptNo}, #{maxAttempts},
             #{failureCode}, #{failureReason}, #{lastError}, #{lastCheckedAt}, #{initiatedBy}, #{completedAt}, #{version}, #{createdAt}, #{updatedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(PaymentOrder order);

    @Update("UPDATE payment_order SET payment_no = #{paymentNo} WHERE id = #{id}")
    int updatePaymentNo(@Param("id") Long id, @Param("paymentNo") String paymentNo);

    @Select("SELECT * FROM payment_order WHERE request_id = #{requestId}")
    PaymentOrder findByRequestId(@Param("requestId") Long requestId);

    @Select("SELECT * FROM payment_order WHERE payment_no = #{paymentNo}")
    PaymentOrder findByPaymentNo(@Param("paymentNo") String paymentNo);

    @Select("SELECT * FROM payment_order WHERE id = #{id}")
    PaymentOrder findById(@Param("id") Long id);

    @Select("""
            SELECT * FROM payment_order
            WHERE status = 'PROCESSING' AND updated_at <= #{cutoff}
              AND (last_checked_at IS NULL OR last_checked_at <= #{cutoff})
            ORDER BY updated_at ASC LIMIT #{limit}
            """)
    List<PaymentOrder> findStaleProcessing(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);

    @Update("""
            UPDATE payment_order
            SET status = 'SUCCESS', failure_code = NULL, failure_reason = NULL, last_error = NULL,
                completed_at = #{now}, last_checked_at = #{now}, version = version + 1, updated_at = #{now}
            WHERE id = #{id} AND status = 'PROCESSING' AND attempt_no = #{attemptNo}
            """)
    int markSuccess(@Param("id") Long id, @Param("attemptNo") Integer attemptNo, @Param("now") LocalDateTime now);

    @Update("""
            UPDATE payment_order
            SET status = 'FAILED', failure_code = #{failureCode}, failure_reason = #{failureReason},
                last_error = #{failureReason}, completed_at = #{now}, last_checked_at = #{now},
                version = version + 1, updated_at = #{now}
            WHERE id = #{id} AND status = 'PROCESSING' AND attempt_no = #{attemptNo}
            """)
    int markFailed(@Param("id") Long id, @Param("attemptNo") Integer attemptNo, @Param("failureCode") String failureCode,
                   @Param("failureReason") String failureReason, @Param("now") LocalDateTime now);

    @Update("""
            UPDATE payment_order
            SET status = 'PROCESSING', attempt_no = attempt_no + 1, failure_code = NULL, failure_reason = NULL,
                last_error = NULL, completed_at = NULL, last_checked_at = NULL, version = version + 1, updated_at = #{now}
            WHERE id = #{id} AND status = 'FAILED' AND attempt_no = #{expectedAttemptNo} AND attempt_no < max_attempts
            """)
    int resetForRetry(@Param("id") Long id, @Param("expectedAttemptNo") Integer expectedAttemptNo, @Param("now") LocalDateTime now);

    @Update("""
            UPDATE payment_order SET last_checked_at = #{now}, last_error = #{message}
            WHERE id = #{id}
            """)
    int markChecked(@Param("id") Long id, @Param("message") String message, @Param("now") LocalDateTime now);

    @Select("""
            <script>
            SELECT p.id AS payment_id, p.payment_no, r.id AS request_id, r.request_no, r.title,
                   d.name AS department_name, u.display_name AS applicant_name, r.purpose,
                   COALESCE(p.amount, r.total_amount) AS amount, r.status AS request_status, r.approved_at,
                   COALESCE(p.payee_name, r.payee_name) AS payee_name, COALESCE(p.payee_bank, r.payee_bank) AS payee_bank,
                   COALESCE(p.payee_account, r.payee_account) AS payee_account,
                   p.status AS payment_status, p.attempt_no, p.max_attempts, p.failure_code, p.failure_reason,
                   p.last_error, p.last_checked_at, p.completed_at, p.created_at AS payment_created_at,
                   p.updated_at AS payment_updated_at
            FROM purchase_request r
            JOIN departments d ON d.id = r.department_id
            JOIN users u ON u.id = r.applicant_id
            LEFT JOIN payment_order p ON p.request_id = r.id
            WHERE r.status IN ('APPROVED', 'PAYING', 'PAYMENT_FAILED', 'PAID')
            <if test="requestStatus != null and requestStatus != ''">AND r.status = #{requestStatus}</if>
            <if test="keyword != null and keyword != ''">
              AND (r.request_no LIKE CONCAT('%', #{keyword}, '%') OR r.title LIKE CONCAT('%', #{keyword}, '%')
                   OR COALESCE(p.payee_name, r.payee_name) LIKE CONCAT('%', #{keyword}, '%')
                   OR COALESCE(p.payment_no, '') LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY CASE r.status WHEN 'APPROVED' THEN 0 WHEN 'PAYMENT_FAILED' THEN 1 WHEN 'PAYING' THEN 2 ELSE 3 END,
                     r.approved_at DESC, r.id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<PaymentQueueView> findQueue(@Param("requestStatus") String requestStatus, @Param("keyword") String keyword,
                                    @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM purchase_request r
            LEFT JOIN payment_order p ON p.request_id = r.id
            WHERE r.status IN ('APPROVED', 'PAYING', 'PAYMENT_FAILED', 'PAID')
            <if test="requestStatus != null and requestStatus != ''">AND r.status = #{requestStatus}</if>
            <if test="keyword != null and keyword != ''">
              AND (r.request_no LIKE CONCAT('%', #{keyword}, '%') OR r.title LIKE CONCAT('%', #{keyword}, '%')
                   OR COALESCE(p.payee_name, r.payee_name) LIKE CONCAT('%', #{keyword}, '%')
                   OR COALESCE(p.payment_no, '') LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            </script>
            """)
    long countQueue(@Param("requestStatus") String requestStatus, @Param("keyword") String keyword);

    @Select("SELECT COUNT(*) FROM purchase_request WHERE status IN ('APPROVED', 'PAYMENT_FAILED')")
    long countActionablePayments();
}

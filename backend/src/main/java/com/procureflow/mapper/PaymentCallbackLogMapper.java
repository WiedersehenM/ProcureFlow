package com.procureflow.mapper;

import com.procureflow.entity.PaymentCallbackLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface PaymentCallbackLogMapper {

    @Insert("""
            INSERT INTO payment_callback_log
            (event_id, payment_no, raw_payload, signature_valid, process_status, result_message, origin, trace_id, received_at, processed_at)
            VALUES (#{eventId}, #{paymentNo}, #{rawPayload}, #{signatureValid}, #{processStatus}, #{resultMessage}, #{origin}, #{traceId}, #{receivedAt}, #{processedAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(PaymentCallbackLog log);

    @Update("""
            UPDATE payment_callback_log
            SET process_status = #{status}, result_message = #{message}, processed_at = #{processedAt}
            WHERE id = #{id}
            """)
    int finish(@Param("id") Long id, @Param("status") String status, @Param("message") String message,
               @Param("processedAt") LocalDateTime processedAt);

    @Select("SELECT * FROM payment_callback_log WHERE payment_no = #{paymentNo} ORDER BY id DESC LIMIT #{limit}")
    List<PaymentCallbackLog> findByPaymentNo(@Param("paymentNo") String paymentNo, @Param("limit") int limit);

    @Select("SELECT * FROM payment_callback_log ORDER BY id DESC LIMIT #{limit}")
    List<PaymentCallbackLog> findRecent(@Param("limit") int limit);
}

package com.procureflow.mapper;

import com.procureflow.entity.PaymentProcessedEvent;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface PaymentProcessedEventMapper {

    @Insert("INSERT IGNORE INTO payment_processed_event (event_id, payment_no, status, processed_at) " +
            "VALUES (#{eventId}, #{paymentNo}, #{status}, #{processedAt})")
    int insertIgnore(PaymentProcessedEvent event);

    @Select("SELECT * FROM payment_processed_event WHERE event_id = #{eventId}")
    PaymentProcessedEvent findById(@Param("eventId") String eventId);
}

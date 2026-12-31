package com.procureflow.mapper;

import com.procureflow.entity.PurchaseRequestItem;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Delete;

import java.util.List;

public interface PurchaseRequestItemMapper {

    @Select("SELECT * FROM purchase_request_item WHERE request_id = #{requestId} ORDER BY line_no")
    List<PurchaseRequestItem> findByRequestId(@Param("requestId") Long requestId);

    @Insert("INSERT INTO purchase_request_item (request_id, line_no, item_name, specification, unit, quantity, unit_price, subtotal, created_at) " +
            "VALUES (#{requestId}, #{lineNo}, #{itemName}, #{specification}, #{unit}, #{quantity}, #{unitPrice}, #{subtotal}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(PurchaseRequestItem item);

    @Select("SELECT COUNT(*) FROM purchase_request_item WHERE request_id = #{requestId}")
    long countByRequestId(@Param("requestId") Long requestId);

    @Delete("DELETE FROM purchase_request_item WHERE request_id = #{requestId}")
    int deleteByRequestId(@Param("requestId") Long requestId);
}

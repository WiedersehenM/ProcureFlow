package com.procureflow.mapper;

import com.procureflow.entity.ApprovalRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface ApprovalRecordMapper {

    @Insert("""
            INSERT INTO approval_record
            (request_id, task_id, round_no, node_order, node_name, actor_id, actor_name, actor_role, action, comment, created_at)
            VALUES
            (#{requestId}, #{taskId}, #{roundNo}, #{nodeOrder}, #{nodeName}, #{actorId}, #{actorName}, #{actorRole}, #{action}, #{comment}, #{createdAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ApprovalRecord record);

    @Select("SELECT * FROM approval_record WHERE request_id = #{requestId} ORDER BY created_at ASC, id ASC")
    List<ApprovalRecord> findByRequestId(@Param("requestId") Long requestId);
}

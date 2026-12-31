package com.procureflow.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record RequestSaveRequest(
        @NotBlank(message = "申请标题不能为空") @Size(max = 128, message = "申请标题不能超过 128 个字符") String title,
        @Size(max = 1000, message = "采购用途不能超过 1000 个字符") String purpose,
        @Size(max = 128, message = "收款方名称不能超过 128 个字符") String payeeName,
        @Size(max = 128, message = "开户行不能超过 128 个字符") String payeeBank,
        @Size(max = 64, message = "收款账号不能超过 64 个字符") String payeeAccount,
        @NotEmpty(message = "至少添加一条采购明细") @Size(max = 50, message = "采购明细不能超过 50 条") @Valid List<RequestItemInput> items,
        Integer version) {
}

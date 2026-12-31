package com.procureflow.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record RequestItemInput(
        @NotBlank(message = "采购物品名称不能为空") @Size(max = 128, message = "采购物品名称不能超过 128 个字符") String itemName,
        @Size(max = 255, message = "规格型号不能超过 255 个字符") String specification,
        @NotBlank(message = "单位不能为空") @Size(max = 32, message = "单位不能超过 32 个字符") String unit,
        @NotNull(message = "数量不能为空")
        @DecimalMin(value = "0.001", message = "数量必须大于 0")
        @Digits(integer = 15, fraction = 3, message = "数量最多保留三位小数") BigDecimal quantity,
        @NotNull(message = "单价不能为空")
        @DecimalMin(value = "0.01", message = "单价必须大于 0")
        @Digits(integer = 16, fraction = 2, message = "单价最多保留两位小数") BigDecimal unitPrice) {
}

package com.yudi.backend.dto.inventory;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * 手动消耗扣减请求。
 */
public record ConsumeInventoryRequest(
        @NotNull(message = "消耗数量不能为空")
        @DecimalMin(value = "0.001", message = "消耗数量必须大于 0")
        BigDecimal quantity,

        @Size(max = 300, message = "备注长度不能超过 300 个字符")
        String remark
) {
}

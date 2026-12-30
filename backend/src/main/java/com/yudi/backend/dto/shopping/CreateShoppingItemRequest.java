package com.yudi.backend.dto.shopping;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * 手动添加采购项请求。
 */
public record CreateShoppingItemRequest(
        Long ingredientId,

        @Size(max = 80, message = "食材名称长度不能超过 80 个字符")
        String ingredientName,

        String category,

        @NotNull(message = "采购数量不能为空")
        @DecimalMin(value = "0.001", message = "采购数量必须大于 0")
        BigDecimal quantity,

        @Size(max = 20, message = "计量单位长度不能超过 20 个字符")
        String unit,

        Long assignedTo,

        @Size(max = 300, message = "备注长度不能超过 300 个字符")
        String remark
) {
}

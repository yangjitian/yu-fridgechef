package com.yudi.backend.dto.shopping;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * 编辑采购项请求。
 */
public record UpdateShoppingItemRequest(
        @DecimalMin(value = "0.001", message = "采购数量必须大于 0")
        BigDecimal quantity,

        @Size(max = 20, message = "计量单位长度不能超过 20 个字符")
        String unit,

        String category,

        Long assignedTo,

        @Size(max = 300, message = "备注长度不能超过 300 个字符")
        String remark
) {
}

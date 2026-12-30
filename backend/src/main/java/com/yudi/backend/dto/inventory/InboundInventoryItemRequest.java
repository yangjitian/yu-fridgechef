package com.yudi.backend.dto.inventory;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 单条冰箱食材入库请求。
 */
public record InboundInventoryItemRequest(
        Long ingredientId,

        @Size(max = 80, message = "食材名称长度不能超过 80 个字符")
        String ingredientName,

        String category,

        String storageZone,

        @NotNull(message = "入库数量不能为空")
        @DecimalMin(value = "0.001", message = "入库数量必须大于 0")
        BigDecimal quantity,

        @Size(max = 20, message = "计量单位长度不能超过 20 个字符")
        String unit,

        LocalDate purchaseDate,

        LocalDate expiryDate,

        @Size(max = 300, message = "备注长度不能超过 300 个字符")
        String remark
) {
}

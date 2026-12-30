package com.yudi.backend.dto.inventory;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 编辑在库批次信息请求。
 */
public record UpdateInventoryItemRequest(
        String storageZone,

        LocalDate expiryDate,

        @DecimalMin(value = "0", message = "库存数量不能为负数")
        BigDecimal quantity,

        @Size(max = 20, message = "计量单位长度不能超过 20 个字符")
        String unit,

        @Size(max = 300, message = "备注长度不能超过 300 个字符")
        String remark
) {
}

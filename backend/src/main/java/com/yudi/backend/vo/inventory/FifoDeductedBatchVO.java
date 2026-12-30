package com.yudi.backend.vo.inventory;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * FIFO 扣减单批次明细。
 */
public record FifoDeductedBatchVO(
        Long inventoryItemId,
        String ingredientName,
        BigDecimal deductedQuantity,
        BigDecimal quantityAfter,
        String unit,
        LocalDate expiryDate
) {
}

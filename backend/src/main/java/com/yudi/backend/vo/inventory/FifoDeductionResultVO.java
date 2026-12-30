package com.yudi.backend.vo.inventory;

import java.math.BigDecimal;
import java.util.List;

/**
 * 按食材 FIFO 扣减库存的执行结果（供 B5 配餐确认烹饪 Tool Calling 消费）。
 */
public record FifoDeductionResultVO(
        String ingredientName,
        BigDecimal requiredQuantity,
        BigDecimal totalDeducted,
        BigDecimal shortageQuantity,
        List<FifoDeductedBatchVO> deductedBatches
) {
}

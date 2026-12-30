package com.yudi.backend.vo.meal;

import com.yudi.backend.ai.CookingTools;
import com.yudi.backend.vo.inventory.FifoDeductedBatchVO;

import java.util.List;

/**
 * Spring AI Tool Calling 确认烹饪执行回执快照。
 */
public record ToolExecutionSummaryVO(
        String aiSummary,
        List<FifoDeductedBatchVO> deductedBatches,
        List<CookingTools.AppendedShoppingItemVO> appendedShoppingItems
) {
}

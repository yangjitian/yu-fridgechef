package com.yudi.backend.vo.meal;

import com.yudi.backend.ai.CookingTools;
import com.yudi.backend.vo.inventory.FifoDeductedBatchVO;

import java.util.List;

/**
 * 确认烹饪（Tool Calling 闭环）返回结果视图。
 */
public record ConfirmCookResultVO(
        Long planId,
        String status,
        String aiSummary,
        List<FifoDeductedBatchVO> deductedBatches,
        List<CookingTools.AppendedShoppingItemVO> appendedShoppingItems,
        List<CookingRecordVO> cookingRecords
) {
}

package com.yudi.backend.vo.meal;

import com.yudi.backend.ai.CookingTools;
import com.yudi.backend.vo.inventory.FifoDeductedBatchVO;

import java.util.List;

/**
 * 收藏菜谱直烹扣库结果视图。
 */
public record DirectCookResultVO(
        List<FifoDeductedBatchVO> deductedBatches,
        List<CookingTools.AppendedShoppingItemVO> shortageItems,
        CookingRecordVO cookingRecord,
        String imageKey,
        String imageUrl
) {
}

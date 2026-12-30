package com.yudi.backend.vo.meal;

import com.yudi.backend.ai.CookingTools;
import com.yudi.backend.entity.CookingRecord;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.util.JsonUtils;
import com.yudi.backend.vo.inventory.FifoDeductedBatchVO;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 烹饪历史记录视图。
 */
public record CookingRecordVO(
        Long id,
        Long spaceId,
        Long mealPlanId,
        String dishName,
        Long operatorId,
        Integer servings,
        BigDecimal calories,
        BigDecimal proteinG,
        BigDecimal fatG,
        BigDecimal carbsG,
        List<FifoDeductedBatchVO> deductedItems,
        List<CookingTools.AppendedShoppingItemVO> shortageItems,
        Integer rating,
        String notes,
        OffsetDateTime cookedAt,
        String imageKey,
        String imageUrl
) {

    public static CookingRecordVO from(CookingRecord record) {
        return from(record, AssetCatalogService.AssetMatch.empty());
    }

    public static CookingRecordVO from(CookingRecord record, AssetCatalogService.AssetMatch assetMatch) {
        AssetCatalogService.AssetMatch match = assetMatch == null
                ? AssetCatalogService.AssetMatch.empty()
                : assetMatch;
        return new CookingRecordVO(
                record.getId(),
                record.getSpaceId(),
                record.getMealPlanId(),
                record.getDishName(),
                record.getOperatorId(),
                record.getServings(),
                record.getCalories(),
                record.getProteinG(),
                record.getFatG(),
                record.getCarbsG(),
                JsonUtils.fromJsonList(record.getDeductedItemsJson(), FifoDeductedBatchVO.class),
                JsonUtils.fromJsonList(record.getShortageItemsJson(), CookingTools.AppendedShoppingItemVO.class),
                record.getRating(),
                record.getNotes(),
                record.getCookedAt(),
                match.imageKey(),
                match.imageUrl()
        );
    }
}

package com.yudi.backend.vo.shopping;

import com.yudi.backend.entity.ShoppingListItem;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 空间采购清单条目视图。
 */
public record ShoppingListItemVO(
        Long id,
        Long spaceId,
        Long ingredientId,
        String ingredientName,
        String category,
        BigDecimal quantity,
        String unit,
        String sourceType,
        Long sourceRefId,
        String status,
        Long assignedTo,
        Long purchasedBy,
        OffsetDateTime purchasedAt,
        String remark,
        Long createdBy,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {

    public static ShoppingListItemVO from(ShoppingListItem item) {
        return new ShoppingListItemVO(
                item.getId(),
                item.getSpaceId(),
                item.getIngredientId(),
                item.getIngredientName(),
                item.getCategory(),
                item.getQuantity(),
                item.getUnit(),
                item.getSourceType(),
                item.getSourceRefId(),
                item.getStatus(),
                item.getAssignedTo(),
                item.getPurchasedBy(),
                item.getPurchasedAt(),
                item.getRemark(),
                item.getCreatedBy(),
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }
}

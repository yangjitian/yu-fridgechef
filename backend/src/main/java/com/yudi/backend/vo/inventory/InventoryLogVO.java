package com.yudi.backend.vo.inventory;

import com.yudi.backend.entity.InventoryLog;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 库存变更流水视图。
 */
public record InventoryLogVO(
        Long id,
        Long spaceId,
        Long inventoryItemId,
        String ingredientName,
        String changeType,
        BigDecimal quantityDelta,
        BigDecimal quantityAfter,
        String unit,
        String expiryStatusAtAction,
        String refType,
        Long refId,
        Long operatorId,
        String remark,
        OffsetDateTime createdAt
) {

    public static InventoryLogVO from(InventoryLog log) {
        return new InventoryLogVO(
                log.getId(),
                log.getSpaceId(),
                log.getInventoryItemId(),
                log.getIngredientName(),
                log.getChangeType(),
                log.getQuantityDelta(),
                log.getQuantityAfter(),
                log.getUnit(),
                log.getExpiryStatusAtAction(),
                log.getRefType(),
                log.getRefId(),
                log.getOperatorId(),
                log.getRemark(),
                log.getCreatedAt()
        );
    }
}

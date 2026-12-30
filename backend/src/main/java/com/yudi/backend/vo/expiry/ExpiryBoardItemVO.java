package com.yudi.backend.vo.expiry;

import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.util.ExpiryStatusUtil;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 保质期倒计时看板单条在库食材视图。
 */
public record ExpiryBoardItemVO(
        Long id,
        Long ingredientId,
        String ingredientName,
        String category,
        String storageZone,
        BigDecimal quantity,
        String unit,
        LocalDate purchaseDate,
        LocalDate expiryDate,
        long daysRemaining,
        String expiryStatus,
        int shelfLifeProgress
) {

    public static ExpiryBoardItemVO from(InventoryItem item, FridgeSpace space, LocalDate today) {
        long daysRemaining = ExpiryStatusUtil.calculateDaysRemaining(item.getExpiryDate(), today);
        String expiryStatus = ExpiryStatusUtil.resolveStatus(
                item.getExpiryDate(), today,
                space == null ? null : space.getUrgentDays(),
                space == null ? null : space.getNoticeDays()
        );
        int progress = ExpiryStatusUtil.calculateShelfLifeProgress(
                item.getPurchaseDate(), item.getExpiryDate(), today);
        return new ExpiryBoardItemVO(
                item.getId(),
                item.getIngredientId(),
                item.getIngredientName(),
                item.getCategory(),
                item.getStorageZone(),
                item.getQuantity(),
                item.getUnit(),
                item.getPurchaseDate(),
                item.getExpiryDate(),
                daysRemaining,
                expiryStatus,
                progress
        );
    }
}

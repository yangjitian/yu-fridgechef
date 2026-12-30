package com.yudi.backend.vo.inventory;

import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.util.ExpiryStatusUtil;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 冰箱库存批次视图（含实时保质期剩余天数与四级新鲜度）。
 */
public record InventoryItemVO(
        Long id,
        Long spaceId,
        Long ingredientId,
        String ingredientName,
        String category,
        String storageZone,
        BigDecimal quantity,
        BigDecimal initialQuantity,
        String unit,
        LocalDate purchaseDate,
        LocalDate expiryDate,
        long daysRemaining,
        String expiryStatus,
        String status,
        String sourceType,
        String discardReason,
        String remark,
        Integer version,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        String imageKey,
        String imageUrl
) {

    public InventoryItemVO(
            Long id,
            Long spaceId,
            Long ingredientId,
            String ingredientName,
            String category,
            String storageZone,
            BigDecimal quantity,
            BigDecimal initialQuantity,
            String unit,
            LocalDate purchaseDate,
            LocalDate expiryDate,
            long daysRemaining,
            String expiryStatus,
            String status,
            String sourceType,
            String discardReason,
            String remark,
            Integer version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        this(
                id, spaceId, ingredientId, ingredientName, category, storageZone,
                quantity, initialQuantity, unit, purchaseDate, expiryDate, daysRemaining,
                expiryStatus, status, sourceType, discardReason, remark, version,
                createdAt, updatedAt, null, null
        );
    }

    public static InventoryItemVO from(InventoryItem item, FridgeSpace space) {
        return from(item, space, AssetCatalogService.AssetMatch.empty());
    }

    public static InventoryItemVO from(
            InventoryItem item, FridgeSpace space, AssetCatalogService.AssetMatch assetMatch) {
        Integer urgentDays = space == null ? null : space.getUrgentDays();
        Integer noticeDays = space == null ? null : space.getNoticeDays();
        long daysRemaining = ExpiryStatusUtil.calculateDaysRemaining(item.getExpiryDate());
        String expiryStatus = ExpiryStatusUtil.resolveStatus(item.getExpiryDate(), urgentDays, noticeDays);
        AssetCatalogService.AssetMatch match = assetMatch == null
                ? AssetCatalogService.AssetMatch.empty()
                : assetMatch;
        return new InventoryItemVO(
                item.getId(),
                item.getSpaceId(),
                item.getIngredientId(),
                item.getIngredientName(),
                item.getCategory(),
                item.getStorageZone(),
                item.getQuantity(),
                item.getInitialQuantity(),
                item.getUnit(),
                item.getPurchaseDate(),
                item.getExpiryDate(),
                daysRemaining,
                expiryStatus,
                item.getStatus(),
                item.getSourceType(),
                item.getDiscardReason(),
                item.getRemark(),
                item.getVersion(),
                item.getCreatedAt(),
                item.getUpdatedAt(),
                match.imageKey(),
                match.imageUrl()
        );
    }
}

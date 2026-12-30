package com.yudi.backend.vo.expiry;

import com.yudi.backend.entity.ExpiryAlert;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 临期分级预警记录视图。
 */
public record ExpiryAlertVO(
        Long id,
        Long spaceId,
        Long inventoryItemId,
        String ingredientName,
        String alertLevel,
        LocalDate alertDate,
        Integer daysRemaining,
        Boolean isRead,
        Boolean emailSent,
        String handledAction,
        OffsetDateTime createdAt
) {

    public static ExpiryAlertVO from(ExpiryAlert alert) {
        return new ExpiryAlertVO(
                alert.getId(),
                alert.getSpaceId(),
                alert.getInventoryItemId(),
                alert.getIngredientName(),
                alert.getAlertLevel(),
                alert.getAlertDate(),
                alert.getDaysRemaining(),
                alert.getIsRead(),
                alert.getEmailSent(),
                alert.getHandledAction(),
                alert.getCreatedAt()
        );
    }
}

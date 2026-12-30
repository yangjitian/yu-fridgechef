package com.yudi.backend.dto.shopping;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

/**
 * 一键将已采购项转入冰箱库存请求。
 */
public record CheckoutShoppingListRequest(
        List<Long> itemIds,

        List<@Valid OverrideItem> overrides
) {

    public record OverrideItem(
            @NotNull(message = "采购项 ID 不能为空")
            Long itemId,

            String storageZone,

            LocalDate expiryDate
    ) {
    }
}

package com.yudi.backend.dto.meal;

import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 确认烹饪请求（支持勾选实际制作菜品子集）。
 */
public record ConfirmCookRequest(
        List<Long> dishIds,

        @Size(max = 500, message = "烹饪备注不能超过 500 个字符")
        String notes,

        Boolean skipShoppingList
) {

    public ConfirmCookRequest(List<Long> dishIds, String notes) {
        this(dishIds, notes, false);
    }
}

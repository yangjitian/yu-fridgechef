package com.yudi.backend.dto.ingredient;

import jakarta.validation.constraints.NotNull;

/**
 * 启停食材字典状态请求。
 */
public record UpdateIngredientStatusRequest(
        @NotNull(message = "启用状态不能为空")
        Boolean enabled
) {
}

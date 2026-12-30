package com.yudi.backend.dto.meal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * 收藏菜谱直烹扣库请求。
 */
public record DirectCookRequest(
        @Min(value = 1, message = "烹饪份数至少为 1")
        @Max(value = 20, message = "单次烹饪份数最多为 20")
        Integer servings,

        @Size(max = 500, message = "烹饪备注不能超过 500 个字符")
        String notes
) {
}

package com.yudi.backend.dto.meal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 烹饪记录评分与复盘备注请求。
 */
public record RateCookingRecordRequest(
        @NotNull(message = "评分不能为空")
        @Min(value = 1, message = "评分范围为 1~5 星")
        @Max(value = 5, message = "评分范围为 1~5 星")
        Integer rating,

        @Size(max = 500, message = "复盘备注不能超过 500 个字符")
        String notes
) {
}

package com.yudi.backend.dto.meal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 生成多约束临期优先配餐方案请求。
 */
public record GenerateMealPlanRequest(
        @NotBlank(message = "餐次类型不能为空")
        String mealType,

        List<Long> participantUserIds,

        @Min(value = 1, message = "菜品数量至少为 1")
        @Max(value = 8, message = "单次配餐最多推荐 8 道菜")
        Integer dishCount,

        @Min(value = 5, message = "烹饪耗时上限不能少于 5 分钟")
        Integer maxCookMinutes,

        Boolean preferExpiring,

        @Size(max = 500, message = "额外需求不能超过 500 个字符")
        String extraRequirement,

        List<Long> memberProfileIds,

        List<String> pinnedIngredients
) {

    public GenerateMealPlanRequest(
            String mealType,
            List<Long> participantUserIds,
            Integer dishCount,
            Integer maxCookMinutes,
            Boolean preferExpiring,
            String extraRequirement) {
        this(mealType, participantUserIds, dishCount, maxCookMinutes, preferExpiring, extraRequirement, null, null);
    }
}

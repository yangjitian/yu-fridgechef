package com.yudi.backend.ai.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Spring AI Structured Output 动态配餐生成输出模型。
 */
public record AiMealPlanOutput(
        String planSummary,
        String safetyNotes,
        BigDecimal totalCalories,
        List<DishItem> dishes
) {

    public record DishItem(
            String dishName,
            Integer cookMinutes,
            String difficulty,
            Integer servings,
            List<IngredientUsage> ingredients,
            List<String> expiringUsed,
            List<ShortageItem> shortages,
            List<String> steps,
            BigDecimal calories,
            BigDecimal proteinG,
            BigDecimal fatG,
            BigDecimal carbsG
    ) {
    }

    public record IngredientUsage(
            String name,
            BigDecimal quantity,
            String unit,
            String matchStatus
    ) {
    }

    public record ShortageItem(
            String name,
            BigDecimal quantity,
            String unit
    ) {
    }
}

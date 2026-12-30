package com.yudi.backend.dto.meal;

import com.yudi.backend.ai.dto.AiMealPlanOutput;
import com.yudi.backend.vo.meal.RecipeNutritionVO;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 收藏空间菜谱请求（支持传入 {@code mealPlanDishId} 一键收藏或直接录入菜谱）。
 */
public record SaveFavoriteRecipeRequest(
        Long mealPlanDishId,

        @Size(max = 120, message = "菜品名称不能超过 120 个字符")
        String dishName,

        @Min(value = 1, message = "预计耗时必须大于 0")
        Integer cookMinutes,

        String difficulty,

        List<AiMealPlanOutput.IngredientUsage> ingredients,

        List<String> steps,

        RecipeNutritionVO nutrition,

        List<String> tags
) {
}

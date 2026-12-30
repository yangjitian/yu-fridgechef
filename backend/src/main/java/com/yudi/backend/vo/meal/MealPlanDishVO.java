package com.yudi.backend.vo.meal;

import com.yudi.backend.ai.dto.AiMealPlanOutput;
import com.yudi.backend.entity.MealPlanDish;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.util.JsonUtils;

import java.math.BigDecimal;
import java.util.List;

/**
 * 配餐方案菜品明细视图。
 */
public record MealPlanDishVO(
        Long id,
        Long mealPlanId,
        String dishName,
        Integer cookMinutes,
        String difficulty,
        Integer servings,
        List<AiMealPlanOutput.IngredientUsage> ingredients,
        List<String> expiringUsed,
        List<AiMealPlanOutput.ShortageItem> shortages,
        List<String> steps,
        BigDecimal calories,
        BigDecimal proteinG,
        BigDecimal fatG,
        BigDecimal carbsG,
        Boolean selectedForCook,
        String imageKey,
        String imageUrl
) {

    public static MealPlanDishVO from(MealPlanDish dish) {
        return from(dish, AssetCatalogService.AssetMatch.empty());
    }

    public static MealPlanDishVO from(MealPlanDish dish, AssetCatalogService.AssetMatch assetMatch) {
        AssetCatalogService.AssetMatch match = assetMatch == null
                ? AssetCatalogService.AssetMatch.empty()
                : assetMatch;
        return new MealPlanDishVO(
                dish.getId(),
                dish.getMealPlanId(),
                dish.getDishName(),
                dish.getCookMinutes(),
                dish.getDifficulty(),
                dish.getServings(),
                JsonUtils.fromJsonList(dish.getIngredientsJson(), AiMealPlanOutput.IngredientUsage.class),
                JsonUtils.fromJsonList(dish.getExpiringUsedJson(), String.class),
                JsonUtils.fromJsonList(dish.getShortagesJson(), AiMealPlanOutput.ShortageItem.class),
                JsonUtils.fromJsonList(dish.getStepsJson(), String.class),
                dish.getCalories(),
                dish.getProteinG(),
                dish.getFatG(),
                dish.getCarbsG(),
                dish.getSelectedForCook(),
                match.imageKey(),
                match.imageUrl()
        );
    }
}

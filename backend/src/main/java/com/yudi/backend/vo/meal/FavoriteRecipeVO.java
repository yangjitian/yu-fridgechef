package com.yudi.backend.vo.meal;

import com.yudi.backend.ai.dto.AiMealPlanOutput;
import com.yudi.backend.entity.FavoriteRecipe;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.util.JsonUtils;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 空间收藏菜谱视图。
 */
public record FavoriteRecipeVO(
        Long id,
        Long spaceId,
        String dishName,
        Integer cookMinutes,
        String difficulty,
        List<AiMealPlanOutput.IngredientUsage> ingredients,
        List<String> steps,
        RecipeNutritionVO nutrition,
        List<String> tags,
        Long sourceMealPlanId,
        Long createdBy,
        OffsetDateTime createdAt,
        String imageKey,
        String imageUrl
) {

    public static FavoriteRecipeVO from(FavoriteRecipe recipe) {
        return from(recipe, AssetCatalogService.AssetMatch.empty());
    }

    public static FavoriteRecipeVO from(FavoriteRecipe recipe, AssetCatalogService.AssetMatch assetMatch) {
        AssetCatalogService.AssetMatch match = assetMatch == null
                ? AssetCatalogService.AssetMatch.empty()
                : assetMatch;
        return new FavoriteRecipeVO(
                recipe.getId(),
                recipe.getSpaceId(),
                recipe.getDishName(),
                recipe.getCookMinutes(),
                recipe.getDifficulty(),
                JsonUtils.fromJsonList(recipe.getIngredientsJson(), AiMealPlanOutput.IngredientUsage.class),
                JsonUtils.fromJsonList(recipe.getStepsJson(), String.class),
                JsonUtils.fromJson(recipe.getNutritionJson(), RecipeNutritionVO.class),
                JsonUtils.fromJsonList(recipe.getTagsJson(), String.class),
                recipe.getSourceMealPlanId(),
                recipe.getCreatedBy(),
                recipe.getCreatedAt(),
                match.imageKey(),
                match.imageUrl()
        );
    }
}

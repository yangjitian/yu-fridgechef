package com.yudi.backend.vo.analytics;

import java.math.BigDecimal;
import java.util.List;

/**
 * 高频菜谱、食材分类消耗占比与每日营养摄入趋势视图。
 */
public record RecipePreferenceVO(
        int days,
        List<RecipeRankVO> topRecipes,
        List<CategoryShareVO> categoryConsumption,
        DailyNutritionTrendVO dailyNutritionTrend,
        long totalCookCount
) {

    public RecipePreferenceVO(
            int days,
            List<RecipeRankVO> topRecipes,
            List<CategoryShareVO> categoryConsumption,
            DailyNutritionTrendVO dailyNutritionTrend) {
        this(days, topRecipes, categoryConsumption, dailyNutritionTrend, 0L);
    }

    public record RecipeRankVO(String dishName, long cookCount, BigDecimal avgRating) {
    }

    public record CategoryShareVO(String category, long count, BigDecimal percentage) {
    }

    public record DailyNutritionTrendVO(
            List<String> dates,
            List<BigDecimal> calories,
            List<BigDecimal> proteinG,
            List<BigDecimal> fatG,
            List<BigDecimal> carbsG
    ) {
    }
}

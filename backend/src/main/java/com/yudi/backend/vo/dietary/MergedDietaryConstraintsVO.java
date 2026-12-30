package com.yudi.backend.vo.dietary;

import java.util.List;
import java.util.Map;

/**
 * 多位用餐成员合并后的硬约束与软偏好聚合结果（供 AI 配餐直接消费）。
 */
public record MergedDietaryConstraintsVO(
        List<String> allergens,
        List<String> dislikedIngredients,
        List<String> dietaryRestrictions,
        List<String> tastePreferences,
        List<String> avoidedCookingMethods,
        Map<String, Long> healthGoalDistribution,
        Integer averageCalorieTarget
) {
}

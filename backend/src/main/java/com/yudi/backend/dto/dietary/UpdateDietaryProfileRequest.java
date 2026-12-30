package com.yudi.backend.dto.dietary;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;

/**
 * 更新个人饮食偏好与忌口画像请求。
 */
public record UpdateDietaryProfileRequest(
        List<String> allergens,
        List<String> dislikedIngredients,
        List<String> dietaryRestrictions,
        List<String> tastePreferences,
        List<String> avoidedCookingMethods,
        String healthGoal,

        @Min(value = 500, message = "每日目标热量不能低于 500 kcal")
        @Max(value = 6000, message = "每日目标热量不能高于 6000 kcal")
        Integer dailyCalorieTarget
) {
}

package com.yudi.backend.vo.dietary;

import com.yudi.backend.entity.UserDietaryProfile;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;

/**
 * 个人饮食偏好与忌口画像视图。
 */
public record DietaryProfileVO(
        Long id,
        Long userId,
        List<String> allergens,
        List<String> dislikedIngredients,
        List<String> dietaryRestrictions,
        List<String> tastePreferences,
        List<String> avoidedCookingMethods,
        String healthGoal,
        Integer dailyCalorieTarget,
        OffsetDateTime updatedAt
) {

    public static DietaryProfileVO from(UserDietaryProfile profile) {
        if (profile == null) {
            return null;
        }
        return new DietaryProfileVO(
                profile.getId(),
                profile.getUserId(),
                safeList(profile.getAllergens()),
                safeList(profile.getDislikedIngredients()),
                safeList(profile.getDietaryRestrictions()),
                safeList(profile.getTastePreferences()),
                safeList(profile.getAvoidedCookingMethods()),
                profile.getHealthGoal(),
                profile.getDailyCalorieTarget(),
                profile.getUpdatedAt()
        );
    }

    private static List<String> safeList(List<String> source) {
        return source == null ? Collections.emptyList() : source;
    }
}

package com.yudi.backend.vo.meal;

import com.yudi.backend.entity.MealPlan;
import com.yudi.backend.util.JsonUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 历史配餐方案分页摘要视图。
 */
public record MealPlanSummaryVO(
        Long id,
        Long spaceId,
        Long createdBy,
        String mealType,
        List<Long> participantUserIds,
        Boolean preferExpiring,
        Integer maxCookMinutes,
        String extraRequirement,
        String planSummary,
        String safetyNotes,
        BigDecimal totalCalories,
        String status,
        OffsetDateTime createdAt
) {

    public static MealPlanSummaryVO from(MealPlan plan) {
        return new MealPlanSummaryVO(
                plan.getId(),
                plan.getSpaceId(),
                plan.getCreatedBy(),
                plan.getMealType(),
                JsonUtils.fromJsonList(plan.getParticipantUserIds(), Long.class),
                plan.getPreferExpiring(),
                plan.getMaxCookMinutes(),
                plan.getExtraRequirement(),
                plan.getPlanSummary(),
                plan.getSafetyNotes(),
                plan.getTotalCalories(),
                plan.getStatus(),
                plan.getCreatedAt()
        );
    }
}

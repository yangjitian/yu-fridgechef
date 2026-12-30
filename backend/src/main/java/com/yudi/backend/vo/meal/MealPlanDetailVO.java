package com.yudi.backend.vo.meal;

import com.yudi.backend.entity.MealPlan;
import com.yudi.backend.util.JsonUtils;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 配餐方案详情视图（含菜品列表、硬约束快照与 Tool Calling 回执）。
 */
public record MealPlanDetailVO(
        Long id,
        Long spaceId,
        Long createdBy,
        String mealType,
        List<Long> participantUserIds,
        MergedDietaryConstraintsVO mergedHardConstraints,
        Boolean preferExpiring,
        Integer maxCookMinutes,
        String extraRequirement,
        String planSummary,
        String safetyNotes,
        BigDecimal totalCalories,
        String status,
        ToolExecutionSummaryVO toolExecutionSummary,
        List<MealPlanDishVO> dishes,
        OffsetDateTime createdAt
) {

    public static MealPlanDetailVO from(MealPlan plan, List<MealPlanDishVO> dishes) {
        return new MealPlanDetailVO(
                plan.getId(),
                plan.getSpaceId(),
                plan.getCreatedBy(),
                plan.getMealType(),
                JsonUtils.fromJsonList(plan.getParticipantUserIds(), Long.class),
                JsonUtils.fromJson(plan.getMergedHardConstraints(), MergedDietaryConstraintsVO.class),
                plan.getPreferExpiring(),
                plan.getMaxCookMinutes(),
                plan.getExtraRequirement(),
                plan.getPlanSummary(),
                plan.getSafetyNotes(),
                plan.getTotalCalories(),
                plan.getStatus(),
                JsonUtils.fromJson(plan.getToolExecutionSummary(), ToolExecutionSummaryVO.class),
                dishes,
                plan.getCreatedAt()
        );
    }
}

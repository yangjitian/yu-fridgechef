package com.yudi.backend.vo.admin;

/**
 * 系统管理员全局数据概览视图。
 */
public record AdminOverviewVO(
        long totalUsers,
        long activeSpaces,
        long globalIngredients,
        long inStockItems,
        long totalAiIntakes,
        long totalMealPlans,
        long totalCookingRecords
) {
}

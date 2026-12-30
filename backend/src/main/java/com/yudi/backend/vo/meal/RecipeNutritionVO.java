package com.yudi.backend.vo.meal;

import java.math.BigDecimal;

/**
 * 菜谱营养素估算快照。
 */
public record RecipeNutritionVO(
        BigDecimal calories,
        BigDecimal proteinG,
        BigDecimal fatG,
        BigDecimal carbsG
) {
}

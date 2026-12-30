package com.yudi.backend.vo.analytics;

import java.math.BigDecimal;
import java.util.List;

/**
 * 临期浪费率、抢救率、报损原因与高频浪费食材分析视图。
 */
public record WasteAnalysisVO(
        int days,
        long consumedBatchCount,
        long discardedBatchCount,
        BigDecimal wasteRate,
        long expiringRescueCount,
        BigDecimal expiringRescueRate,
        List<NamedCountVO> discardReasonDistribution,
        List<NamedCountVO> topWastedIngredients
) {

    public record NamedCountVO(String name, long count) {
    }
}

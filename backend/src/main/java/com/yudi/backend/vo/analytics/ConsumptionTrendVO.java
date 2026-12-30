package com.yudi.backend.vo.analytics;

import java.util.List;

/**
 * 食材入库、消耗与报损趋势（面向 ECharts 折线/柱状图）。
 */
public record ConsumptionTrendVO(
        int days,
        List<String> dates,
        List<Long> inboundCounts,
        List<Long> consumeCounts,
        List<Long> discardCounts,
        long totalInboundCount,
        long totalConsumeCount,
        long totalDiscardCount
) {
}

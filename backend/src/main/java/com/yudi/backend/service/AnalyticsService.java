package com.yudi.backend.service;

import com.yudi.backend.vo.analytics.ConsumptionTrendVO;
import com.yudi.backend.vo.analytics.RecipePreferenceVO;
import com.yudi.backend.vo.analytics.WasteAnalysisVO;

/**
 * 空间库存消耗、临期浪费率与饮食偏好统计服务。
 */
public interface AnalyticsService {

    ConsumptionTrendVO getConsumptionTrend(Long spaceId, Long userId, Integer days);

    WasteAnalysisVO getWasteAnalysis(Long spaceId, Long userId, Integer days);

    RecipePreferenceVO getRecipePreference(Long spaceId, Long userId, Integer days);
}

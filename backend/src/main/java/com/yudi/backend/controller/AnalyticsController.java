package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.service.AnalyticsService;
import com.yudi.backend.vo.analytics.ConsumptionTrendVO;
import com.yudi.backend.vo.analytics.RecipePreferenceVO;
import com.yudi.backend.vo.analytics.WasteAnalysisVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ECharts 数据可视化统计分析接口控制器。
 */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/consumption-trend")
    public BaseResponse<ConsumptionTrendVO> getConsumptionTrend(
            @PathVariable Long spaceId,
            @RequestParam(required = false, defaultValue = "30") Integer days) {
        return BaseResponse.success(
                analyticsService.getConsumptionTrend(spaceId, UserContext.getUserId(), days));
    }

    @GetMapping("/waste-analysis")
    public BaseResponse<WasteAnalysisVO> getWasteAnalysis(
            @PathVariable Long spaceId,
            @RequestParam(required = false, defaultValue = "30") Integer days) {
        return BaseResponse.success(
                analyticsService.getWasteAnalysis(spaceId, UserContext.getUserId(), days));
    }

    @GetMapping("/recipe-preference")
    public BaseResponse<RecipePreferenceVO> getRecipePreference(
            @PathVariable Long spaceId,
            @RequestParam(required = false, defaultValue = "30") Integer days) {
        return BaseResponse.success(
                analyticsService.getRecipePreference(spaceId, UserContext.getUserId(), days));
    }
}

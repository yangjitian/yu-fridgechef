package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.meal.ConfirmCookRequest;
import com.yudi.backend.dto.meal.GenerateMealPlanRequest;
import com.yudi.backend.dto.meal.RateCookingRecordRequest;
import com.yudi.backend.service.MealPlanService;
import com.yudi.backend.vo.meal.ConfirmCookResultVO;
import com.yudi.backend.vo.meal.CookingRecordVO;
import com.yudi.backend.vo.meal.MealPlanDetailVO;
import com.yudi.backend.vo.meal.MealPlanSummaryVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Spring AI 动态配餐、Tool Calling 确认烹饪与烹饪记录接口控制器。
 */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}")
@RequiredArgsConstructor
public class MealPlanController {

    private final MealPlanService mealPlanService;

    @PostMapping("/meal-plans/generate")
    public BaseResponse<MealPlanDetailVO> generateMealPlan(
            @PathVariable Long spaceId,
            @Valid @RequestBody GenerateMealPlanRequest request) {
        return BaseResponse.success(mealPlanService.generateMealPlan(spaceId, UserContext.getUserId(), request));
    }

    @GetMapping("/meal-plans")
    public BaseResponse<PageResult<MealPlanSummaryVO>> pageMealPlans(
            @PathVariable Long spaceId,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return BaseResponse.success(mealPlanService.pageMealPlans(spaceId, UserContext.getUserId(), current, size));
    }

    @GetMapping("/meal-plans/{planId}")
    public BaseResponse<MealPlanDetailVO> getMealPlanDetail(
            @PathVariable Long spaceId,
            @PathVariable Long planId) {
        return BaseResponse.success(mealPlanService.getMealPlanDetail(spaceId, planId, UserContext.getUserId()));
    }

    @PostMapping("/meal-plans/{planId}/confirm-cook")
    public BaseResponse<ConfirmCookResultVO> confirmCook(
            @PathVariable Long spaceId,
            @PathVariable Long planId,
            @Valid @RequestBody(required = false) ConfirmCookRequest request) {
        return BaseResponse.success(mealPlanService.confirmCook(spaceId, planId, UserContext.getUserId(), request));
    }

    @PostMapping("/meal-plans/{planId}/cancel")
    public BaseResponse<Void> cancelMealPlan(
            @PathVariable Long spaceId,
            @PathVariable Long planId) {
        mealPlanService.cancelMealPlan(spaceId, planId, UserContext.getUserId());
        return BaseResponse.success();
    }

    @GetMapping("/cooking-records")
    public BaseResponse<PageResult<CookingRecordVO>> pageCookingRecords(
            @PathVariable Long spaceId,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return BaseResponse.success(
                mealPlanService.pageCookingRecords(spaceId, UserContext.getUserId(), current, size));
    }

    @PatchMapping("/cooking-records/{recordId}/rating")
    public BaseResponse<CookingRecordVO> rateCookingRecord(
            @PathVariable Long spaceId,
            @PathVariable Long recordId,
            @Valid @RequestBody RateCookingRecordRequest request) {
        return BaseResponse.success(
                mealPlanService.rateCookingRecord(spaceId, recordId, UserContext.getUserId(), request));
    }
}

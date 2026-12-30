package com.yudi.backend.service;

import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.meal.ConfirmCookRequest;
import com.yudi.backend.dto.meal.GenerateMealPlanRequest;
import com.yudi.backend.dto.meal.RateCookingRecordRequest;
import com.yudi.backend.vo.meal.ConfirmCookResultVO;
import com.yudi.backend.vo.meal.CookingRecordVO;
import com.yudi.backend.vo.meal.MealPlanDetailVO;
import com.yudi.backend.vo.meal.MealPlanSummaryVO;

/**
 * 动态配餐方案、Tool Calling 确认烹饪与烹饪记录服务。
 */
public interface MealPlanService {

    MealPlanDetailVO generateMealPlan(Long spaceId, Long userId, GenerateMealPlanRequest request);

    PageResult<MealPlanSummaryVO> pageMealPlans(Long spaceId, Long userId, long current, long size);

    MealPlanDetailVO getMealPlanDetail(Long spaceId, Long planId, Long userId);

    ConfirmCookResultVO confirmCook(Long spaceId, Long planId, Long userId, ConfirmCookRequest request);

    void cancelMealPlan(Long spaceId, Long planId, Long userId);

    PageResult<CookingRecordVO> pageCookingRecords(Long spaceId, Long userId, long current, long size);

    CookingRecordVO rateCookingRecord(Long spaceId, Long recordId, Long userId, RateCookingRecordRequest request);
}

package com.yudi.backend.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.RequireRole;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.mapper.AiIntakeRecordMapper;
import com.yudi.backend.mapper.CookingRecordMapper;
import com.yudi.backend.mapper.FridgeSpaceMapper;
import com.yudi.backend.mapper.IngredientDictMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.MealPlanMapper;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.vo.admin.AdminOverviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统管理员全局概览接口控制器。
 */
@RequireRole("ADMIN")
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final SysUserMapper sysUserMapper;
    private final FridgeSpaceMapper fridgeSpaceMapper;
    private final IngredientDictMapper ingredientDictMapper;
    private final InventoryItemMapper inventoryItemMapper;
    private final AiIntakeRecordMapper aiIntakeRecordMapper;
    private final MealPlanMapper mealPlanMapper;
    private final CookingRecordMapper cookingRecordMapper;

    @GetMapping("/overview")
    public BaseResponse<AdminOverviewVO> getOverview() {
        return BaseResponse.success(new AdminOverviewVO(
                safeCount(sysUserMapper.selectCount(null)),
                safeCount(fridgeSpaceMapper.selectCount(
                        new LambdaQueryWrapper<FridgeSpace>().eq(FridgeSpace::getStatus, 1))),
                safeCount(ingredientDictMapper.selectCount(
                        new LambdaQueryWrapper<IngredientDict>().isNull(IngredientDict::getSpaceId))),
                safeCount(inventoryItemMapper.selectCount(
                        new LambdaQueryWrapper<InventoryItem>().eq(InventoryItem::getStatus, "IN_STOCK"))),
                safeCount(aiIntakeRecordMapper.selectCount(null)),
                safeCount(mealPlanMapper.selectCount(null)),
                safeCount(cookingRecordMapper.selectCount(null))
        ));
    }

    private static long safeCount(Long count) {
        return count == null ? 0L : count;
    }
}

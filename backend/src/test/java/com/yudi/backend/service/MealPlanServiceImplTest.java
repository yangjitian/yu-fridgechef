package com.yudi.backend.service;

import com.yudi.backend.ai.CookingAiAgent;
import com.yudi.backend.ai.CookingTools;
import com.yudi.backend.ai.MealPlanAiGenerator;
import com.yudi.backend.ai.dto.AiMealPlanOutput;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.meal.ConfirmCookRequest;
import com.yudi.backend.dto.meal.GenerateMealPlanRequest;
import com.yudi.backend.dto.meal.RateCookingRecordRequest;
import com.yudi.backend.entity.CookingRecord;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.entity.MealPlan;
import com.yudi.backend.entity.MealPlanDish;
import com.yudi.backend.entity.SpaceMember;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.CookingRecordMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.MealPlanDishMapper;
import com.yudi.backend.mapper.MealPlanMapper;
import com.yudi.backend.mapper.ShoppingListItemMapper;
import com.yudi.backend.mapper.SpaceMemberMapper;
import com.yudi.backend.service.impl.MealPlanServiceImpl;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;
import com.yudi.backend.vo.meal.ConfirmCookResultVO;
import com.yudi.backend.vo.meal.CookingRecordVO;
import com.yudi.backend.vo.meal.MealPlanDetailVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MealPlanServiceImplTest {

    @Mock
    private MealPlanMapper mealPlanMapper;
    @Mock
    private MealPlanDishMapper mealPlanDishMapper;
    @Mock
    private CookingRecordMapper cookingRecordMapper;
    @Mock
    private SpaceMemberMapper spaceMemberMapper;
    @Mock
    private InventoryItemMapper inventoryItemMapper;
    @Mock
    private ShoppingListItemMapper shoppingListItemMapper;
    @Mock
    private SpacePermissionService spacePermissionService;
    @Mock
    private DietaryProfileService dietaryProfileService;
    @Mock
    private IngredientDictService ingredientDictService;
    @Mock
    private InventoryService inventoryService;
    @Mock
    private MealPlanAiGenerator mealPlanAiGenerator;
    @Mock
    private CookingAiAgent cookingAiAgent;
    @Mock
    private FamilyMemberService familyMemberService;

    private MealPlanServiceImpl service;
    private FridgeSpace space;

    @BeforeEach
    void setUp() {
        service = new MealPlanServiceImpl(
                mealPlanMapper,
                mealPlanDishMapper,
                cookingRecordMapper,
                spaceMemberMapper,
                inventoryItemMapper,
                shoppingListItemMapper,
                spacePermissionService,
                dietaryProfileService,
                ingredientDictService,
                inventoryService,
                mealPlanAiGenerator,
                cookingAiAgent,
                familyMemberService,
                new AssetCatalogService()
        );
        space = new FridgeSpace();
        space.setId(10L);
        space.setUrgentDays(3);
        space.setNoticeDays(7);
        lenient().when(spacePermissionService.requireMember(10L, 1L)).thenReturn(space);
    }

    @Test
    @SuppressWarnings("unchecked")
    void generateMealPlanShouldFilterExpiredAndSnapshotHardConstraints() {
        SpaceMember m1 = new SpaceMember();
        m1.setUserId(1L);
        SpaceMember m2 = new SpaceMember();
        m2.setUserId(2L);
        when(spaceMemberMapper.selectList(any())).thenReturn(List.of(m1, m2));

        // 传入非空间成员应拦截
        BusinessException nonMemberEx = assertThrows(BusinessException.class,
                () -> service.generateMealPlan(10L, 1L, new GenerateMealPlanRequest(
                        "DINNER", List.of(1L, 999L), 2, 30, true, null)));
        assertEquals(ErrorCode.PARAMETER_INVALID.getCode(), nonMemberEx.getCode());

        MergedDietaryConstraintsVO constraints = new MergedDietaryConstraintsVO(
                List.of("花生"), List.of("香菜"), List.of(), List.of("清淡"), List.of(),
                Map.of("BALANCED", 2L), 2000);
        when(dietaryProfileService.mergeConstraintsForUsers(List.of(1L, 2L))).thenReturn(constraints);

        LocalDate today = ExpiryStatusUtil.today();
        InventoryItem expiredItem = invItem(1L, "过期草莓", today.minusDays(1));
        InventoryItem urgentItem = invItem(2L, "西红柿", today.plusDays(1));
        when(inventoryItemMapper.selectList(any())).thenReturn(List.of(expiredItem, urgentItem));

        AiMealPlanOutput output = new AiMealPlanOutput(
                "优先消耗西红柿", "已严格避开花生与香菜", new BigDecimal("450"),
                List.of(new AiMealPlanOutput.DishItem(
                        "番茄炒蛋", 15, "EASY", 2,
                        List.of(new AiMealPlanOutput.IngredientUsage("西红柿", new BigDecimal("2"), "个", "SUFFICIENT")),
                        List.of("西红柿"), List.of(), List.of("切块炒制"),
                        new BigDecimal("450"), new BigDecimal("20"), new BigDecimal("25"), new BigDecimal("30")
                ))
        );
        when(mealPlanAiGenerator.generate(
                eq("DINNER"), eq(2), eq(30), eq(true), any(), eq(constraints), anyList()))
                .thenReturn(output);
        when(mealPlanMapper.insert(any(MealPlan.class))).thenAnswer(inv -> {
            MealPlan p = inv.getArgument(0);
            p.setId(500L);
            return 1;
        });
        when(mealPlanDishMapper.insert(any(MealPlanDish.class))).thenAnswer(inv -> {
            MealPlanDish d = inv.getArgument(0);
            d.setId(600L);
            return 1;
        });

        MealPlanDetailVO detail = service.generateMealPlan(10L, 1L, new GenerateMealPlanRequest(
                "dinner", null, 2, 30, true, "少油"));

        assertEquals(500L, detail.id());
        assertEquals("DRAFT", detail.status());
        assertEquals(1, detail.dishes().size());
        assertEquals("tomato-egg-chicken", detail.dishes().get(0).imageKey());
        assertEquals("/assets/recipes/tomato-egg-chicken.jpg", detail.dishes().get(0).imageUrl());
        assertEquals(List.of("花生"), detail.mergedHardConstraints().allergens());

        ArgumentCaptor<List<MealPlanAiGenerator.InventoryContextItem>> invCaptor = ArgumentCaptor.forClass(List.class);
        verify(mealPlanAiGenerator).generate(
                eq("DINNER"), eq(2), eq(30), eq(true), any(), eq(constraints), invCaptor.capture());
        assertEquals(1, invCaptor.getValue().size());
        assertEquals("西红柿", invCaptor.getValue().get(0).ingredientName());
    }

    @Test
    void generateMealPlanShouldPropagateSanitizedAiFailure() {
        SpaceMember m1 = new SpaceMember();
        m1.setUserId(1L);
        when(spaceMemberMapper.selectList(any())).thenReturn(List.of(m1));
        when(dietaryProfileService.mergeConstraintsForUsers(anyList())).thenReturn(
                new MergedDietaryConstraintsVO(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of(), null));
        when(inventoryItemMapper.selectList(any())).thenReturn(List.of());
        when(mealPlanAiGenerator.generate(any(), anyInt(), any(), anyBoolean(), any(), any(), anyList()))
                .thenThrow(new BusinessException(ErrorCode.AI_MEAL_PLAN_FAILED, "智能配餐服务暂不可用，请稍后重试"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.generateMealPlan(10L, 1L, new GenerateMealPlanRequest(
                        "LUNCH", null, 2, null, true, null)));
        assertEquals(ErrorCode.AI_MEAL_PLAN_FAILED.getCode(), ex.getCode());
    }

    @Test
    void confirmCookAndCancelShouldEnforceDraftStatusAndWriteRecords() {
        MealPlan cookedPlan = new MealPlan();
        cookedPlan.setId(500L);
        cookedPlan.setSpaceId(10L);
        cookedPlan.setStatus("COOKED");
        when(mealPlanMapper.selectById(500L)).thenReturn(cookedPlan);

        BusinessException dupConfirm = assertThrows(BusinessException.class,
                () -> service.confirmCook(10L, 500L, 1L, null));
        assertEquals(ErrorCode.MEAL_PLAN_STATUS_INVALID.getCode(), dupConfirm.getCode());

        MealPlan draftPlan = new MealPlan();
        draftPlan.setId(501L);
        draftPlan.setSpaceId(10L);
        draftPlan.setMealType("DINNER");
        draftPlan.setStatus("DRAFT");
        when(mealPlanMapper.selectById(501L)).thenReturn(draftPlan);

        MealPlanDish dish1 = new MealPlanDish();
        dish1.setId(701L);
        dish1.setMealPlanId(501L);
        dish1.setSpaceId(10L);
        dish1.setDishName("番茄炒蛋");
        dish1.setServings(2);
        dish1.setCalories(new BigDecimal("400"));
        dish1.setProteinG(new BigDecimal("20"));
        dish1.setFatG(new BigDecimal("20"));
        dish1.setCarbsG(new BigDecimal("30"));
        dish1.setSelectedForCook(true);
        when(mealPlanDishMapper.selectList(any())).thenReturn(List.of(dish1));
        when(cookingAiAgent.executeConfirmCook(eq(draftPlan), eq(List.of(dish1)), any(CookingTools.class)))
                .thenReturn("已完成扣减西红柿并补齐采购项");
        when(mealPlanMapper.updateById(any(MealPlan.class))).thenReturn(1);
        when(cookingRecordMapper.insert(any(CookingRecord.class))).thenAnswer(inv -> {
            CookingRecord r = inv.getArgument(0);
            r.setId(801L);
            return 1;
        });

        ConfirmCookResultVO result = service.confirmCook(10L, 501L, 1L, new ConfirmCookRequest(List.of(701L), "味道不错"));
        assertEquals("COOKED", result.status());
        assertEquals(1, result.cookingRecords().size());
        assertEquals("番茄炒蛋", result.cookingRecords().get(0).dishName());

        // 测试评分边界
        BusinessException badRating = assertThrows(BusinessException.class,
                () -> service.rateCookingRecord(10L, 801L, 1L, new RateCookingRecordRequest(6, null)));
        assertEquals(ErrorCode.PARAMETER_INVALID.getCode(), badRating.getCode());

        CookingRecord savedRecord = new CookingRecord();
        savedRecord.setId(801L);
        savedRecord.setSpaceId(10L);
        savedRecord.setDishName("番茄炒蛋");
        when(cookingRecordMapper.selectById(801L)).thenReturn(savedRecord);
        when(cookingRecordMapper.updateById(any(CookingRecord.class))).thenReturn(1);
        CookingRecordVO rated = service.rateCookingRecord(10L, 801L, 1L, new RateCookingRecordRequest(5, "光盘"));
        assertEquals(5, rated.rating());

        // 测试取消草稿方案
        when(mealPlanMapper.selectById(502L)).thenReturn(draftPlan);
        draftPlan.setId(502L);
        draftPlan.setStatus("DRAFT");
        service.cancelMealPlan(10L, 502L, 1L);
        verify(mealPlanMapper, org.mockito.Mockito.times(2)).updateById(any(MealPlan.class));
    }

    @Test
    void generateMealPlanShouldSupportFamilyProfileIdsAndPinnedIngredients() {
        MergedDietaryConstraintsVO familyConstraints = new MergedDietaryConstraintsVO(
                List.of("海鲜"), List.of("苦瓜"), List.of(), List.of(), List.of(),
                Map.of("FAT_LOSS", 1L), 1650);
        when(familyMemberService.mergeConstraintsByProfileIds(10L, List.of(101L, 102L)))
                .thenReturn(familyConstraints);
        when(inventoryItemMapper.selectList(any())).thenReturn(List.of());

        AiMealPlanOutput output = new AiMealPlanOutput(
                "优先消耗肥牛卷", "已严格避开海鲜", new BigDecimal("520"),
                List.of(new AiMealPlanOutput.DishItem(
                        "番茄肥牛锅", 20, "EASY", 2,
                        List.of(new AiMealPlanOutput.IngredientUsage("肥牛卷", new BigDecimal("200"), "g", "SUFFICIENT")),
                        List.of("肥牛卷"), List.of(), List.of("下锅煮沸"),
                        new BigDecimal("520"), new BigDecimal("28"), new BigDecimal("26"), new BigDecimal("35")
                ))
        );
        when(mealPlanAiGenerator.generate(
                eq("LUNCH"), eq(2), eq(30), eq(true), any(), eq(familyConstraints), anyList()))
                .thenReturn(output);
        when(mealPlanMapper.insert(any(MealPlan.class))).thenAnswer(inv -> {
            MealPlan p = inv.getArgument(0);
            p.setId(508L);
            return 1;
        });
        when(mealPlanDishMapper.insert(any(MealPlanDish.class))).thenAnswer(inv -> {
            MealPlanDish d = inv.getArgument(0);
            d.setId(608L);
            return 1;
        });

        MealPlanDetailVO detail = service.generateMealPlan(10L, 1L, new GenerateMealPlanRequest(
                "LUNCH", null, 2, 30, true, "少油少盐", List.of(101L, 102L), List.of("肥牛卷", "金针菇")));

        assertEquals(List.of("海鲜"), detail.mergedHardConstraints().allergens());
        assertEquals("tomato-beef-pot", detail.dishes().get(0).imageKey());

        ArgumentCaptor<String> extraReqCaptor = ArgumentCaptor.forClass(String.class);
        verify(mealPlanAiGenerator).generate(
                eq("LUNCH"), eq(2), eq(30), eq(true), extraReqCaptor.capture(), eq(familyConstraints), anyList());
        String promptExtra = extraReqCaptor.getValue();
        org.junit.jupiter.api.Assertions.assertTrue(promptExtra.contains("肥牛卷、金针菇"));
        org.junit.jupiter.api.Assertions.assertTrue(promptExtra.contains("少油少盐"));
    }

    private static InventoryItem invItem(Long id, String name, LocalDate expiryDate) {
        InventoryItem item = new InventoryItem();
        item.setId(id);
        item.setSpaceId(10L);
        item.setIngredientName(name);
        item.setQuantity(new BigDecimal("2"));
        item.setUnit("个");
        item.setExpiryDate(expiryDate);
        item.setStatus("IN_STOCK");
        return item;
    }
}

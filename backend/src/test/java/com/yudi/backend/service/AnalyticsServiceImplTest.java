package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.entity.CookingRecord;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.entity.InventoryLog;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.CookingRecordMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.InventoryLogMapper;
import com.yudi.backend.service.impl.AnalyticsServiceImpl;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.analytics.ConsumptionTrendVO;
import com.yudi.backend.vo.analytics.RecipePreferenceVO;
import com.yudi.backend.vo.analytics.WasteAnalysisVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceImplTest {

    @Mock
    private InventoryLogMapper inventoryLogMapper;

    @Mock
    private InventoryItemMapper inventoryItemMapper;

    @Mock
    private CookingRecordMapper cookingRecordMapper;

    @Mock
    private SpacePermissionService spacePermissionService;

    private AnalyticsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AnalyticsServiceImpl(
                inventoryLogMapper,
                inventoryItemMapper,
                cookingRecordMapper,
                spacePermissionService
        );
        lenient().when(spacePermissionService.requireMember(10L, 1L)).thenReturn(new FridgeSpace());
    }

    @Test
    void invalidDaysShouldThrowParameterInvalid() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.getConsumptionTrend(10L, 1L, 14));
        assertEquals(ErrorCode.PARAMETER_INVALID.getCode(), ex.getCode());
    }

    @Test
    void consumptionTrendShouldFillContinuousZeroDates() {
        LocalDate today = ExpiryStatusUtil.today();
        OffsetDateTime todayTime = today.atTime(12, 0).atZone(ExpiryStatusUtil.SHANGHAI_ZONE).toOffsetDateTime();
        OffsetDateTime twoDaysAgoTime = today.minusDays(2).atTime(10, 0)
                .atZone(ExpiryStatusUtil.SHANGHAI_ZONE).toOffsetDateTime();

        when(inventoryLogMapper.selectList(any())).thenReturn(List.of(
                log(1L, "西红柿", "INBOUND", "FRESH", twoDaysAgoTime),
                log(2L, "西红柿", "COOKING_DEDUCT", "URGENT", todayTime),
                log(3L, "草莓", "DISCARD", "EXPIRED", todayTime)
        ));

        ConsumptionTrendVO trend = service.getConsumptionTrend(10L, 1L, 7);
        assertEquals(7, trend.dates().size());
        assertEquals(7, trend.inboundCounts().size());
        assertEquals(1L, trend.totalInboundCount());
        assertEquals(1L, trend.totalConsumeCount());
        assertEquals(1L, trend.totalDiscardCount());
        assertEquals(1L, trend.inboundCounts().get(4));
        assertEquals(0L, trend.inboundCounts().get(5));
        assertEquals(1L, trend.consumeCounts().get(6));
        assertEquals(1L, trend.discardCounts().get(6));
    }

    @Test
    void wasteAnalysisShouldHandleZeroDenominatorAndComputeExactRates() {
        when(inventoryItemMapper.selectList(any())).thenReturn(List.of());
        when(inventoryLogMapper.selectList(any())).thenReturn(List.of());

        WasteAnalysisVO zeroVo = service.getWasteAnalysis(10L, 1L, 30);
        assertEquals(new BigDecimal("0.00"), zeroVo.wasteRate());
        assertEquals(new BigDecimal("0.00"), zeroVo.expiringRescueRate());

        InventoryItem c1 = terminalItem(1L, "CONSUMED", null);
        InventoryItem c2 = terminalItem(2L, "CONSUMED", null);
        InventoryItem c3 = terminalItem(3L, "CONSUMED", null);
        InventoryItem d1 = terminalItem(4L, "DISCARDED", "EXPIRED");
        when(inventoryItemMapper.selectList(any())).thenReturn(List.of(c1, c2, c3, d1));

        OffsetDateTime now = OffsetDateTime.now(ExpiryStatusUtil.SHANGHAI_ZONE);
        when(inventoryLogMapper.selectList(any())).thenReturn(List.of(
                log(1L, "西红柿", "COOKING_DEDUCT", "URGENT", now),
                log(2L, "黄瓜", "MANUAL_CONSUME", "NOTICE", now),
                log(3L, "大米", "COOKING_DEDUCT", "FRESH", now),
                log(4L, "草莓", "DISCARD", "EXPIRED", now)
        ));

        WasteAnalysisVO vo = service.getWasteAnalysis(10L, 1L, 30);
        assertEquals(3L, vo.consumedBatchCount());
        assertEquals(1L, vo.discardedBatchCount());
        assertEquals(new BigDecimal("25.00"), vo.wasteRate());
        assertEquals(2L, vo.expiringRescueCount());
        assertEquals(new BigDecimal("66.67"), vo.expiringRescueRate());
        assertEquals("EXPIRED", vo.discardReasonDistribution().get(0).name());
        assertEquals("草莓", vo.topWastedIngredients().get(0).name());
    }

    @Test
    void recipePreferenceShouldAggregateTopRecipesCategoryShareAndNutrition() {
        OffsetDateTime todayNoon = ExpiryStatusUtil.today().atTime(12, 0)
                .atZone(ExpiryStatusUtil.SHANGHAI_ZONE).toOffsetDateTime();

        CookingRecord r1 = cooking("番茄炒蛋", 5, new BigDecimal("400"), new BigDecimal("20"), new BigDecimal("20"), new BigDecimal("30"), todayNoon);
        CookingRecord r2 = cooking("番茄炒蛋", 4, new BigDecimal("420"), new BigDecimal("22"), new BigDecimal("20"), new BigDecimal("32"), todayNoon);
        CookingRecord r3 = cooking("清炒西兰花", null, new BigDecimal("180"), new BigDecimal("6"), new BigDecimal("8"), new BigDecimal("18"), todayNoon);

        when(cookingRecordMapper.selectList(any())).thenReturn(List.of(r1, r2, r3));
        when(inventoryLogMapper.selectList(any())).thenReturn(List.of(
                log(10L, "西红柿", "COOKING_DEDUCT", "URGENT", todayNoon),
                log(10L, "西红柿", "MANUAL_CONSUME", "FRESH", todayNoon),
                log(11L, "鸡蛋", "COOKING_DEDUCT", "FRESH", todayNoon)
        ));
        InventoryItem veg = new InventoryItem();
        veg.setId(10L);
        veg.setCategory("VEGETABLE");
        InventoryItem egg = new InventoryItem();
        egg.setId(11L);
        egg.setCategory("EGG_BEAN");
        when(inventoryItemMapper.selectList(any())).thenReturn(List.of(veg, egg));

        RecipePreferenceVO vo = service.getRecipePreference(10L, 1L, 7);
        assertEquals(2, vo.topRecipes().size());
        assertEquals(3L, vo.totalCookCount());
        assertEquals("番茄炒蛋", vo.topRecipes().get(0).dishName());
        assertEquals(2L, vo.topRecipes().get(0).cookCount());
        assertEquals(new BigDecimal("4.50"), vo.topRecipes().get(0).avgRating());

        assertEquals("VEGETABLE", vo.categoryConsumption().get(0).category());
        assertEquals(new BigDecimal("66.67"), vo.categoryConsumption().get(0).percentage());

        assertEquals(7, vo.dailyNutritionTrend().dates().size());
        assertEquals(0, vo.dailyNutritionTrend().calories().get(6).compareTo(new BigDecimal("1000")));
        assertEquals(0, vo.dailyNutritionTrend().calories().get(0).compareTo(BigDecimal.ZERO));
    }

    private static InventoryLog log(
            Long itemId, String name, String changeType, String expiryStatus, OffsetDateTime createdAt) {
        InventoryLog l = new InventoryLog();
        l.setInventoryItemId(itemId);
        l.setIngredientName(name);
        l.setChangeType(changeType);
        l.setExpiryStatusAtAction(expiryStatus);
        l.setCreatedAt(createdAt);
        return l;
    }

    private static InventoryItem terminalItem(Long id, String status, String discardReason) {
        InventoryItem item = new InventoryItem();
        item.setId(id);
        item.setStatus(status);
        item.setDiscardReason(discardReason);
        return item;
    }

    private static CookingRecord cooking(
            String dishName, Integer rating, BigDecimal cal, BigDecimal pro, BigDecimal fat, BigDecimal carb,
            OffsetDateTime cookedAt) {
        CookingRecord r = new CookingRecord();
        r.setDishName(dishName);
        r.setRating(rating);
        r.setCalories(cal);
        r.setProteinG(pro);
        r.setFatG(fat);
        r.setCarbsG(carb);
        r.setCookedAt(cookedAt);
        return r;
    }
}

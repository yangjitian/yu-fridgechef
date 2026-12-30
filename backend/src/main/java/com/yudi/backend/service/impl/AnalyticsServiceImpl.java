package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.entity.CookingRecord;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.entity.InventoryLog;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.CookingRecordMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.InventoryLogMapper;
import com.yudi.backend.service.AnalyticsService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.analytics.ConsumptionTrendVO;
import com.yudi.backend.vo.analytics.RecipePreferenceVO;
import com.yudi.backend.vo.analytics.WasteAnalysisVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 空间库存消耗、临期浪费率与饮食偏好统计服务实现（全部基于东八区连续日期轴）。
 */
@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements AnalyticsService {

    private static final Set<Integer> ALLOWED_DAYS = Set.of(7, 30, 90);
    private static final int DEFAULT_DAYS = 30;
    private static final Set<String> CONSUME_TYPES = Set.of("COOKING_DEDUCT", "MANUAL_CONSUME");
    private static final Set<String> EXPIRING_RESCUE_STATUSES = Set.of(
            ExpiryStatusUtil.STATUS_NOTICE, ExpiryStatusUtil.STATUS_URGENT);

    private final InventoryLogMapper inventoryLogMapper;
    private final InventoryItemMapper inventoryItemMapper;
    private final CookingRecordMapper cookingRecordMapper;
    private final SpacePermissionService spacePermissionService;

    @Override
    public ConsumptionTrendVO getConsumptionTrend(Long spaceId, Long userId, Integer days) {
        spacePermissionService.requireMember(spaceId, userId);
        TimeWindow window = buildWindow(days);

        List<InventoryLog> logs = inventoryLogMapper.selectList(
                new LambdaQueryWrapper<InventoryLog>()
                        .eq(InventoryLog::getSpaceId, spaceId)
                        .ge(InventoryLog::getCreatedAt, window.startTime())
                        .lt(InventoryLog::getCreatedAt, window.endTime())
        );

        Map<String, Long> inboundByDay = new HashMap<>();
        Map<String, Long> consumeByDay = new HashMap<>();
        Map<String, Long> discardByDay = new HashMap<>();

        for (InventoryLog log : logs) {
            if (log.getCreatedAt() == null) {
                continue;
            }
            String day = toShanghaiDateKey(log.getCreatedAt());
            String type = log.getChangeType();
            if ("INBOUND".equals(type)) {
                inboundByDay.merge(day, 1L, Long::sum);
            } else if (CONSUME_TYPES.contains(type)) {
                consumeByDay.merge(day, 1L, Long::sum);
            } else if ("DISCARD".equals(type)) {
                discardByDay.merge(day, 1L, Long::sum);
            }
        }

        List<Long> inboundCounts = new ArrayList<>(window.dates().size());
        List<Long> consumeCounts = new ArrayList<>(window.dates().size());
        List<Long> discardCounts = new ArrayList<>(window.dates().size());
        long totalInbound = 0L;
        long totalConsume = 0L;
        long totalDiscard = 0L;

        for (String date : window.dates()) {
            long inCnt = inboundByDay.getOrDefault(date, 0L);
            long conCnt = consumeByDay.getOrDefault(date, 0L);
            long disCnt = discardByDay.getOrDefault(date, 0L);
            inboundCounts.add(inCnt);
            consumeCounts.add(conCnt);
            discardCounts.add(disCnt);
            totalInbound += inCnt;
            totalConsume += conCnt;
            totalDiscard += disCnt;
        }

        return new ConsumptionTrendVO(
                window.days(),
                window.dates(),
                inboundCounts,
                consumeCounts,
                discardCounts,
                totalInbound,
                totalConsume,
                totalDiscard
        );
    }

    @Override
    public WasteAnalysisVO getWasteAnalysis(Long spaceId, Long userId, Integer days) {
        spacePermissionService.requireMember(spaceId, userId);
        TimeWindow window = buildWindow(days);

        List<InventoryItem> terminalItems = inventoryItemMapper.selectList(
                new LambdaQueryWrapper<InventoryItem>()
                        .eq(InventoryItem::getSpaceId, spaceId)
                        .in(InventoryItem::getStatus, List.of("CONSUMED", "DISCARDED"))
                        .ge(InventoryItem::getUpdatedAt, window.startTime())
                        .lt(InventoryItem::getUpdatedAt, window.endTime())
        );

        long consumedBatchCount = 0L;
        long discardedBatchCount = 0L;
        Map<String, Long> reasonMap = new HashMap<>();

        for (InventoryItem item : terminalItems) {
            if ("CONSUMED".equals(item.getStatus())) {
                consumedBatchCount++;
            } else if ("DISCARDED".equals(item.getStatus())) {
                discardedBatchCount++;
                String reason = StringUtils.hasText(item.getDiscardReason()) ? item.getDiscardReason() : "OTHER";
                reasonMap.merge(reason, 1L, Long::sum);
            }
        }

        List<InventoryLog> actionLogs = inventoryLogMapper.selectList(
                new LambdaQueryWrapper<InventoryLog>()
                        .eq(InventoryLog::getSpaceId, spaceId)
                        .in(InventoryLog::getChangeType, List.of("COOKING_DEDUCT", "MANUAL_CONSUME", "DISCARD"))
                        .ge(InventoryLog::getCreatedAt, window.startTime())
                        .lt(InventoryLog::getCreatedAt, window.endTime())
        );

        long expiringRescueCount = 0L;
        long discardLogCount = 0L;
        Map<String, Long> wastedIngredientMap = new HashMap<>();

        for (InventoryLog log : actionLogs) {
            if (CONSUME_TYPES.contains(log.getChangeType())) {
                if (EXPIRING_RESCUE_STATUSES.contains(log.getExpiryStatusAtAction())) {
                    expiringRescueCount++;
                }
            } else if ("DISCARD".equals(log.getChangeType())) {
                discardLogCount++;
                String name = StringUtils.hasText(log.getIngredientName()) ? log.getIngredientName() : "未知食材";
                wastedIngredientMap.merge(name, 1L, Long::sum);
            }
        }

        BigDecimal wasteRate = calcPercent(discardedBatchCount, consumedBatchCount + discardedBatchCount);
        BigDecimal expiringRescueRate = calcPercent(expiringRescueCount, expiringRescueCount + discardLogCount);

        List<WasteAnalysisVO.NamedCountVO> discardReasonDistribution = toSortedNamedCounts(reasonMap, Integer.MAX_VALUE);
        List<WasteAnalysisVO.NamedCountVO> topWastedIngredients = toSortedNamedCounts(wastedIngredientMap, 10);

        return new WasteAnalysisVO(
                window.days(),
                consumedBatchCount,
                discardedBatchCount,
                wasteRate,
                expiringRescueCount,
                expiringRescueRate,
                discardReasonDistribution,
                topWastedIngredients
        );
    }

    @Override
    public RecipePreferenceVO getRecipePreference(Long spaceId, Long userId, Integer days) {
        spacePermissionService.requireMember(spaceId, userId);
        TimeWindow window = buildWindow(days);

        List<CookingRecord> cookingRecords = cookingRecordMapper.selectList(
                new LambdaQueryWrapper<CookingRecord>()
                        .eq(CookingRecord::getSpaceId, spaceId)
                        .ge(CookingRecord::getCookedAt, window.startTime())
                        .lt(CookingRecord::getCookedAt, window.endTime())
        );

        List<RecipePreferenceVO.RecipeRankVO> topRecipes = buildTopRecipes(cookingRecords);
        RecipePreferenceVO.DailyNutritionTrendVO nutritionTrend = buildNutritionTrend(window.dates(), cookingRecords);
        List<RecipePreferenceVO.CategoryShareVO> categoryConsumption = buildCategoryConsumption(spaceId, window);

        return new RecipePreferenceVO(
                window.days(),
                topRecipes,
                categoryConsumption,
                nutritionTrend,
                cookingRecords.size()
        );
    }

    private List<RecipePreferenceVO.RecipeRankVO> buildTopRecipes(List<CookingRecord> records) {
        Map<String, List<CookingRecord>> grouped = records.stream()
                .filter(r -> StringUtils.hasText(r.getDishName()))
                .collect(Collectors.groupingBy(CookingRecord::getDishName));

        return grouped.entrySet().stream()
                .map(entry -> {
                    List<CookingRecord> list = entry.getValue();
                    long ratingSum = 0L;
                    long ratingCount = 0L;
                    for (CookingRecord r : list) {
                        if (r.getRating() != null) {
                            ratingSum += r.getRating();
                            ratingCount++;
                        }
                    }
                    BigDecimal avgRating = ratingCount > 0
                            ? BigDecimal.valueOf(ratingSum).divide(BigDecimal.valueOf(ratingCount), 2, RoundingMode.HALF_UP)
                            : null;
                    return new RecipePreferenceVO.RecipeRankVO(entry.getKey(), list.size(), avgRating);
                })
                .sorted(Comparator
                        .comparingLong(RecipePreferenceVO.RecipeRankVO::cookCount).reversed()
                        .thenComparing(RecipePreferenceVO.RecipeRankVO::dishName))
                .limit(10)
                .toList();
    }

    private RecipePreferenceVO.DailyNutritionTrendVO buildNutritionTrend(
            List<String> dates, List<CookingRecord> records) {
        Map<String, BigDecimal[]> nutritionByDay = new HashMap<>();
        for (CookingRecord r : records) {
            if (r.getCookedAt() == null) {
                continue;
            }
            String day = toShanghaiDateKey(r.getCookedAt());
            BigDecimal[] acc = nutritionByDay.computeIfAbsent(day, k -> new BigDecimal[]{
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            acc[0] = acc[0].add(zeroIfNull(r.getCalories()));
            acc[1] = acc[1].add(zeroIfNull(r.getProteinG()));
            acc[2] = acc[2].add(zeroIfNull(r.getFatG()));
            acc[3] = acc[3].add(zeroIfNull(r.getCarbsG()));
        }

        List<BigDecimal> calories = new ArrayList<>(dates.size());
        List<BigDecimal> proteinG = new ArrayList<>(dates.size());
        List<BigDecimal> fatG = new ArrayList<>(dates.size());
        List<BigDecimal> carbsG = new ArrayList<>(dates.size());

        for (String date : dates) {
            BigDecimal[] acc = nutritionByDay.get(date);
            if (acc == null) {
                calories.add(BigDecimal.ZERO);
                proteinG.add(BigDecimal.ZERO);
                fatG.add(BigDecimal.ZERO);
                carbsG.add(BigDecimal.ZERO);
            } else {
                calories.add(acc[0]);
                proteinG.add(acc[1]);
                fatG.add(acc[2]);
                carbsG.add(acc[3]);
            }
        }
        return new RecipePreferenceVO.DailyNutritionTrendVO(dates, calories, proteinG, fatG, carbsG);
    }

    private List<RecipePreferenceVO.CategoryShareVO> buildCategoryConsumption(Long spaceId, TimeWindow window) {
        List<InventoryLog> consumeLogs = inventoryLogMapper.selectList(
                new LambdaQueryWrapper<InventoryLog>()
                        .eq(InventoryLog::getSpaceId, spaceId)
                        .in(InventoryLog::getChangeType, CONSUME_TYPES)
                        .ge(InventoryLog::getCreatedAt, window.startTime())
                        .lt(InventoryLog::getCreatedAt, window.endTime())
        );
        if (consumeLogs.isEmpty()) {
            return List.of();
        }

        List<Long> itemIds = consumeLogs.stream()
                .map(InventoryLog::getInventoryItemId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, String> categoryByItemId = itemIds.isEmpty()
                ? Map.of()
                : inventoryItemMapper.selectList(
                        new LambdaQueryWrapper<InventoryItem>().in(InventoryItem::getId, itemIds)
                ).stream().collect(Collectors.toMap(
                        InventoryItem::getId,
                        i -> StringUtils.hasText(i.getCategory()) ? i.getCategory() : "OTHER",
                        (a, b) -> a));

        Map<String, Long> categoryCounts = new HashMap<>();
        for (InventoryLog log : consumeLogs) {
            String category = categoryByItemId.getOrDefault(log.getInventoryItemId(), "OTHER");
            categoryCounts.merge(category, 1L, Long::sum);
        }

        long total = consumeLogs.size();
        return categoryCounts.entrySet().stream()
                .map(e -> new RecipePreferenceVO.CategoryShareVO(
                        e.getKey(), e.getValue(), calcPercent(e.getValue(), total)))
                .sorted(Comparator
                        .comparingLong(RecipePreferenceVO.CategoryShareVO::count).reversed()
                        .thenComparing(RecipePreferenceVO.CategoryShareVO::category))
                .toList();
    }

    private TimeWindow buildWindow(Integer rawDays) {
        int days = rawDays == null ? DEFAULT_DAYS : rawDays;
        ThrowUtils.throwIf(!ALLOWED_DAYS.contains(days),
                ErrorCode.PARAMETER_INVALID, "统计时间窗口仅支持 7 / 30 / 90 天");

        LocalDate endDate = ExpiryStatusUtil.today();
        LocalDate startDate = endDate.minusDays(days - 1L);
        List<String> dates = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            dates.add(startDate.plusDays(i).toString());
        }
        OffsetDateTime startTime = startDate.atStartOfDay(ExpiryStatusUtil.SHANGHAI_ZONE).toOffsetDateTime();
        OffsetDateTime endTime = endDate.plusDays(1L).atStartOfDay(ExpiryStatusUtil.SHANGHAI_ZONE).toOffsetDateTime();
        return new TimeWindow(days, dates, startTime, endTime);
    }

    private static BigDecimal calcPercent(long numerator, long denominator) {
        if (denominator <= 0L || numerator <= 0L) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(numerator)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private static List<WasteAnalysisVO.NamedCountVO> toSortedNamedCounts(Map<String, Long> map, int limit) {
        return map.entrySet().stream()
                .map(e -> new WasteAnalysisVO.NamedCountVO(e.getKey(), e.getValue()))
                .sorted(Comparator
                        .comparingLong(WasteAnalysisVO.NamedCountVO::count).reversed()
                        .thenComparing(WasteAnalysisVO.NamedCountVO::name))
                .limit(limit)
                .toList();
    }

    private static String toShanghaiDateKey(OffsetDateTime time) {
        return time.atZoneSameInstant(ExpiryStatusUtil.SHANGHAI_ZONE).toLocalDate().toString();
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private record TimeWindow(int days, List<String> dates, OffsetDateTime startTime, OffsetDateTime endTime) {
    }
}

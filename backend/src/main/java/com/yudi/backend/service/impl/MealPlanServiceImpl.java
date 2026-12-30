package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yudi.backend.ai.CookingAiAgent;
import com.yudi.backend.ai.CookingTools;
import com.yudi.backend.ai.MealPlanAiGenerator;
import com.yudi.backend.ai.dto.AiMealPlanOutput;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.common.PageResult;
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
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.CookingRecordMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.MealPlanDishMapper;
import com.yudi.backend.mapper.MealPlanMapper;
import com.yudi.backend.mapper.ShoppingListItemMapper;
import com.yudi.backend.mapper.SpaceMemberMapper;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.service.DietaryProfileService;
import com.yudi.backend.service.FamilyMemberService;
import com.yudi.backend.service.IngredientDictService;
import com.yudi.backend.service.InventoryService;
import com.yudi.backend.service.MealPlanService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.util.JsonUtils;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;
import com.yudi.backend.vo.meal.ConfirmCookResultVO;
import com.yudi.backend.vo.meal.CookingRecordVO;
import com.yudi.backend.vo.meal.MealPlanDetailVO;
import com.yudi.backend.vo.meal.MealPlanDishVO;
import com.yudi.backend.vo.meal.MealPlanSummaryVO;
import com.yudi.backend.vo.meal.ToolExecutionSummaryVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 动态配餐方案、Tool Calling 确认烹饪与烹饪记录服务实现。
 */
@Service
public class MealPlanServiceImpl implements MealPlanService {

    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_COOKED = "COOKED";
    private static final String STATUS_CANCELLED = "CANCELLED";
    private static final Set<String> VALID_MEAL_TYPES = Set.of("BREAKFAST", "LUNCH", "DINNER", "SNACK");
    private static final Set<String> VALID_DIFFICULTIES = Set.of("EASY", "MEDIUM", "HARD");

    private final MealPlanMapper mealPlanMapper;
    private final MealPlanDishMapper mealPlanDishMapper;
    private final CookingRecordMapper cookingRecordMapper;
    private final SpaceMemberMapper spaceMemberMapper;
    private final InventoryItemMapper inventoryItemMapper;
    private final ShoppingListItemMapper shoppingListItemMapper;
    private final SpacePermissionService spacePermissionService;
    private final DietaryProfileService dietaryProfileService;
    private final IngredientDictService ingredientDictService;
    private final InventoryService inventoryService;
    private final MealPlanAiGenerator mealPlanAiGenerator;
    private final CookingAiAgent cookingAiAgent;
    private final FamilyMemberService familyMemberService;
    private final AssetCatalogService assetCatalogService;

    public MealPlanServiceImpl(
            MealPlanMapper mealPlanMapper,
            MealPlanDishMapper mealPlanDishMapper,
            CookingRecordMapper cookingRecordMapper,
            SpaceMemberMapper spaceMemberMapper,
            InventoryItemMapper inventoryItemMapper,
            ShoppingListItemMapper shoppingListItemMapper,
            SpacePermissionService spacePermissionService,
            DietaryProfileService dietaryProfileService,
            IngredientDictService ingredientDictService,
            InventoryService inventoryService,
            MealPlanAiGenerator mealPlanAiGenerator,
            CookingAiAgent cookingAiAgent) {
        this(mealPlanMapper, mealPlanDishMapper, cookingRecordMapper, spaceMemberMapper,
                inventoryItemMapper, shoppingListItemMapper, spacePermissionService,
                dietaryProfileService, ingredientDictService, inventoryService,
                mealPlanAiGenerator, cookingAiAgent, null, null);
    }

    @Autowired
    public MealPlanServiceImpl(
            MealPlanMapper mealPlanMapper,
            MealPlanDishMapper mealPlanDishMapper,
            CookingRecordMapper cookingRecordMapper,
            SpaceMemberMapper spaceMemberMapper,
            InventoryItemMapper inventoryItemMapper,
            ShoppingListItemMapper shoppingListItemMapper,
            SpacePermissionService spacePermissionService,
            DietaryProfileService dietaryProfileService,
            IngredientDictService ingredientDictService,
            InventoryService inventoryService,
            MealPlanAiGenerator mealPlanAiGenerator,
            CookingAiAgent cookingAiAgent,
            FamilyMemberService familyMemberService,
            AssetCatalogService assetCatalogService) {
        this.mealPlanMapper = mealPlanMapper;
        this.mealPlanDishMapper = mealPlanDishMapper;
        this.cookingRecordMapper = cookingRecordMapper;
        this.spaceMemberMapper = spaceMemberMapper;
        this.inventoryItemMapper = inventoryItemMapper;
        this.shoppingListItemMapper = shoppingListItemMapper;
        this.spacePermissionService = spacePermissionService;
        this.dietaryProfileService = dietaryProfileService;
        this.ingredientDictService = ingredientDictService;
        this.inventoryService = inventoryService;
        this.mealPlanAiGenerator = mealPlanAiGenerator;
        this.cookingAiAgent = cookingAiAgent;
        this.familyMemberService = familyMemberService;
        this.assetCatalogService = assetCatalogService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MealPlanDetailVO generateMealPlan(Long spaceId, Long userId, GenerateMealPlanRequest request) {
        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(request == null || !StringUtils.hasText(request.mealType()), ErrorCode.PARAMETER_NULL);

        String mealType = normalizeMealType(request.mealType());
        int dishCount = request.dishCount() == null ? 3 : request.dishCount();
        ThrowUtils.throwIf(dishCount < 1 || dishCount > 8,
                ErrorCode.PARAMETER_INVALID, "单次推荐菜品数量须在 1~8 道之间");
        boolean preferExpiring = request.preferExpiring() == null || request.preferExpiring();

        boolean useFamilyProfiles = request.memberProfileIds() != null && !request.memberProfileIds().isEmpty();
        List<Long> participants;
        MergedDietaryConstraintsVO constraints;
        if (useFamilyProfiles) {
            ThrowUtils.throwIf(familyMemberService == null, ErrorCode.SYSTEM_ERROR, "家庭成员档案服务未就绪");
            participants = request.memberProfileIds().stream().filter(id -> id != null).distinct().toList();
            constraints = familyMemberService.mergeConstraintsByProfileIds(spaceId, participants);
        } else {
            participants = resolveParticipants(spaceId, request.participantUserIds());
            constraints = dietaryProfileService.mergeConstraintsForUsers(participants);
        }

        LocalDate today = ExpiryStatusUtil.today();
        List<InventoryItem> inStockItems = inventoryItemMapper.selectList(
                new LambdaQueryWrapper<InventoryItem>()
                        .eq(InventoryItem::getSpaceId, spaceId)
                        .eq(InventoryItem::getStatus, "IN_STOCK")
                        .gt(InventoryItem::getQuantity, BigDecimal.ZERO)
                        .orderByAsc(InventoryItem::getExpiryDate)
                        .orderByAsc(InventoryItem::getId)
        );
        List<MealPlanAiGenerator.InventoryContextItem> availableInventory = new ArrayList<>();
        for (InventoryItem item : inStockItems) {
            String expiryStatus = ExpiryStatusUtil.resolveStatus(
                    item.getExpiryDate(), today, space.getUrgentDays(), space.getNoticeDays());
            // 已过期食材严禁推荐参与配餐
            if (ExpiryStatusUtil.STATUS_EXPIRED.equals(expiryStatus)) {
                continue;
            }
            long daysRemaining = ExpiryStatusUtil.calculateDaysRemaining(item.getExpiryDate(), today);
            availableInventory.add(new MealPlanAiGenerator.InventoryContextItem(
                    item.getIngredientName(),
                    item.getQuantity(),
                    item.getUnit(),
                    item.getExpiryDate(),
                    daysRemaining,
                    expiryStatus
            ));
        }

        String effectiveExtraRequirement = buildEffectiveExtraRequirement(
                request.pinnedIngredients(), request.extraRequirement());

        AiMealPlanOutput aiOutput = mealPlanAiGenerator.generate(
                mealType,
                dishCount,
                request.maxCookMinutes(),
                preferExpiring,
                effectiveExtraRequirement,
                constraints,
                availableInventory
        );
        if (aiOutput == null || aiOutput.dishes() == null || aiOutput.dishes().isEmpty()) {
            throw new BusinessException(ErrorCode.AI_MEAL_PLAN_FAILED, "未能生成有效配餐方案，请稍后重试");
        }

        MealPlan plan = new MealPlan();
        plan.setSpaceId(spaceId);
        plan.setCreatedBy(userId);
        plan.setMealType(mealType);
        plan.setParticipantUserIds(JsonUtils.toJson(participants));
        plan.setMergedHardConstraints(JsonUtils.toJson(constraints));
        plan.setPreferExpiring(preferExpiring);
        plan.setMaxCookMinutes(request.maxCookMinutes());
        plan.setExtraRequirement(StringUtils.hasText(request.extraRequirement()) ? request.extraRequirement().trim() : null);
        plan.setPlanSummary(truncate(aiOutput.planSummary(), 1000));
        plan.setSafetyNotes(truncate(aiOutput.safetyNotes(), 1000));
        plan.setTotalCalories(nonNegative(aiOutput.totalCalories()));
        plan.setStatus(STATUS_DRAFT);

        int inserted = mealPlanMapper.insert(plan);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "保存配餐方案失败");

        List<MealPlanDishVO> dishVOs = new ArrayList<>(aiOutput.dishes().size());
        for (AiMealPlanOutput.DishItem dishItem : aiOutput.dishes()) {
            if (dishItem == null || !StringUtils.hasText(dishItem.dishName())) {
                continue;
            }
            MealPlanDish dish = new MealPlanDish();
            dish.setMealPlanId(plan.getId());
            dish.setSpaceId(spaceId);
            dish.setDishName(truncate(dishItem.dishName().trim(), 120));
            dish.setCookMinutes(dishItem.cookMinutes() != null && dishItem.cookMinutes() > 0 ? dishItem.cookMinutes() : 20);
            dish.setDifficulty(normalizeDifficulty(dishItem.difficulty()));
            dish.setServings(dishItem.servings() != null && dishItem.servings() > 0 ? dishItem.servings() : 2);
            dish.setIngredientsJson(JsonUtils.toJson(safeList(dishItem.ingredients())));
            dish.setExpiringUsedJson(JsonUtils.toJson(safeList(dishItem.expiringUsed())));
            dish.setShortagesJson(JsonUtils.toJson(safeList(dishItem.shortages())));
            dish.setStepsJson(JsonUtils.toJson(safeList(dishItem.steps())));
            dish.setCalories(nonNegative(dishItem.calories()));
            dish.setProteinG(nonNegative(dishItem.proteinG()));
            dish.setFatG(nonNegative(dishItem.fatG()));
            dish.setCarbsG(nonNegative(dishItem.carbsG()));
            dish.setSelectedForCook(true);

            mealPlanDishMapper.insert(dish);
            dishVOs.add(toDishVO(dish));
        }
        ThrowUtils.throwIf(dishVOs.isEmpty(), ErrorCode.AI_MEAL_PLAN_FAILED, "未能生成有效菜品明细，请重试");

        return MealPlanDetailVO.from(plan, dishVOs);
    }

    @Override
    public PageResult<MealPlanSummaryVO> pageMealPlans(Long spaceId, Long userId, long current, long size) {
        spacePermissionService.requireMember(spaceId, userId);

        long safeCurrent = Math.max(current, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);

        Page<MealPlan> page = mealPlanMapper.selectPage(
                new Page<>(safeCurrent, safeSize),
                new LambdaQueryWrapper<MealPlan>()
                        .eq(MealPlan::getSpaceId, spaceId)
                        .orderByDesc(MealPlan::getCreatedAt)
                        .orderByDesc(MealPlan::getId)
        );
        List<MealPlanSummaryVO> records = page.getRecords().stream().map(MealPlanSummaryVO::from).toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public MealPlanDetailVO getMealPlanDetail(Long spaceId, Long planId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        MealPlan plan = requireSpacePlan(spaceId, planId);
        List<MealPlanDishVO> dishes = listPlanDishes(planId).stream().map(this::toDishVO).toList();
        return MealPlanDetailVO.from(plan, dishes);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ConfirmCookResultVO confirmCook(Long spaceId, Long planId, Long userId, ConfirmCookRequest request) {
        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);
        MealPlan plan = requireSpacePlan(spaceId, planId);
        ThrowUtils.throwIf(!STATUS_DRAFT.equals(plan.getStatus()),
                ErrorCode.MEAL_PLAN_STATUS_INVALID, "仅草稿状态的配餐方案可执行确认烹饪");

        List<MealPlanDish> allDishes = listPlanDishes(planId);
        ThrowUtils.throwIf(allDishes.isEmpty(), ErrorCode.MEAL_PLAN_STATUS_INVALID, "配餐方案下暂无菜品");

        List<MealPlanDish> selectedDishes = resolveAndPersistSelectedDishes(allDishes, request);

        boolean skipShoppingList = request != null && Boolean.TRUE.equals(request.skipShoppingList());
        CookingTools tools = new CookingTools(
                spaceId,
                userId,
                planId,
                space,
                inventoryItemMapper,
                ingredientDictService,
                inventoryService,
                shoppingListItemMapper,
                skipShoppingList
        );
        String aiSummary = cookingAiAgent.executeConfirmCook(plan, selectedDishes, tools);

        ToolExecutionSummaryVO summaryVO = new ToolExecutionSummaryVO(
                aiSummary,
                tools.getDeductedBatches(),
                tools.getAppendedShoppingItems()
        );
        MealPlan planUpdate = new MealPlan();
        planUpdate.setId(planId);
        planUpdate.setStatus(STATUS_COOKED);
        planUpdate.setToolExecutionSummary(JsonUtils.toJson(summaryVO));
        int updated = mealPlanMapper.updateById(planUpdate);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新配餐方案状态失败");

        String deductedJson = JsonUtils.toJson(tools.getDeductedBatches());
        String shortageJson = JsonUtils.toJson(tools.getAppendedShoppingItems());
        String notes = request != null && StringUtils.hasText(request.notes()) ? request.notes().trim() : null;
        OffsetDateTime cookedAt = OffsetDateTime.now(ExpiryStatusUtil.SHANGHAI_ZONE);

        List<CookingRecordVO> recordVOs = new ArrayList<>(selectedDishes.size());
        for (MealPlanDish dish : selectedDishes) {
            CookingRecord record = new CookingRecord();
            record.setSpaceId(spaceId);
            record.setMealPlanId(planId);
            record.setDishName(dish.getDishName());
            record.setOperatorId(userId);
            record.setServings(dish.getServings());
            record.setCalories(dish.getCalories());
            record.setProteinG(dish.getProteinG());
            record.setFatG(dish.getFatG());
            record.setCarbsG(dish.getCarbsG());
            record.setDeductedItemsJson(deductedJson);
            record.setShortageItemsJson(shortageJson);
            record.setNotes(notes);
            record.setCookedAt(cookedAt);
            cookingRecordMapper.insert(record);
            recordVOs.add(toCookingRecordVO(record));
        }

        return new ConfirmCookResultVO(
                planId,
                STATUS_COOKED,
                aiSummary,
                tools.getDeductedBatches(),
                tools.getAppendedShoppingItems(),
                recordVOs
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelMealPlan(Long spaceId, Long planId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        MealPlan plan = requireSpacePlan(spaceId, planId);
        ThrowUtils.throwIf(!STATUS_DRAFT.equals(plan.getStatus()),
                ErrorCode.MEAL_PLAN_STATUS_INVALID, "仅草稿状态的配餐方案可取消");

        MealPlan toUpdate = new MealPlan();
        toUpdate.setId(planId);
        toUpdate.setStatus(STATUS_CANCELLED);
        int updated = mealPlanMapper.updateById(toUpdate);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "取消配餐方案失败");
    }

    @Override
    public PageResult<CookingRecordVO> pageCookingRecords(Long spaceId, Long userId, long current, long size) {
        spacePermissionService.requireMember(spaceId, userId);

        long safeCurrent = Math.max(current, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);

        Page<CookingRecord> page = cookingRecordMapper.selectPage(
                new Page<>(safeCurrent, safeSize),
                new LambdaQueryWrapper<CookingRecord>()
                        .eq(CookingRecord::getSpaceId, spaceId)
                        .orderByDesc(CookingRecord::getCookedAt)
                        .orderByDesc(CookingRecord::getId)
        );
        List<CookingRecordVO> records = page.getRecords().stream().map(this::toCookingRecordVO).toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CookingRecordVO rateCookingRecord(
            Long spaceId, Long recordId, Long userId, RateCookingRecordRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(request == null || request.rating() == null, ErrorCode.PARAMETER_NULL);
        ThrowUtils.throwIf(request.rating() < 1 || request.rating() > 5,
                ErrorCode.PARAMETER_INVALID, "评分范围为 1~5 星");

        ThrowUtils.throwIf(recordId == null, ErrorCode.PARAMETER_NULL, "烹饪记录 ID 不能为空");
        CookingRecord existing = cookingRecordMapper.selectById(recordId);
        ThrowUtils.throwIf(existing == null, ErrorCode.NOT_FOUND, "烹饪记录不存在");
        ThrowUtils.throwIf(!spaceId.equals(existing.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);

        existing.setRating(request.rating());
        if (request.notes() != null) {
            existing.setNotes(request.notes().trim());
        }
        int updated = cookingRecordMapper.updateById(existing);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新烹饪评分失败");

        CookingRecord latest = cookingRecordMapper.selectById(recordId);
        return toCookingRecordVO(latest == null ? existing : latest);
    }

    private MealPlanDishVO toDishVO(MealPlanDish dish) {
        return MealPlanDishVO.from(dish,
                AssetCatalogService.orDefault(assetCatalogService).resolveRecipe(dish.getDishName()));
    }

    private CookingRecordVO toCookingRecordVO(CookingRecord record) {
        return CookingRecordVO.from(record,
                AssetCatalogService.orDefault(assetCatalogService).resolveRecipe(record.getDishName()));
    }

    private static String buildEffectiveExtraRequirement(List<String> pinnedIngredients, String extraRequirement) {
        List<String> pinned = pinnedIngredients == null ? Collections.emptyList()
                : pinnedIngredients.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .toList();
        String trimmedExtra = StringUtils.hasText(extraRequirement) ? extraRequirement.trim() : null;
        if (pinned.isEmpty()) {
            return trimmedExtra;
        }
        String pinnedClause = "【指定优先消耗食材（请优先围绕这些食材推荐菜谱）】" + String.join("、", pinned);
        return trimmedExtra == null ? pinnedClause : pinnedClause + "\n" + trimmedExtra;
    }

    private List<Long> resolveParticipants(Long spaceId, List<Long> requestedUserIds) {
        Set<Long> spaceMemberIds = spaceMemberMapper.selectList(
                        new LambdaQueryWrapper<SpaceMember>().eq(SpaceMember::getSpaceId, spaceId)
                ).stream()
                .map(SpaceMember::getUserId)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (requestedUserIds == null || requestedUserIds.isEmpty()) {
            return new ArrayList<>(spaceMemberIds);
        }
        List<Long> dedup = requestedUserIds.stream().filter(id -> id != null).distinct().toList();
        ThrowUtils.throwIf(dedup.isEmpty(), ErrorCode.PARAMETER_INVALID, "参与成员列表不能为空");
        ThrowUtils.throwIf(!spaceMemberIds.containsAll(dedup),
                ErrorCode.PARAMETER_INVALID, "部分用餐成员不属于当前空间");
        return dedup;
    }

    private List<MealPlanDish> resolveAndPersistSelectedDishes(
            List<MealPlanDish> allDishes, ConfirmCookRequest request) {
        boolean hasFilter = request != null && request.dishIds() != null && !request.dishIds().isEmpty();
        if (!hasFilter) {
            for (MealPlanDish dish : allDishes) {
                if (!Boolean.TRUE.equals(dish.getSelectedForCook())) {
                    dish.setSelectedForCook(true);
                    mealPlanDishMapper.updateById(dish);
                }
            }
            return allDishes;
        }

        Set<Long> requestedSet = new LinkedHashSet<>(request.dishIds());
        Set<Long> validIds = allDishes.stream().map(MealPlanDish::getId).collect(Collectors.toSet());
        ThrowUtils.throwIf(!validIds.containsAll(requestedSet),
                ErrorCode.PARAMETER_INVALID, "部分选中菜品不属于当前配餐方案");

        List<MealPlanDish> selected = new ArrayList<>();
        for (MealPlanDish dish : allDishes) {
            boolean shouldSelect = requestedSet.contains(dish.getId());
            if (!Boolean.valueOf(shouldSelect).equals(dish.getSelectedForCook())) {
                dish.setSelectedForCook(shouldSelect);
                mealPlanDishMapper.updateById(dish);
            }
            if (shouldSelect) {
                selected.add(dish);
            }
        }
        ThrowUtils.throwIf(selected.isEmpty(), ErrorCode.PARAMETER_INVALID, "请至少选择一道菜品进行烹饪");
        return selected;
    }

    private MealPlan requireSpacePlan(Long spaceId, Long planId) {
        ThrowUtils.throwIf(planId == null, ErrorCode.PARAMETER_NULL, "配餐方案 ID 不能为空");
        MealPlan plan = mealPlanMapper.selectById(planId);
        ThrowUtils.throwIf(plan == null, ErrorCode.MEAL_PLAN_NOT_FOUND);
        ThrowUtils.throwIf(!spaceId.equals(plan.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);
        return plan;
    }

    private List<MealPlanDish> listPlanDishes(Long planId) {
        return mealPlanDishMapper.selectList(
                new LambdaQueryWrapper<MealPlanDish>()
                        .eq(MealPlanDish::getMealPlanId, planId)
                        .orderByAsc(MealPlanDish::getId)
        );
    }

    private static String normalizeMealType(String rawMealType) {
        String normalized = rawMealType.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_MEAL_TYPES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "餐次仅支持 BREAKFAST / LUNCH / DINNER / SNACK");
        return normalized;
    }

    private static String normalizeDifficulty(String rawDifficulty) {
        if (!StringUtils.hasText(rawDifficulty)) {
            return "EASY";
        }
        String normalized = rawDifficulty.trim().toUpperCase(Locale.ROOT);
        return VALID_DIFFICULTIES.contains(normalized) ? normalized : "EASY";
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        return (value == null || value.compareTo(BigDecimal.ZERO) < 0) ? BigDecimal.ZERO : value;
    }

    private static <T> List<T> safeList(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen);
    }
}

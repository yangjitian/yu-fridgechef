package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yudi.backend.ai.CookingTools;
import com.yudi.backend.ai.dto.AiMealPlanOutput;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.meal.DirectCookRequest;
import com.yudi.backend.dto.meal.SaveFavoriteRecipeRequest;
import com.yudi.backend.entity.CookingRecord;
import com.yudi.backend.entity.FavoriteRecipe;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.entity.MealPlanDish;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.CookingRecordMapper;
import com.yudi.backend.mapper.FavoriteRecipeMapper;
import com.yudi.backend.mapper.MealPlanDishMapper;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.service.FavoriteRecipeService;
import com.yudi.backend.service.IngredientDictService;
import com.yudi.backend.service.InventoryService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.util.JsonUtils;
import com.yudi.backend.vo.inventory.FifoDeductedBatchVO;
import com.yudi.backend.vo.inventory.FifoDeductionResultVO;
import com.yudi.backend.vo.meal.CookingRecordVO;
import com.yudi.backend.vo.meal.DirectCookResultVO;
import com.yudi.backend.vo.meal.FavoriteRecipeVO;
import com.yudi.backend.vo.meal.RecipeNutritionVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 空间收藏菜谱服务实现。
 */
@Service
public class FavoriteRecipeServiceImpl implements FavoriteRecipeService {

    private static final Set<String> VALID_DIFFICULTIES = Set.of("EASY", "MEDIUM", "HARD");

    private final FavoriteRecipeMapper favoriteRecipeMapper;
    private final MealPlanDishMapper mealPlanDishMapper;
    private final SpacePermissionService spacePermissionService;
    private final InventoryService inventoryService;
    private final IngredientDictService ingredientDictService;
    private final CookingRecordMapper cookingRecordMapper;
    private final AssetCatalogService assetCatalogService;

    public FavoriteRecipeServiceImpl(
            FavoriteRecipeMapper favoriteRecipeMapper,
            MealPlanDishMapper mealPlanDishMapper,
            SpacePermissionService spacePermissionService) {
        this(favoriteRecipeMapper, mealPlanDishMapper, spacePermissionService,
                null, null, null, null);
    }

    @Autowired
    public FavoriteRecipeServiceImpl(
            FavoriteRecipeMapper favoriteRecipeMapper,
            MealPlanDishMapper mealPlanDishMapper,
            SpacePermissionService spacePermissionService,
            InventoryService inventoryService,
            IngredientDictService ingredientDictService,
            CookingRecordMapper cookingRecordMapper,
            AssetCatalogService assetCatalogService) {
        this.favoriteRecipeMapper = favoriteRecipeMapper;
        this.mealPlanDishMapper = mealPlanDishMapper;
        this.spacePermissionService = spacePermissionService;
        this.inventoryService = inventoryService;
        this.ingredientDictService = ingredientDictService;
        this.cookingRecordMapper = cookingRecordMapper;
        this.assetCatalogService = assetCatalogService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FavoriteRecipeVO saveFavorite(Long spaceId, Long userId, SaveFavoriteRecipeRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);

        FavoriteRecipe recipe = new FavoriteRecipe();
        recipe.setSpaceId(spaceId);
        recipe.setCreatedBy(userId);

        if (request.mealPlanDishId() != null) {
            MealPlanDish dish = mealPlanDishMapper.selectById(request.mealPlanDishId());
            ThrowUtils.throwIf(dish == null, ErrorCode.NOT_FOUND, "配餐菜品不存在");
            ThrowUtils.throwIf(!spaceId.equals(dish.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);

            recipe.setDishName(dish.getDishName());
            recipe.setCookMinutes(dish.getCookMinutes());
            recipe.setDifficulty(dish.getDifficulty());
            recipe.setIngredientsJson(dish.getIngredientsJson());
            recipe.setStepsJson(dish.getStepsJson());
            recipe.setNutritionJson(JsonUtils.toJson(new RecipeNutritionVO(
                    dish.getCalories(), dish.getProteinG(), dish.getFatG(), dish.getCarbsG())));
            recipe.setSourceMealPlanId(dish.getMealPlanId());
        } else {
            ThrowUtils.throwIf(!StringUtils.hasText(request.dishName()), ErrorCode.PARAMETER_NULL, "菜品名称不能为空");
            recipe.setDishName(request.dishName().trim());
            recipe.setCookMinutes(request.cookMinutes() != null && request.cookMinutes() > 0 ? request.cookMinutes() : 20);
            recipe.setDifficulty(normalizeDifficulty(request.difficulty()));
            recipe.setIngredientsJson(JsonUtils.toJson(
                    request.ingredients() == null ? Collections.emptyList() : request.ingredients()));
            recipe.setStepsJson(JsonUtils.toJson(
                    request.steps() == null ? Collections.emptyList() : request.steps()));
            RecipeNutritionVO nutrition = request.nutrition() != null
                    ? request.nutrition()
                    : new RecipeNutritionVO(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
            recipe.setNutritionJson(JsonUtils.toJson(nutrition));
        }

        recipe.setTagsJson(JsonUtils.toJson(
                request.tags() == null ? Collections.emptyList() : request.tags()));

        Long duplicateCount = favoriteRecipeMapper.selectCount(
                new LambdaQueryWrapper<FavoriteRecipe>()
                        .eq(FavoriteRecipe::getSpaceId, spaceId)
                        .eq(FavoriteRecipe::getDishName, recipe.getDishName())
        );
        ThrowUtils.throwIf(duplicateCount != null && duplicateCount > 0,
                ErrorCode.OPERATION_FAILED, "该菜谱已在收藏夹中，请勿重复收藏");

        int inserted = favoriteRecipeMapper.insert(recipe);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "收藏菜谱失败");
        return toFavoriteVO(recipe);
    }

    @Override
    public PageResult<FavoriteRecipeVO> pageFavorites(
            Long spaceId, Long userId, String keyword, long current, long size) {
        spacePermissionService.requireMember(spaceId, userId);

        long safeCurrent = Math.max(current, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);

        LambdaQueryWrapper<FavoriteRecipe> wrapper = new LambdaQueryWrapper<FavoriteRecipe>()
                .eq(FavoriteRecipe::getSpaceId, spaceId);
        if (StringUtils.hasText(keyword)) {
            wrapper.like(FavoriteRecipe::getDishName, keyword.trim());
        }
        wrapper.orderByDesc(FavoriteRecipe::getCreatedAt).orderByDesc(FavoriteRecipe::getId);

        Page<FavoriteRecipe> page = favoriteRecipeMapper.selectPage(new Page<>(safeCurrent, safeSize), wrapper);
        List<FavoriteRecipeVO> records = page.getRecords().stream().map(this::toFavoriteVO).toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFavorite(Long spaceId, Long id, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMETER_NULL, "收藏菜谱 ID 不能为空");

        FavoriteRecipe existing = favoriteRecipeMapper.selectById(id);
        ThrowUtils.throwIf(existing == null, ErrorCode.NOT_FOUND, "收藏菜谱不存在");
        ThrowUtils.throwIf(!spaceId.equals(existing.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);

        int deleted = favoriteRecipeMapper.deleteById(id);
        ThrowUtils.throwIf(deleted <= 0, ErrorCode.OPERATION_FAILED, "取消收藏失败");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DirectCookResultVO cookFavorite(Long spaceId, Long id, Long userId, DirectCookRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMETER_NULL, "收藏菜谱 ID 不能为空");
        ThrowUtils.throwIf(inventoryService == null || cookingRecordMapper == null,
                ErrorCode.SYSTEM_ERROR, "直烹扣库服务未就绪");

        FavoriteRecipe recipe = favoriteRecipeMapper.selectById(id);
        ThrowUtils.throwIf(recipe == null, ErrorCode.NOT_FOUND, "收藏菜谱不存在");
        ThrowUtils.throwIf(!spaceId.equals(recipe.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);

        int servings = (request != null && request.servings() != null) ? request.servings() : 1;
        ThrowUtils.throwIf(servings < 1 || servings > 20,
                ErrorCode.PARAMETER_INVALID, "烹饪份数须在 1~20 之间");
        BigDecimal scaleFactor = BigDecimal.valueOf(servings);

        List<AiMealPlanOutput.IngredientUsage> ingredients = JsonUtils.fromJsonList(
                recipe.getIngredientsJson(), AiMealPlanOutput.IngredientUsage.class);

        List<FifoDeductedBatchVO> deductedBatches = new ArrayList<>();
        List<CookingTools.AppendedShoppingItemVO> shortageItems = new ArrayList<>();

        for (AiMealPlanOutput.IngredientUsage usage : ingredients) {
            if (usage == null || !StringUtils.hasText(usage.name())
                    || usage.quantity() == null || usage.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            String ingredientName = usage.name().trim();
            BigDecimal requiredQty = usage.quantity().multiply(scaleFactor);
            IngredientDict dict = ingredientDictService == null
                    ? null
                    : ingredientDictService.matchByNameOrAlias(spaceId, ingredientName);

            FifoDeductionResultVO fifoResult = inventoryService.deductByIngredientFifo(
                    spaceId,
                    userId,
                    ingredientName,
                    dict != null ? dict.getId() : null,
                    requiredQty,
                    "FAVORITE_RECIPE",
                    recipe.getId()
            );
            if (fifoResult != null && fifoResult.deductedBatches() != null) {
                deductedBatches.addAll(fifoResult.deductedBatches());
            }
            if (fifoResult != null && fifoResult.shortageQuantity() != null
                    && fifoResult.shortageQuantity().compareTo(BigDecimal.ZERO) > 0) {
                String unit = StringUtils.hasText(usage.unit())
                        ? usage.unit().trim()
                        : (dict != null && StringUtils.hasText(dict.getDefaultUnit()) ? dict.getDefaultUnit() : "份");
                shortageItems.add(new CookingTools.AppendedShoppingItemVO(
                        null, ingredientName, fifoResult.shortageQuantity(), unit, false));
            }
        }

        RecipeNutritionVO baseNutrition = JsonUtils.fromJson(recipe.getNutritionJson(), RecipeNutritionVO.class);
        CookingRecord record = new CookingRecord();
        record.setSpaceId(spaceId);
        record.setMealPlanId(null);
        record.setDishName(recipe.getDishName());
        record.setOperatorId(userId);
        record.setServings(servings);
        record.setCalories(scaleNutrition(baseNutrition != null ? baseNutrition.calories() : null, scaleFactor));
        record.setProteinG(scaleNutrition(baseNutrition != null ? baseNutrition.proteinG() : null, scaleFactor));
        record.setFatG(scaleNutrition(baseNutrition != null ? baseNutrition.fatG() : null, scaleFactor));
        record.setCarbsG(scaleNutrition(baseNutrition != null ? baseNutrition.carbsG() : null, scaleFactor));
        record.setDeductedItemsJson(JsonUtils.toJson(deductedBatches));
        record.setShortageItemsJson(JsonUtils.toJson(shortageItems));
        record.setNotes(request != null && StringUtils.hasText(request.notes()) ? request.notes().trim() : null);
        record.setCookedAt(OffsetDateTime.now(ExpiryStatusUtil.SHANGHAI_ZONE));

        int inserted = cookingRecordMapper.insert(record);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "保存烹饪记录失败");

        AssetCatalogService.AssetMatch match = AssetCatalogService.orDefault(assetCatalogService)
                .resolveRecipe(recipe.getDishName());
        CookingRecordVO recordVO = CookingRecordVO.from(record, match);
        return new DirectCookResultVO(
                List.copyOf(deductedBatches),
                List.copyOf(shortageItems),
                recordVO,
                match.imageKey(),
                match.imageUrl()
        );
    }

    private FavoriteRecipeVO toFavoriteVO(FavoriteRecipe recipe) {
        return FavoriteRecipeVO.from(recipe,
                AssetCatalogService.orDefault(assetCatalogService).resolveRecipe(recipe.getDishName()));
    }

    private static BigDecimal scaleNutrition(BigDecimal base, BigDecimal factor) {
        if (base == null || base.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return base.multiply(factor);
    }

    private static String normalizeDifficulty(String rawDifficulty) {
        if (!StringUtils.hasText(rawDifficulty)) {
            return "EASY";
        }
        String normalized = rawDifficulty.trim().toUpperCase(Locale.ROOT);
        return VALID_DIFFICULTIES.contains(normalized) ? normalized : "EASY";
    }
}

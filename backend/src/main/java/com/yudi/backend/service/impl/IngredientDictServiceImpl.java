package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.ingredient.SaveIngredientRequest;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.IngredientDictMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.service.IngredientDictService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.vo.ingredient.IngredientDictVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 标准食材字典与空间私有食材服务实现。
 */
@Service
public class IngredientDictServiceImpl implements IngredientDictService {

    public static final Set<String> VALID_CATEGORIES = Set.of(
            "VEGETABLE", "FRUIT", "MEAT", "SEAFOOD", "DAIRY",
            "EGG_BEAN", "GRAIN", "SEASONING", "FROZEN_PROCESSED", "BEVERAGE", "OTHER"
    );
    public static final Set<String> VALID_ZONES = Set.of("FRIDGE", "FREEZER", "PANTRY");

    private final IngredientDictMapper ingredientDictMapper;
    private final InventoryItemMapper inventoryItemMapper;
    private final SpacePermissionService spacePermissionService;
    private final AssetCatalogService assetCatalogService;

    public IngredientDictServiceImpl(
            IngredientDictMapper ingredientDictMapper,
            InventoryItemMapper inventoryItemMapper,
            SpacePermissionService spacePermissionService) {
        this(ingredientDictMapper, inventoryItemMapper, spacePermissionService, null);
    }

    @Autowired
    public IngredientDictServiceImpl(
            IngredientDictMapper ingredientDictMapper,
            InventoryItemMapper inventoryItemMapper,
            SpacePermissionService spacePermissionService,
            AssetCatalogService assetCatalogService) {
        this.ingredientDictMapper = ingredientDictMapper;
        this.inventoryItemMapper = inventoryItemMapper;
        this.spacePermissionService = spacePermissionService;
        this.assetCatalogService = assetCatalogService;
    }

    @Override
    public PageResult<IngredientDictVO> pageIngredients(
            Long userId, Long spaceId, String keyword, String category, Boolean enabledOnly, long current, long size) {
        if (spaceId != null) {
            spacePermissionService.requireMember(spaceId, userId);
        }

        long safeCurrent = Math.max(current, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);
        boolean onlyEnabled = !UserContext.isAdmin() || !Boolean.FALSE.equals(enabledOnly);

        LambdaQueryWrapper<IngredientDict> wrapper = new LambdaQueryWrapper<>();
        if (spaceId != null) {
            wrapper.and(w -> w.isNull(IngredientDict::getSpaceId).or().eq(IngredientDict::getSpaceId, spaceId));
        } else {
            wrapper.isNull(IngredientDict::getSpaceId);
        }
        if (onlyEnabled) {
            wrapper.eq(IngredientDict::getEnabled, true);
        }
        if (StringUtils.hasText(category)) {
            wrapper.eq(IngredientDict::getCategory, normalizeCategory(category));
        }
        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim() + "%";
            wrapper.and(w -> w.apply("standard_name ILIKE {0} OR aliases::text ILIKE {0}", pattern));
        }
        wrapper.orderByAsc(IngredientDict::getId);

        Page<IngredientDict> page = ingredientDictMapper.selectPage(new Page<>(safeCurrent, safeSize), wrapper);
        List<IngredientDictVO> records = page.getRecords().stream().map(this::toDictVO).toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IngredientDictVO createSpaceIngredient(Long spaceId, Long userId, SaveIngredientRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        return createIngredient(spaceId, userId, request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IngredientDictVO updateSpaceIngredient(Long spaceId, Long id, Long userId, SaveIngredientRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        IngredientDict existing = requireIngredient(id);
        ThrowUtils.throwIf(!spaceId.equals(existing.getSpaceId()),
                ErrorCode.NO_PERMISSION, "仅可修改当前空间自定义食材");
        return updateIngredient(existing, spaceId, request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IngredientDictVO updateSpaceIngredientStatus(Long spaceId, Long id, Long userId, boolean enabled) {
        spacePermissionService.requireMember(spaceId, userId);
        IngredientDict existing = requireIngredient(id);
        ThrowUtils.throwIf(!spaceId.equals(existing.getSpaceId()),
                ErrorCode.NO_PERMISSION, "仅可启停当前空间自定义食材");
        return updateEnabled(existing, enabled);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IngredientDictVO createGlobalIngredient(SaveIngredientRequest request) {
        return createIngredient(null, UserContext.getUserId(), request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IngredientDictVO updateGlobalIngredient(Long id, SaveIngredientRequest request) {
        IngredientDict existing = requireIngredient(id);
        ThrowUtils.throwIf(existing.getSpaceId() != null,
                ErrorCode.NO_PERMISSION, "管理端仅可维护全局标准食材");
        return updateIngredient(existing, null, request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IngredientDictVO updateGlobalIngredientStatus(Long id, boolean enabled) {
        IngredientDict existing = requireIngredient(id);
        ThrowUtils.throwIf(existing.getSpaceId() != null,
                ErrorCode.NO_PERMISSION, "管理端仅可启停全局标准食材");
        return updateEnabled(existing, enabled);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteGlobalIngredient(Long id) {
        IngredientDict existing = requireIngredient(id);
        ThrowUtils.throwIf(existing.getSpaceId() != null,
                ErrorCode.NO_PERMISSION, "管理端仅可删除全局标准食材");

        Long refCount = inventoryItemMapper.selectCount(
                new LambdaQueryWrapper<InventoryItem>().eq(InventoryItem::getIngredientId, id)
        );
        ThrowUtils.throwIf(refCount != null && refCount > 0, ErrorCode.INGREDIENT_IN_USE);

        int deleted = ingredientDictMapper.deleteById(id);
        ThrowUtils.throwIf(deleted <= 0, ErrorCode.OPERATION_FAILED, "删除食材字典失败");
    }

    @Override
    public IngredientDict matchByNameOrAlias(Long spaceId, String rawName) {
        if (!StringUtils.hasText(rawName)) {
            return null;
        }
        String target = rawName.trim();
        String targetLower = target.toLowerCase(Locale.ROOT);

        LambdaQueryWrapper<IngredientDict> wrapper = new LambdaQueryWrapper<IngredientDict>()
                .eq(IngredientDict::getEnabled, true);
        if (spaceId != null) {
            wrapper.and(w -> w.isNull(IngredientDict::getSpaceId).or().eq(IngredientDict::getSpaceId, spaceId));
        } else {
            wrapper.isNull(IngredientDict::getSpaceId);
        }

        // 同等级匹配时优先命中空间私有食材，再命中全局标准食材
        List<IngredientDict> candidates = ingredientDictMapper.selectList(wrapper).stream()
                .sorted(Comparator
                        .comparing((IngredientDict d) -> d.getSpaceId() == null)
                        .thenComparing(IngredientDict::getId))
                .toList();

        for (IngredientDict item : candidates) {
            if (item.getStandardName() != null && item.getStandardName().trim().equalsIgnoreCase(target)) {
                return item;
            }
        }
        for (IngredientDict item : candidates) {
            if (hasExactAlias(item.getAliases(), target)) {
                return item;
            }
        }
        for (IngredientDict item : candidates) {
            if (hasContainsMatch(item, targetLower)) {
                return item;
            }
        }
        return null;
    }

    private IngredientDictVO createIngredient(Long spaceId, Long operatorId, SaveIngredientRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);
        String name = request.standardName().trim();
        ensureUniqueName(spaceId, name, null);

        IngredientDict entity = new IngredientDict();
        entity.setSpaceId(spaceId);
        applyRequestFields(entity, name, request);
        entity.setEnabled(true);
        entity.setCreatedBy(operatorId);

        int inserted = ingredientDictMapper.insert(entity);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "新增食材字典失败");
        return toDictVO(ingredientDictMapper.selectById(entity.getId()));
    }

    private IngredientDictVO updateIngredient(IngredientDict existing, Long spaceId, SaveIngredientRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);
        String name = request.standardName().trim();
        ensureUniqueName(spaceId, name, existing.getId());

        applyRequestFields(existing, name, request);
        int updated = ingredientDictMapper.updateById(existing);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新食材字典失败");
        return toDictVO(ingredientDictMapper.selectById(existing.getId()));
    }

    private IngredientDictVO updateEnabled(IngredientDict existing, boolean enabled) {
        IngredientDict toUpdate = new IngredientDict();
        toUpdate.setId(existing.getId());
        toUpdate.setEnabled(enabled);
        int updated = ingredientDictMapper.updateById(toUpdate);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新食材状态失败");
        return toDictVO(ingredientDictMapper.selectById(existing.getId()));
    }

    private IngredientDictVO toDictVO(IngredientDict dict) {
        if (dict == null) {
            return null;
        }
        return IngredientDictVO.from(dict,
                AssetCatalogService.orDefault(assetCatalogService)
                        .resolveIngredient(dict.getStandardName(), dict.getAliases()));
    }

    private void applyRequestFields(IngredientDict entity, String standardName, SaveIngredientRequest request) {
        entity.setStandardName(standardName);
        entity.setAliases(normalizeAliases(request.aliases()));
        entity.setCategory(normalizeCategory(request.category()));
        entity.setDefaultZone(normalizeZone(request.defaultZone()));
        ThrowUtils.throwIf(request.defaultShelfLifeDays() == null || request.defaultShelfLifeDays() <= 0,
                ErrorCode.PARAMETER_INVALID, "默认保质天数必须大于 0");
        entity.setDefaultShelfLifeDays(request.defaultShelfLifeDays());
        entity.setDefaultUnit(request.defaultUnit().trim());

        BigDecimal ratio = request.unitGramRatio() == null ? BigDecimal.ONE : request.unitGramRatio();
        ThrowUtils.throwIf(ratio.compareTo(BigDecimal.ZERO) <= 0,
                ErrorCode.PARAMETER_INVALID, "单位折算克重必须大于 0");
        entity.setUnitGramRatio(ratio);

        entity.setCaloriesPer100g(nonNegativeOrZero(request.caloriesPer100g(), "热量"));
        entity.setProteinPer100g(nonNegativeOrZero(request.proteinPer100g(), "蛋白质"));
        entity.setFatPer100g(nonNegativeOrZero(request.fatPer100g(), "脂肪"));
        entity.setCarbsPer100g(nonNegativeOrZero(request.carbsPer100g(), "碳水"));
    }

    private void ensureUniqueName(Long spaceId, String standardName, Long excludeId) {
        LambdaQueryWrapper<IngredientDict> wrapper = new LambdaQueryWrapper<IngredientDict>()
                .eq(IngredientDict::getStandardName, standardName);
        if (spaceId == null) {
            wrapper.isNull(IngredientDict::getSpaceId);
        } else {
            wrapper.eq(IngredientDict::getSpaceId, spaceId);
        }
        if (excludeId != null) {
            wrapper.ne(IngredientDict::getId, excludeId);
        }
        Long count = ingredientDictMapper.selectCount(wrapper);
        ThrowUtils.throwIf(count != null && count > 0, ErrorCode.INGREDIENT_ALREADY_EXISTS);
    }

    private IngredientDict requireIngredient(Long id) {
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMETER_NULL, "食材字典 ID 不能为空");
        IngredientDict dict = ingredientDictMapper.selectById(id);
        ThrowUtils.throwIf(dict == null, ErrorCode.INGREDIENT_NOT_FOUND);
        return dict;
    }

    private static String normalizeCategory(String rawCategory) {
        ThrowUtils.throwIf(!StringUtils.hasText(rawCategory), ErrorCode.PARAMETER_NULL, "食材分类不能为空");
        String normalized = rawCategory.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_CATEGORIES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "不支持的食材分类：" + rawCategory);
        return normalized;
    }

    private static String normalizeZone(String rawZone) {
        if (!StringUtils.hasText(rawZone)) {
            return "FRIDGE";
        }
        String normalized = rawZone.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_ZONES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "存储温区仅支持 FRIDGE / FREEZER / PANTRY");
        return normalized;
    }

    private static List<String> normalizeAliases(List<String> aliases) {
        if (aliases == null || aliases.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> dedup = new LinkedHashSet<>();
        for (String alias : aliases) {
            if (StringUtils.hasText(alias)) {
                dedup.add(alias.trim());
            }
        }
        return new ArrayList<>(dedup);
    }

    private static BigDecimal nonNegativeOrZero(BigDecimal value, String fieldLabel) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        ThrowUtils.throwIf(value.compareTo(BigDecimal.ZERO) < 0,
                ErrorCode.PARAMETER_INVALID, fieldLabel + "不能为负数");
        return value;
    }

    private static boolean hasExactAlias(List<String> aliases, String target) {
        if (aliases == null || aliases.isEmpty()) {
            return false;
        }
        for (String alias : aliases) {
            if (alias != null && alias.trim().equalsIgnoreCase(target)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasContainsMatch(IngredientDict item, String targetLower) {
        if (containsPair(item.getStandardName(), targetLower)) {
            return true;
        }
        if (item.getAliases() == null) {
            return false;
        }
        for (String alias : item.getAliases()) {
            if (containsPair(alias, targetLower)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsPair(String candidate, String targetLower) {
        if (!StringUtils.hasText(candidate)) {
            return false;
        }
        String candLower = candidate.trim().toLowerCase(Locale.ROOT);
        return candLower.contains(targetLower) || targetLower.contains(candLower);
    }
}

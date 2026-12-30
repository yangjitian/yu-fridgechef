package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.inventory.BatchInboundRequest;
import com.yudi.backend.dto.inventory.InboundInventoryItemRequest;
import com.yudi.backend.dto.shopping.CheckoutShoppingListRequest;
import com.yudi.backend.dto.shopping.CreateShoppingItemRequest;
import com.yudi.backend.dto.shopping.UpdateShoppingItemRequest;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.entity.ShoppingListItem;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.IngredientDictMapper;
import com.yudi.backend.mapper.ShoppingListItemMapper;
import com.yudi.backend.service.IngredientDictService;
import com.yudi.backend.service.InventoryService;
import com.yudi.backend.service.ShoppingListService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.inventory.InventoryItemVO;
import com.yudi.backend.vo.shopping.ShoppingCheckoutResultVO;
import com.yudi.backend.vo.shopping.ShoppingListBoardVO;
import com.yudi.backend.vo.shopping.ShoppingListItemVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 空间智能采购清单与一键入库服务实现。
 */
@Service
@RequiredArgsConstructor
public class ShoppingListServiceImpl implements ShoppingListService {

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_PURCHASED = "PURCHASED";
    private static final String STATUS_IMPORTED = "IMPORTED";
    private static final Set<String> VALID_STATUSES = Set.of(STATUS_PENDING, STATUS_PURCHASED, STATUS_IMPORTED);
    private static final Set<String> VALID_SOURCE_TYPES = Set.of("MEAL_SHORTAGE", "LOW_STOCK", "MANUAL");
    private static final int DEFAULT_SHELF_LIFE_DAYS = 7;

    private final ShoppingListItemMapper shoppingListItemMapper;
    private final IngredientDictMapper ingredientDictMapper;
    private final IngredientDictService ingredientDictService;
    private final InventoryService inventoryService;
    private final SpacePermissionService spacePermissionService;

    @Override
    public ShoppingListBoardVO getBoard(
            Long spaceId, Long userId, String status, String sourceType, String keyword) {
        spacePermissionService.requireMember(spaceId, userId);

        String filterStatus = normalizeQueryStatus(status);
        String filterSource = normalizeQuerySourceType(sourceType);
        String kwLower = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase(Locale.ROOT) : null;

        List<ShoppingListItem> allItems = shoppingListItemMapper.selectList(
                new LambdaQueryWrapper<ShoppingListItem>()
                        .eq(ShoppingListItem::getSpaceId, spaceId)
                        .orderByDesc(ShoppingListItem::getCreatedAt)
                        .orderByDesc(ShoppingListItem::getId)
        );

        long pendingCount = 0L;
        long purchasedCount = 0L;
        long importedCount = 0L;
        List<ShoppingListItem> filtered = new ArrayList<>();

        for (ShoppingListItem item : allItems) {
            switch (item.getStatus()) {
                case STATUS_PENDING -> pendingCount++;
                case STATUS_PURCHASED -> purchasedCount++;
                case STATUS_IMPORTED -> importedCount++;
                default -> {
                    // 忽略异常状态计数
                }
            }
            if (!"ALL".equals(filterStatus) && !filterStatus.equals(item.getStatus())) {
                continue;
            }
            if (filterSource != null && !filterSource.equals(item.getSourceType())) {
                continue;
            }
            if (kwLower != null && (item.getIngredientName() == null
                    || !item.getIngredientName().toLowerCase(Locale.ROOT).contains(kwLower))) {
                continue;
            }
            filtered.add(item);
        }

        filtered.sort(Comparator.comparingInt(item -> statusRank(item.getStatus())));
        List<ShoppingListItemVO> itemVOs = filtered.stream().map(ShoppingListItemVO::from).toList();
        return new ShoppingListBoardVO(pendingCount, purchasedCount, importedCount, itemVOs);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShoppingListItemVO createManualItem(Long spaceId, Long userId, CreateShoppingItemRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(request == null || request.quantity() == null, ErrorCode.PARAMETER_NULL);
        ThrowUtils.throwIf(request.quantity().compareTo(BigDecimal.ZERO) <= 0,
                ErrorCode.PARAMETER_INVALID, "采购数量必须大于 0");

        if (request.assignedTo() != null) {
            ThrowUtils.throwIf(spacePermissionService.findMember(spaceId, request.assignedTo()) == null,
                    ErrorCode.PARAMETER_INVALID, "指派成员不属于当前空间");
        }

        IngredientDict dict = resolveDictForItem(spaceId, request.ingredientId(), request.ingredientName());
        String name = StringUtils.hasText(request.ingredientName())
                ? request.ingredientName().trim()
                : (dict != null ? dict.getStandardName() : null);
        ThrowUtils.throwIf(!StringUtils.hasText(name), ErrorCode.PARAMETER_NULL, "食材名称不能为空");

        String category = StringUtils.hasText(request.category())
                ? normalizeCategory(request.category())
                : (dict != null ? dict.getCategory() : "OTHER");
        String unit = StringUtils.hasText(request.unit())
                ? request.unit().trim()
                : (dict != null ? dict.getDefaultUnit() : "份");
        String remark = StringUtils.hasText(request.remark()) ? request.remark().trim() : null;

        ShoppingListItem existingPending = shoppingListItemMapper.selectOne(
                new LambdaQueryWrapper<ShoppingListItem>()
                        .eq(ShoppingListItem::getSpaceId, spaceId)
                        .eq(ShoppingListItem::getStatus, STATUS_PENDING)
                        .eq(ShoppingListItem::getIngredientName, name)
                        .eq(ShoppingListItem::getUnit, unit)
                        .last("LIMIT 1")
        );
        if (existingPending != null) {
            existingPending.setQuantity(existingPending.getQuantity().add(request.quantity()));
            if (request.assignedTo() != null) {
                existingPending.setAssignedTo(request.assignedTo());
            }
            if (remark != null) {
                existingPending.setRemark(remark);
            }
            int updated = shoppingListItemMapper.updateById(existingPending);
            ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "合并采购项失败");
            return ShoppingListItemVO.from(existingPending);
        }

        ShoppingListItem item = new ShoppingListItem();
        item.setSpaceId(spaceId);
        item.setIngredientId(dict != null ? dict.getId() : null);
        item.setIngredientName(name);
        item.setCategory(category);
        item.setQuantity(request.quantity());
        item.setUnit(unit);
        item.setSourceType("MANUAL");
        item.setStatus(STATUS_PENDING);
        item.setAssignedTo(request.assignedTo());
        item.setRemark(remark);
        item.setCreatedBy(userId);

        int inserted = shoppingListItemMapper.insert(item);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "添加采购项失败");
        return ShoppingListItemVO.from(item);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShoppingListItemVO updateItem(Long spaceId, Long id, Long userId, UpdateShoppingItemRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);

        ShoppingListItem existing = requireSpaceItem(spaceId, id);
        ThrowUtils.throwIf(STATUS_IMPORTED.equals(existing.getStatus()),
                ErrorCode.OPERATION_FAILED, "已转入库存的采购项不允许编辑");

        if (request.quantity() != null) {
            ThrowUtils.throwIf(request.quantity().compareTo(BigDecimal.ZERO) <= 0,
                    ErrorCode.PARAMETER_INVALID, "采购数量必须大于 0");
            existing.setQuantity(request.quantity());
        }
        if (request.unit() != null) {
            ThrowUtils.throwIf(request.unit().isBlank(), ErrorCode.PARAMETER_INVALID, "计量单位不能为空白字符");
            existing.setUnit(request.unit().trim());
        }
        if (request.category() != null) {
            existing.setCategory(normalizeCategory(request.category()));
        }
        if (request.assignedTo() != null) {
            ThrowUtils.throwIf(spacePermissionService.findMember(spaceId, request.assignedTo()) == null,
                    ErrorCode.PARAMETER_INVALID, "指派成员不属于当前空间");
            existing.setAssignedTo(request.assignedTo());
        }
        if (request.remark() != null) {
            existing.setRemark(request.remark().trim());
        }

        int updated = shoppingListItemMapper.updateById(existing);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新采购项失败");
        return ShoppingListItemVO.from(existing);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShoppingListItemVO togglePurchased(Long spaceId, Long id, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        ShoppingListItem existing = requireSpaceItem(spaceId, id);
        ThrowUtils.throwIf(STATUS_IMPORTED.equals(existing.getStatus()),
                ErrorCode.OPERATION_FAILED, "已转入库存的采购项不允许回退状态");

        if (STATUS_PENDING.equals(existing.getStatus())) {
            existing.setStatus(STATUS_PURCHASED);
            existing.setPurchasedBy(userId);
            existing.setPurchasedAt(OffsetDateTime.now(ExpiryStatusUtil.SHANGHAI_ZONE));
        } else {
            existing.setStatus(STATUS_PENDING);
            existing.setPurchasedBy(null);
            existing.setPurchasedAt(null);
        }

        int updated = shoppingListItemMapper.updateById(existing);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "切换采购状态失败");
        return ShoppingListItemVO.from(existing);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteItem(Long spaceId, Long id, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        requireSpaceItem(spaceId, id);
        int deleted = shoppingListItemMapper.deleteById(id);
        ThrowUtils.throwIf(deleted <= 0, ErrorCode.OPERATION_FAILED, "删除采购项失败");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShoppingCheckoutResultVO checkoutToInventory(
            Long spaceId, Long userId, CheckoutShoppingListRequest request) {
        spacePermissionService.requireMember(spaceId, userId);

        List<ShoppingListItem> targetItems = resolvePurchasedItemsForCheckout(spaceId, request);
        ThrowUtils.throwIf(targetItems.isEmpty(), ErrorCode.PARAMETER_ERROR, "暂无可转入库存的已采购食材");

        Map<Long, CheckoutShoppingListRequest.OverrideItem> overrideMap = buildOverrideMap(request);
        LocalDate today = ExpiryStatusUtil.today();
        Map<Long, IngredientDict> dictCache = new HashMap<>();
        List<InboundInventoryItemRequest> inboundItems = new ArrayList<>(targetItems.size());

        for (ShoppingListItem item : targetItems) {
            IngredientDict dict = loadDictForCheckout(spaceId, item, dictCache);
            CheckoutShoppingListRequest.OverrideItem override = overrideMap.get(item.getId());

            String storageZone = (override != null && StringUtils.hasText(override.storageZone()))
                    ? normalizeZone(override.storageZone())
                    : (dict != null ? dict.getDefaultZone() : "FRIDGE");

            LocalDate expiryDate = (override != null && override.expiryDate() != null)
                    ? override.expiryDate()
                    : today.plusDays(dict != null && dict.getDefaultShelfLifeDays() != null
                            ? dict.getDefaultShelfLifeDays() : DEFAULT_SHELF_LIFE_DAYS);

            Long usableDictId = (dict != null
                    && Boolean.TRUE.equals(dict.getEnabled())
                    && (dict.getSpaceId() == null || spaceId.equals(dict.getSpaceId())))
                    ? dict.getId()
                    : null;

            inboundItems.add(new InboundInventoryItemRequest(
                    usableDictId,
                    item.getIngredientName(),
                    item.getCategory(),
                    storageZone,
                    item.getQuantity(),
                    item.getUnit(),
                    today,
                    expiryDate,
                    "采购清单一键入库"
            ));
        }

        List<InventoryItemVO> createdItems = inventoryService.batchInbound(
                spaceId,
                userId,
                new BatchInboundRequest(inboundItems, "SHOPPING_IMPORT", "SHOPPING_LIST", null)
        );

        for (ShoppingListItem item : targetItems) {
            item.setStatus(STATUS_IMPORTED);
            int updated = shoppingListItemMapper.updateById(item);
            ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新采购项转入状态失败");
        }

        return new ShoppingCheckoutResultVO(createdItems.size(), createdItems);
    }

    private List<ShoppingListItem> resolvePurchasedItemsForCheckout(
            Long spaceId, CheckoutShoppingListRequest request) {
        if (request == null || request.itemIds() == null || request.itemIds().isEmpty()) {
            return shoppingListItemMapper.selectList(
                    new LambdaQueryWrapper<ShoppingListItem>()
                            .eq(ShoppingListItem::getSpaceId, spaceId)
                            .eq(ShoppingListItem::getStatus, STATUS_PURCHASED)
                            .orderByAsc(ShoppingListItem::getId)
            );
        }

        List<Long> dedupIds = request.itemIds().stream().filter(id -> id != null).distinct().toList();
        ThrowUtils.throwIf(dedupIds.isEmpty(), ErrorCode.PARAMETER_ERROR, "暂无可转入库存的已采购食材");

        List<ShoppingListItem> items = shoppingListItemMapper.selectList(
                new LambdaQueryWrapper<ShoppingListItem>().in(ShoppingListItem::getId, dedupIds)
        );
        ThrowUtils.throwIf(items.size() != dedupIds.size(), ErrorCode.SHOPPING_ITEM_NOT_FOUND);
        for (ShoppingListItem item : items) {
            ThrowUtils.throwIf(!spaceId.equals(item.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);
            ThrowUtils.throwIf(!STATUS_PURCHASED.equals(item.getStatus()),
                    ErrorCode.PARAMETER_ERROR, "仅已采购状态的清单项可转入库存");
        }
        return items;
    }

    private IngredientDict resolveDictForItem(Long spaceId, Long ingredientId, String ingredientName) {
        if (ingredientId != null) {
            IngredientDict dict = ingredientDictMapper.selectById(ingredientId);
            ThrowUtils.throwIf(dict == null, ErrorCode.INGREDIENT_NOT_FOUND);
            ThrowUtils.throwIf(!Boolean.TRUE.equals(dict.getEnabled()),
                    ErrorCode.PARAMETER_INVALID, "所选食材字典项已停用");
            ThrowUtils.throwIf(dict.getSpaceId() != null && !spaceId.equals(dict.getSpaceId()),
                    ErrorCode.SPACE_NO_PERMISSION, "无权引用其他空间的私有食材");
            return dict;
        }
        if (StringUtils.hasText(ingredientName)) {
            return ingredientDictService.matchByNameOrAlias(spaceId, ingredientName);
        }
        return null;
    }

    private IngredientDict loadDictForCheckout(
            Long spaceId, ShoppingListItem item, Map<Long, IngredientDict> dictCache) {
        if (item.getIngredientId() != null) {
            return dictCache.computeIfAbsent(item.getIngredientId(), ingredientDictMapper::selectById);
        }
        return ingredientDictService.matchByNameOrAlias(spaceId, item.getIngredientName());
    }

    private ShoppingListItem requireSpaceItem(Long spaceId, Long id) {
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMETER_NULL, "采购项 ID 不能为空");
        ShoppingListItem item = shoppingListItemMapper.selectById(id);
        ThrowUtils.throwIf(item == null, ErrorCode.SHOPPING_ITEM_NOT_FOUND);
        ThrowUtils.throwIf(!spaceId.equals(item.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);
        return item;
    }

    private static Map<Long, CheckoutShoppingListRequest.OverrideItem> buildOverrideMap(
            CheckoutShoppingListRequest request) {
        if (request == null || request.overrides() == null || request.overrides().isEmpty()) {
            return Map.of();
        }
        Map<Long, CheckoutShoppingListRequest.OverrideItem> map = new HashMap<>(request.overrides().size());
        for (CheckoutShoppingListRequest.OverrideItem override : request.overrides()) {
            if (override != null && override.itemId() != null) {
                map.put(override.itemId(), override);
            }
        }
        return map;
    }

    private static int statusRank(String status) {
        return switch (status) {
            case STATUS_PENDING -> 0;
            case STATUS_PURCHASED -> 1;
            case STATUS_IMPORTED -> 2;
            default -> 3;
        };
    }

    private static String normalizeQueryStatus(String rawStatus) {
        if (!StringUtils.hasText(rawStatus)) {
            return "ALL";
        }
        String normalized = rawStatus.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!"ALL".equals(normalized) && !VALID_STATUSES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "不支持的采购状态：" + rawStatus);
        return normalized;
    }

    private static String normalizeQuerySourceType(String rawSourceType) {
        if (!StringUtils.hasText(rawSourceType)) {
            return null;
        }
        String normalized = rawSourceType.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_SOURCE_TYPES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "不支持的采购来源：" + rawSourceType);
        return normalized;
    }

    private static String normalizeCategory(String rawCategory) {
        String normalized = rawCategory.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!IngredientDictServiceImpl.VALID_CATEGORIES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "不支持的食材分类：" + rawCategory);
        return normalized;
    }

    private static String normalizeZone(String rawZone) {
        String normalized = rawZone.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!IngredientDictServiceImpl.VALID_ZONES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "存储温区仅支持 FRIDGE / FREEZER / PANTRY");
        return normalized;
    }
}

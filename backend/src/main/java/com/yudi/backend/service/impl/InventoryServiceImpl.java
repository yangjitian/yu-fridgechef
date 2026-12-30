package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.inventory.BatchInboundRequest;
import com.yudi.backend.dto.inventory.ConsumeInventoryRequest;
import com.yudi.backend.dto.inventory.DiscardInventoryRequest;
import com.yudi.backend.dto.inventory.InboundInventoryItemRequest;
import com.yudi.backend.dto.inventory.UpdateInventoryItemRequest;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.entity.InventoryLog;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.IngredientDictMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.InventoryLogMapper;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.service.InventoryService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.inventory.FifoDeductedBatchVO;
import com.yudi.backend.vo.inventory.FifoDeductionResultVO;
import com.yudi.backend.vo.inventory.InventoryItemVO;
import com.yudi.backend.vo.inventory.InventoryLogVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 冰箱库存批次、流水账与 FIFO 扣减服务实现。
 */
@Service
public class InventoryServiceImpl implements InventoryService {

    private static final String STATUS_IN_STOCK = "IN_STOCK";
    private static final String STATUS_CONSUMED = "CONSUMED";
    private static final String STATUS_DISCARDED = "DISCARDED";
    private static final Set<String> VALID_ITEM_STATUSES = Set.of(STATUS_IN_STOCK, STATUS_CONSUMED, STATUS_DISCARDED);
    private static final Set<String> VALID_SOURCE_TYPES = Set.of(
            "MANUAL", "AI_RECEIPT", "AI_VOICE", "SHOPPING_IMPORT"
    );
    private static final Set<String> VALID_DISCARD_REASONS = Set.of(
            "EXPIRED", "SPOILED", "FORGOTTEN", "OVERBOUGHT", "OTHER"
    );
    private static final Set<String> VALID_CHANGE_TYPES = Set.of(
            "INBOUND", "COOKING_DEDUCT", "MANUAL_CONSUME", "DISCARD", "ADJUST"
    );
    private static final Set<String> VALID_EXPIRY_STATUSES = Set.of(
            ExpiryStatusUtil.STATUS_EXPIRED,
            ExpiryStatusUtil.STATUS_URGENT,
            ExpiryStatusUtil.STATUS_NOTICE,
            ExpiryStatusUtil.STATUS_FRESH
    );
    private final InventoryItemMapper inventoryItemMapper;
    private final InventoryLogMapper inventoryLogMapper;
    private final IngredientDictMapper ingredientDictMapper;
    private final SpacePermissionService spacePermissionService;
    private final AssetCatalogService assetCatalogService;

    public InventoryServiceImpl(
            InventoryItemMapper inventoryItemMapper,
            InventoryLogMapper inventoryLogMapper,
            IngredientDictMapper ingredientDictMapper,
            SpacePermissionService spacePermissionService) {
        this(inventoryItemMapper, inventoryLogMapper, ingredientDictMapper, spacePermissionService, null);
    }

    @Autowired
    public InventoryServiceImpl(
            InventoryItemMapper inventoryItemMapper,
            InventoryLogMapper inventoryLogMapper,
            IngredientDictMapper ingredientDictMapper,
            SpacePermissionService spacePermissionService,
            AssetCatalogService assetCatalogService) {
        this.inventoryItemMapper = inventoryItemMapper;
        this.inventoryLogMapper = inventoryLogMapper;
        this.ingredientDictMapper = ingredientDictMapper;
        this.spacePermissionService = spacePermissionService;
        this.assetCatalogService = assetCatalogService;
    }

    @Override
    public PageResult<InventoryItemVO> pageInventory(
            Long spaceId, Long userId, String status, String storageZone, String category,
            String expiryStatus, String keyword, long current, long size) {
        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);

        long safeCurrent = Math.max(current, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);

        LambdaQueryWrapper<InventoryItem> wrapper = new LambdaQueryWrapper<InventoryItem>()
                .eq(InventoryItem::getSpaceId, spaceId);

        String effectiveStatus = StringUtils.hasText(status) ? status.trim().toUpperCase(Locale.ROOT) : STATUS_IN_STOCK;
        if (!"ALL".equals(effectiveStatus)) {
            ThrowUtils.throwIf(!VALID_ITEM_STATUSES.contains(effectiveStatus),
                    ErrorCode.PARAMETER_INVALID, "不支持的库存状态：" + status);
            wrapper.eq(InventoryItem::getStatus, effectiveStatus);
        }
        if (StringUtils.hasText(storageZone)) {
            wrapper.eq(InventoryItem::getStorageZone, normalizeZone(storageZone));
        }
        if (StringUtils.hasText(category)) {
            wrapper.eq(InventoryItem::getCategory, normalizeCategory(category));
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(InventoryItem::getIngredientName, keyword.trim());
        }
        if (StringUtils.hasText(expiryStatus)) {
            applyExpiryStatusFilter(wrapper, space, expiryStatus);
        }

        wrapper.orderByAsc(InventoryItem::getExpiryDate).orderByAsc(InventoryItem::getId);

        Page<InventoryItem> page = inventoryItemMapper.selectPage(new Page<>(safeCurrent, safeSize), wrapper);
        List<InventoryItemVO> records = page.getRecords().stream()
                .map(item -> toItemVO(item, space))
                .toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InventoryItemVO inboundSingle(Long spaceId, Long userId, InboundInventoryItemRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);
        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);
        Map<Long, IngredientDict> dictCache = new HashMap<>(4);
        return createInboundItem(space, userId, request, "MANUAL", "MANUAL", null, dictCache);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<InventoryItemVO> batchInbound(Long spaceId, Long userId, BatchInboundRequest request) {
        ThrowUtils.throwIf(request == null || request.items() == null || request.items().isEmpty(),
                ErrorCode.PARAMETER_NULL, "批量入库明细不能为空");
        ThrowUtils.throwIf(request.items().size() > 100, ErrorCode.PARAMETER_INVALID, "单次批量入库最多支持 100 条");

        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);
        String sourceType = normalizeSourceType(request.sourceType());
        String refType = StringUtils.hasText(request.refType()) ? request.refType().trim().toUpperCase(Locale.ROOT) : sourceType;

        Map<Long, IngredientDict> dictCache = new HashMap<>();
        List<InventoryItemVO> result = new ArrayList<>(request.items().size());
        for (InboundInventoryItemRequest itemReq : request.items()) {
            result.add(createInboundItem(space, userId, itemReq, sourceType, refType, request.refId(), dictCache));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InventoryItemVO updateItem(Long spaceId, Long itemId, Long userId, UpdateInventoryItemRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);
        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);
        InventoryItem existing = requireSpaceItem(spaceId, itemId);
        ThrowUtils.throwIf(!STATUS_IN_STOCK.equals(existing.getStatus()),
                ErrorCode.INVENTORY_STATUS_INVALID, "仅在库状态的批次允许编辑");

        BigDecimal oldQty = existing.getQuantity();
        BigDecimal newQty = oldQty;
        if (request.storageZone() != null) {
            existing.setStorageZone(normalizeZone(request.storageZone()));
        }
        if (request.expiryDate() != null) {
            existing.setExpiryDate(request.expiryDate());
        }
        if (request.unit() != null) {
            ThrowUtils.throwIf(request.unit().isBlank(), ErrorCode.PARAMETER_INVALID, "计量单位不能为空白字符");
            existing.setUnit(request.unit().trim());
        }
        if (request.remark() != null) {
            existing.setRemark(request.remark().trim());
        }
        if (request.quantity() != null) {
            ThrowUtils.throwIf(request.quantity().compareTo(BigDecimal.ZERO) < 0,
                    ErrorCode.PARAMETER_INVALID, "库存数量不能为负数");
            newQty = request.quantity();
            existing.setQuantity(newQty);
            if (newQty.compareTo(BigDecimal.ZERO) == 0) {
                existing.setStatus(STATUS_CONSUMED);
            }
        }

        int updated = inventoryItemMapper.updateById(existing);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "库存更新冲突，请刷新后重试");

        if (request.quantity() != null && newQty.compareTo(oldQty) != 0) {
            writeLog(existing, space, "ADJUST", newQty.subtract(oldQty), newQty,
                    "MANUAL", existing.getId(), userId, request.remark());
        }
        InventoryItem latest = inventoryItemMapper.selectById(existing.getId());
        return toItemVO(latest == null ? existing : latest, space);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InventoryItemVO consumeItem(Long spaceId, Long itemId, Long userId, ConsumeInventoryRequest request) {
        ThrowUtils.throwIf(request == null || request.quantity() == null, ErrorCode.PARAMETER_NULL);
        ThrowUtils.throwIf(request.quantity().compareTo(BigDecimal.ZERO) <= 0,
                ErrorCode.PARAMETER_INVALID, "消耗数量必须大于 0");

        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);
        InventoryItem existing = requireSpaceItem(spaceId, itemId);
        ThrowUtils.throwIf(!STATUS_IN_STOCK.equals(existing.getStatus()),
                ErrorCode.INVENTORY_STATUS_INVALID, "仅在库状态的批次可登记消耗");
        ThrowUtils.throwIf(existing.getQuantity().compareTo(request.quantity()) < 0,
                ErrorCode.INVENTORY_INSUFFICIENT);

        BigDecimal newQty = existing.getQuantity().subtract(request.quantity());
        existing.setQuantity(newQty);
        if (newQty.compareTo(BigDecimal.ZERO) == 0) {
            existing.setStatus(STATUS_CONSUMED);
        }

        int updated = inventoryItemMapper.updateById(existing);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "并发操作冲突，请刷新库存后重试");

        writeLog(existing, space, "MANUAL_CONSUME", request.quantity().negate(), newQty,
                "MANUAL", existing.getId(), userId, request.remark());
        InventoryItem latest = inventoryItemMapper.selectById(existing.getId());
        return toItemVO(latest == null ? existing : latest, space);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InventoryItemVO discardItem(Long spaceId, Long itemId, Long userId, DiscardInventoryRequest request) {
        ThrowUtils.throwIf(request == null || !StringUtils.hasText(request.discardReason()), ErrorCode.PARAMETER_NULL);
        String reason = normalizeDiscardReason(request.discardReason());

        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);
        InventoryItem existing = requireSpaceItem(spaceId, itemId);
        ThrowUtils.throwIf(!STATUS_IN_STOCK.equals(existing.getStatus()),
                ErrorCode.INVENTORY_STATUS_INVALID, "仅在库状态的批次可登记报损");

        BigDecimal discardedQty = existing.getQuantity();
        existing.setQuantity(BigDecimal.ZERO);
        existing.setStatus(STATUS_DISCARDED);
        existing.setDiscardReason(reason);

        int updated = inventoryItemMapper.updateById(existing);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "并发操作冲突，请刷新库存后重试");

        writeLog(existing, space, "DISCARD", discardedQty.negate(), BigDecimal.ZERO,
                "MANUAL", existing.getId(), userId,
                StringUtils.hasText(request.remark()) ? request.remark().trim() : reason);
        InventoryItem latest = inventoryItemMapper.selectById(existing.getId());
        return toItemVO(latest == null ? existing : latest, space);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteItem(Long spaceId, Long itemId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        InventoryItem existing = requireSpaceItem(spaceId, itemId);
        ThrowUtils.throwIf(!STATUS_IN_STOCK.equals(existing.getStatus()),
                ErrorCode.INVENTORY_STATUS_INVALID, "非在库终态批次禁止直接删除，请保留用于统计追溯");

        Long actionLogs = inventoryLogMapper.selectCount(
                new LambdaQueryWrapper<InventoryLog>()
                        .eq(InventoryLog::getInventoryItemId, itemId)
                        .ne(InventoryLog::getChangeType, "INBOUND")
        );
        ThrowUtils.throwIf(actionLogs != null && actionLogs > 0,
                ErrorCode.INVENTORY_STATUS_INVALID, "该批次已产生消耗、报损或调整流水，禁止物理删除");

        inventoryLogMapper.delete(new LambdaQueryWrapper<InventoryLog>().eq(InventoryLog::getInventoryItemId, itemId));
        int deleted = inventoryItemMapper.deleteById(itemId);
        ThrowUtils.throwIf(deleted <= 0, ErrorCode.OPERATION_FAILED, "删除库存批次失败");
    }

    @Override
    public PageResult<InventoryLogVO> pageLogs(
            Long spaceId, Long userId, String changeType, Long inventoryItemId,
            OffsetDateTime startTime, OffsetDateTime endTime, long current, long size) {
        spacePermissionService.requireMember(spaceId, userId);

        long safeCurrent = Math.max(current, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);

        LambdaQueryWrapper<InventoryLog> wrapper = new LambdaQueryWrapper<InventoryLog>()
                .eq(InventoryLog::getSpaceId, spaceId);
        if (StringUtils.hasText(changeType)) {
            String normalized = changeType.trim().toUpperCase(Locale.ROOT);
            ThrowUtils.throwIf(!VALID_CHANGE_TYPES.contains(normalized),
                    ErrorCode.PARAMETER_INVALID, "不支持的流水变更类型：" + changeType);
            wrapper.eq(InventoryLog::getChangeType, normalized);
        }
        if (inventoryItemId != null) {
            wrapper.eq(InventoryLog::getInventoryItemId, inventoryItemId);
        }
        if (startTime != null) {
            wrapper.ge(InventoryLog::getCreatedAt, startTime);
        }
        if (endTime != null) {
            wrapper.le(InventoryLog::getCreatedAt, endTime);
        }
        wrapper.orderByDesc(InventoryLog::getCreatedAt).orderByDesc(InventoryLog::getId);

        Page<InventoryLog> page = inventoryLogMapper.selectPage(new Page<>(safeCurrent, safeSize), wrapper);
        List<InventoryLogVO> records = page.getRecords().stream().map(InventoryLogVO::from).toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FifoDeductionResultVO deductByIngredientFifo(
            Long spaceId, Long operatorId, String ingredientName, Long ingredientId,
            BigDecimal requiredQty, String refType, Long refId) {
        FridgeSpace space = spacePermissionService.requireMember(spaceId, operatorId);
        ThrowUtils.throwIf(requiredQty == null || requiredQty.compareTo(BigDecimal.ZERO) <= 0,
                ErrorCode.PARAMETER_INVALID, "扣减需求量必须大于 0");
        ThrowUtils.throwIf(ingredientId == null && !StringUtils.hasText(ingredientName),
                ErrorCode.PARAMETER_NULL, "扣减食材标识或名称不能为空");

        LambdaQueryWrapper<InventoryItem> wrapper = new LambdaQueryWrapper<InventoryItem>()
                .eq(InventoryItem::getSpaceId, spaceId)
                .eq(InventoryItem::getStatus, STATUS_IN_STOCK)
                .gt(InventoryItem::getQuantity, BigDecimal.ZERO);

        if (ingredientId != null && StringUtils.hasText(ingredientName)) {
            String trimmedName = ingredientName.trim();
            wrapper.and(w -> w.eq(InventoryItem::getIngredientId, ingredientId)
                    .or(sub -> sub.isNull(InventoryItem::getIngredientId).eq(InventoryItem::getIngredientName, trimmedName)));
        } else if (ingredientId != null) {
            wrapper.eq(InventoryItem::getIngredientId, ingredientId);
        } else {
            wrapper.eq(InventoryItem::getIngredientName, ingredientName.trim());
        }
        wrapper.orderByAsc(InventoryItem::getExpiryDate).orderByAsc(InventoryItem::getId);

        List<InventoryItem> batches = inventoryItemMapper.selectList(wrapper);
        BigDecimal remaining = requiredQty;
        BigDecimal totalDeducted = BigDecimal.ZERO;
        List<FifoDeductedBatchVO> deductedBatches = new ArrayList<>();

        for (InventoryItem batch : batches) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal available = batch.getQuantity();
            if (available == null || available.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal deduct = available.min(remaining);
            BigDecimal after = available.subtract(deduct);

            batch.setQuantity(after);
            if (after.compareTo(BigDecimal.ZERO) == 0) {
                batch.setStatus(STATUS_CONSUMED);
            }
            int updated = inventoryItemMapper.updateById(batch);
            ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "扣减库存时发生并发冲突，请重试");

            writeLog(batch, space, "COOKING_DEDUCT", deduct.negate(), after,
                    StringUtils.hasText(refType) ? refType : "MEAL_PLAN", refId, operatorId, "AI 配餐确认烹饪扣减");

            deductedBatches.add(new FifoDeductedBatchVO(
                    batch.getId(), batch.getIngredientName(), deduct, after, batch.getUnit(), batch.getExpiryDate()
            ));
            totalDeducted = totalDeducted.add(deduct);
            remaining = remaining.subtract(deduct);
        }

        String displayName = StringUtils.hasText(ingredientName)
                ? ingredientName.trim()
                : (deductedBatches.isEmpty() ? "" : deductedBatches.get(0).ingredientName());
        return new FifoDeductionResultVO(displayName, requiredQty, totalDeducted, remaining, deductedBatches);
    }

    private InventoryItemVO createInboundItem(
            FridgeSpace space, Long userId, InboundInventoryItemRequest request,
            String sourceType, String refType, Long refId, Map<Long, IngredientDict> dictCache) {
        ThrowUtils.throwIf(request == null || request.quantity() == null, ErrorCode.PARAMETER_NULL);
        ThrowUtils.throwIf(request.quantity().compareTo(BigDecimal.ZERO) <= 0,
                ErrorCode.PARAMETER_INVALID, "入库数量必须大于 0");

        IngredientDict dict = resolveDict(space.getId(), request.ingredientId(), dictCache);

        String name = StringUtils.hasText(request.ingredientName())
                ? request.ingredientName().trim()
                : (dict != null ? dict.getStandardName() : null);
        ThrowUtils.throwIf(!StringUtils.hasText(name), ErrorCode.PARAMETER_NULL, "食材名称不能为空");

        String rawCategory = StringUtils.hasText(request.category())
                ? request.category()
                : (dict != null ? dict.getCategory() : null);
        String category = normalizeCategory(rawCategory);

        String rawZone = StringUtils.hasText(request.storageZone())
                ? request.storageZone()
                : (dict != null ? dict.getDefaultZone() : null);
        String storageZone = normalizeZone(rawZone);

        String unit = StringUtils.hasText(request.unit())
                ? request.unit().trim()
                : (dict != null ? dict.getDefaultUnit() : null);
        ThrowUtils.throwIf(!StringUtils.hasText(unit), ErrorCode.PARAMETER_NULL, "计量单位不能为空");

        LocalDate purchaseDate = request.purchaseDate() != null ? request.purchaseDate() : ExpiryStatusUtil.today();
        LocalDate expiryDate = request.expiryDate();
        if (expiryDate == null && dict != null && dict.getDefaultShelfLifeDays() != null) {
            expiryDate = purchaseDate.plusDays(dict.getDefaultShelfLifeDays());
        }
        ThrowUtils.throwIf(expiryDate == null, ErrorCode.PARAMETER_NULL, "过期日期不能为空");

        InventoryItem item = new InventoryItem();
        item.setSpaceId(space.getId());
        item.setIngredientId(dict != null ? dict.getId() : null);
        item.setIngredientName(name);
        item.setCategory(category);
        item.setStorageZone(storageZone);
        item.setQuantity(request.quantity());
        item.setInitialQuantity(request.quantity());
        item.setUnit(unit);
        item.setPurchaseDate(purchaseDate);
        item.setExpiryDate(expiryDate);
        item.setStatus(STATUS_IN_STOCK);
        item.setSourceType(sourceType);
        item.setRemark(request.remark() == null ? null : request.remark().trim());
        item.setCreatedBy(userId);
        item.setVersion(0);

        int inserted = inventoryItemMapper.insert(item);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "入库写入失败");

        Long effectiveRefId = refId != null ? refId : item.getId();
        writeLog(item, space, "INBOUND", request.quantity(), request.quantity(),
                refType, effectiveRefId, userId, item.getRemark());

        InventoryItem saved = inventoryItemMapper.selectById(item.getId());
        return toItemVO(saved == null ? item : saved, space);
    }

    private InventoryItemVO toItemVO(InventoryItem item, FridgeSpace space) {
        return InventoryItemVO.from(item, space,
                AssetCatalogService.orDefault(assetCatalogService).resolveIngredient(item.getIngredientName(), null));
    }

    private IngredientDict resolveDict(Long spaceId, Long ingredientId, Map<Long, IngredientDict> dictCache) {
        if (ingredientId == null) {
            return null;
        }
        IngredientDict dict = dictCache.get(ingredientId);
        if (dict == null) {
            dict = ingredientDictMapper.selectById(ingredientId);
            ThrowUtils.throwIf(dict == null, ErrorCode.INGREDIENT_NOT_FOUND);
            dictCache.put(ingredientId, dict);
        }
        ThrowUtils.throwIf(!Boolean.TRUE.equals(dict.getEnabled()),
                ErrorCode.PARAMETER_INVALID, "所选食材字典项已停用");
        ThrowUtils.throwIf(dict.getSpaceId() != null && !spaceId.equals(dict.getSpaceId()),
                ErrorCode.SPACE_NO_PERMISSION, "无权引用其他空间的私有食材");
        return dict;
    }

    private InventoryItem requireSpaceItem(Long spaceId, Long itemId) {
        ThrowUtils.throwIf(itemId == null, ErrorCode.PARAMETER_NULL, "库存批次 ID 不能为空");
        InventoryItem item = inventoryItemMapper.selectById(itemId);
        ThrowUtils.throwIf(item == null, ErrorCode.INVENTORY_ITEM_NOT_FOUND);
        ThrowUtils.throwIf(!spaceId.equals(item.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);
        return item;
    }

    private void writeLog(
            InventoryItem item, FridgeSpace space, String changeType,
            BigDecimal delta, BigDecimal after, String refType, Long refId, Long operatorId, String remark) {
        InventoryLog log = new InventoryLog();
        log.setSpaceId(item.getSpaceId());
        log.setInventoryItemId(item.getId());
        log.setIngredientName(item.getIngredientName());
        log.setChangeType(changeType);
        log.setQuantityDelta(delta);
        log.setQuantityAfter(after);
        log.setUnit(item.getUnit());
        log.setExpiryStatusAtAction(ExpiryStatusUtil.resolveStatus(
                item.getExpiryDate(), space.getUrgentDays(), space.getNoticeDays()));
        log.setRefType(refType);
        log.setRefId(refId);
        log.setOperatorId(operatorId);
        log.setRemark(remark);
        inventoryLogMapper.insert(log);
    }

    private static void applyExpiryStatusFilter(
            LambdaQueryWrapper<InventoryItem> wrapper, FridgeSpace space, String rawExpiryStatus) {
        String normalized = rawExpiryStatus.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_EXPIRY_STATUSES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "不支持的新鲜度筛选：" + rawExpiryStatus);

        LocalDate today = ExpiryStatusUtil.today();
        int urgentDays = space.getUrgentDays() == null ? 3 : space.getUrgentDays();
        int noticeDays = space.getNoticeDays() == null ? 7 : space.getNoticeDays();
        LocalDate urgentCutoff = today.plusDays(urgentDays);
        LocalDate noticeCutoff = today.plusDays(noticeDays);

        switch (normalized) {
            case ExpiryStatusUtil.STATUS_EXPIRED -> wrapper.lt(InventoryItem::getExpiryDate, today);
            case ExpiryStatusUtil.STATUS_URGENT ->
                    wrapper.ge(InventoryItem::getExpiryDate, today).le(InventoryItem::getExpiryDate, urgentCutoff);
            case ExpiryStatusUtil.STATUS_NOTICE ->
                    wrapper.gt(InventoryItem::getExpiryDate, urgentCutoff).le(InventoryItem::getExpiryDate, noticeCutoff);
            case ExpiryStatusUtil.STATUS_FRESH -> wrapper.gt(InventoryItem::getExpiryDate, noticeCutoff);
            default -> throw new IllegalStateException("未处理的新鲜度状态: " + normalized);
        }
    }

    private static String normalizeCategory(String rawCategory) {
        ThrowUtils.throwIf(!StringUtils.hasText(rawCategory), ErrorCode.PARAMETER_NULL, "食材分类不能为空");
        String normalized = rawCategory.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!IngredientDictServiceImpl.VALID_CATEGORIES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "不支持的食材分类：" + rawCategory);
        return normalized;
    }

    private static String normalizeZone(String rawZone) {
        ThrowUtils.throwIf(!StringUtils.hasText(rawZone), ErrorCode.PARAMETER_NULL, "存储温区不能为空");
        String normalized = rawZone.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!IngredientDictServiceImpl.VALID_ZONES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "存储温区仅支持 FRIDGE / FREEZER / PANTRY");
        return normalized;
    }

    private static String normalizeSourceType(String rawSourceType) {
        if (!StringUtils.hasText(rawSourceType)) {
            return "MANUAL";
        }
        String normalized = rawSourceType.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_SOURCE_TYPES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "不支持的入库来源：" + rawSourceType);
        return normalized;
    }

    private static String normalizeDiscardReason(String rawReason) {
        String normalized = rawReason.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_DISCARD_REASONS.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "不支持的报损原因：" + rawReason);
        return normalized;
    }
}

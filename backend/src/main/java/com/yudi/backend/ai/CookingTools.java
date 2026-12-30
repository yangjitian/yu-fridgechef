package com.yudi.backend.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.entity.ShoppingListItem;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.ShoppingListItemMapper;
import com.yudi.backend.service.IngredientDictService;
import com.yudi.backend.service.InventoryService;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.inventory.FifoDeductedBatchVO;
import com.yudi.backend.vo.inventory.FifoDeductionResultVO;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 请求作用域的 Spring AI Tool Calling 确认烹饪工具集。
 *
 * <p>每个实例强制绑定已鉴权的 {@code spaceId}、{@code operatorId} 与 {@code mealPlanId}，
 * 严禁由大模型入参指定目标空间，彻底防止越权扣库或跨空间写入采购清单。
 */
public class CookingTools {

    private final Long spaceId;
    private final Long operatorId;
    private final Long mealPlanId;
    private final FridgeSpace space;
    private final InventoryItemMapper inventoryItemMapper;
    private final IngredientDictService ingredientDictService;
    private final InventoryService inventoryService;
    private final ShoppingListItemMapper shoppingListItemMapper;
    private final boolean skipShoppingList;

    private final List<FifoDeductedBatchVO> deductedBatches = new ArrayList<>();
    private final List<AppendedShoppingItemVO> appendedShoppingItems = new ArrayList<>();

    public CookingTools(
            Long spaceId,
            Long operatorId,
            Long mealPlanId,
            FridgeSpace space,
            InventoryItemMapper inventoryItemMapper,
            IngredientDictService ingredientDictService,
            InventoryService inventoryService,
            ShoppingListItemMapper shoppingListItemMapper) {
        this(spaceId, operatorId, mealPlanId, space,
                inventoryItemMapper, ingredientDictService, inventoryService, shoppingListItemMapper, false);
    }

    public CookingTools(
            Long spaceId,
            Long operatorId,
            Long mealPlanId,
            FridgeSpace space,
            InventoryItemMapper inventoryItemMapper,
            IngredientDictService ingredientDictService,
            InventoryService inventoryService,
            ShoppingListItemMapper shoppingListItemMapper,
            boolean skipShoppingList) {
        this.spaceId = spaceId;
        this.operatorId = operatorId;
        this.mealPlanId = mealPlanId;
        this.space = space;
        this.inventoryItemMapper = inventoryItemMapper;
        this.ingredientDictService = ingredientDictService;
        this.inventoryService = inventoryService;
        this.shoppingListItemMapper = shoppingListItemMapper;
        this.skipShoppingList = skipShoppingList;
    }

    public record InventorySnapshot(
            Long itemId,
            String ingredientName,
            BigDecimal quantity,
            String unit,
            LocalDate expiryDate,
            long daysRemaining,
            String expiryStatus
    ) {
    }

    public record ShortageItemInput(
            @ToolParam(description = "缺少的食材名称") String ingredientName,
            @ToolParam(description = "需要补充采购的数量，必须大于 0") BigDecimal quantity,
            @ToolParam(description = "计量单位，如 g、ml、个、盒") String unit
    ) {
    }

    public record AppendedShoppingItemVO(
            Long id,
            String ingredientName,
            BigDecimal quantity,
            String unit,
            boolean merged
    ) {
    }

    @Tool(description = "查询当前冰箱空间实时有效在库食材批次，按过期日期升序返回")
    public List<InventorySnapshot> querySpaceInventory() {
        List<InventoryItem> items = inventoryItemMapper.selectList(
                new LambdaQueryWrapper<InventoryItem>()
                        .eq(InventoryItem::getSpaceId, spaceId)
                        .eq(InventoryItem::getStatus, "IN_STOCK")
                        .gt(InventoryItem::getQuantity, BigDecimal.ZERO)
                        .orderByAsc(InventoryItem::getExpiryDate)
                        .orderByAsc(InventoryItem::getId)
        );
        if (items.isEmpty()) {
            return Collections.emptyList();
        }
        LocalDate today = ExpiryStatusUtil.today();
        Integer urgentDays = space == null ? null : space.getUrgentDays();
        Integer noticeDays = space == null ? null : space.getNoticeDays();

        List<InventorySnapshot> snapshots = new ArrayList<>(items.size());
        for (InventoryItem item : items) {
            long days = ExpiryStatusUtil.calculateDaysRemaining(item.getExpiryDate(), today);
            String status = ExpiryStatusUtil.resolveStatus(item.getExpiryDate(), today, urgentDays, noticeDays);
            snapshots.add(new InventorySnapshot(
                    item.getId(),
                    item.getIngredientName(),
                    item.getQuantity(),
                    item.getUnit(),
                    item.getExpiryDate(),
                    days,
                    status
            ));
        }
        return snapshots;
    }

    @Tool(description = "按先过期先扣减 FIFO 策略扣减当前空间指定食材库存，返回实际扣减批次与缺口量")
    public FifoDeductionResultVO deductInventoryFifo(
            @ToolParam(description = "要扣减的食材名称") String ingredientName,
            @ToolParam(description = "需求扣减数量，必须大于 0") BigDecimal requiredQuantity,
            @ToolParam(description = "计量单位") String unit) {
        if (!StringUtils.hasText(ingredientName)
                || requiredQuantity == null
                || requiredQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            return new FifoDeductionResultVO(
                    ingredientName == null ? "" : ingredientName.trim(),
                    requiredQuantity == null ? BigDecimal.ZERO : requiredQuantity,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    Collections.emptyList()
            );
        }
        String trimmedName = ingredientName.trim();
        IngredientDict dict = ingredientDictService.matchByNameOrAlias(spaceId, trimmedName);
        Long ingredientId = dict != null ? dict.getId() : null;

        FifoDeductionResultVO result = inventoryService.deductByIngredientFifo(
                spaceId, operatorId, trimmedName, ingredientId, requiredQuantity, "MEAL_PLAN", mealPlanId);
        if (result.deductedBatches() != null && !result.deductedBatches().isEmpty()) {
            deductedBatches.addAll(result.deductedBatches());
        }
        return result;
    }

    @Tool(description = "将做菜缺失或扣减后不足的食材自动追加或合并写入当前空间采购清单")
    public List<AppendedShoppingItemVO> appendShoppingListItems(
            @ToolParam(description = "缺料食材列表") List<ShortageItemInput> shortages) {
        if (shortages == null || shortages.isEmpty()) {
            return Collections.emptyList();
        }
        List<AppendedShoppingItemVO> batchResult = new ArrayList<>();
        for (ShortageItemInput input : shortages) {
            if (input == null
                    || !StringUtils.hasText(input.ingredientName())
                    || input.quantity() == null
                    || input.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            String name = input.ingredientName().trim();
            String unit = StringUtils.hasText(input.unit()) ? input.unit().trim() : "份";
            if (skipShoppingList) {
                AppendedShoppingItemVO summaryOnly = new AppendedShoppingItemVO(
                        null, name, input.quantity(), unit, false);
                batchResult.add(summaryOnly);
                appendedShoppingItems.add(summaryOnly);
                continue;
            }
            IngredientDict dict = ingredientDictService.matchByNameOrAlias(spaceId, name);

            ShoppingListItem existingPending = shoppingListItemMapper.selectOne(
                    new LambdaQueryWrapper<ShoppingListItem>()
                            .eq(ShoppingListItem::getSpaceId, spaceId)
                            .eq(ShoppingListItem::getStatus, "PENDING")
                            .eq(ShoppingListItem::getIngredientName, name)
                            .eq(ShoppingListItem::getUnit, unit)
                            .last("LIMIT 1")
            );
            if (existingPending != null) {
                existingPending.setQuantity(existingPending.getQuantity().add(input.quantity()));
                shoppingListItemMapper.updateById(existingPending);
                AppendedShoppingItemVO mergedVo = new AppendedShoppingItemVO(
                        existingPending.getId(), name, input.quantity(), unit, true);
                batchResult.add(mergedVo);
                appendedShoppingItems.add(mergedVo);
                continue;
            }

            ShoppingListItem item = new ShoppingListItem();
            item.setSpaceId(spaceId);
            item.setIngredientId(dict != null ? dict.getId() : null);
            item.setIngredientName(name);
            item.setCategory(dict != null ? dict.getCategory() : "OTHER");
            item.setQuantity(input.quantity());
            item.setUnit(unit);
            item.setSourceType("MEAL_SHORTAGE");
            item.setSourceRefId(mealPlanId);
            item.setStatus("PENDING");
            item.setRemark("配餐确认烹饪缺料自动追加");
            item.setCreatedBy(operatorId);
            shoppingListItemMapper.insert(item);

            AppendedShoppingItemVO createdVo = new AppendedShoppingItemVO(
                    item.getId(), name, input.quantity(), unit, false);
            batchResult.add(createdVo);
            appendedShoppingItems.add(createdVo);
        }
        return batchResult;
    }

    public List<FifoDeductedBatchVO> getDeductedBatches() {
        return List.copyOf(deductedBatches);
    }

    public List<AppendedShoppingItemVO> getAppendedShoppingItems() {
        return List.copyOf(appendedShoppingItems);
    }
}

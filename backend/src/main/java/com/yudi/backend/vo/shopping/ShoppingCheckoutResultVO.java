package com.yudi.backend.vo.shopping;

import com.yudi.backend.vo.inventory.InventoryItemVO;

import java.util.List;

/**
 * 已采购清单一键转入库存结果视图。
 */
public record ShoppingCheckoutResultVO(
        int importedCount,
        List<InventoryItemVO> createdItems
) {
}

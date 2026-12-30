package com.yudi.backend.vo.shopping;

import java.util.List;

/**
 * 空间采购清单列表与各状态汇总视图。
 */
public record ShoppingListBoardVO(
        long pendingCount,
        long purchasedCount,
        long importedCount,
        List<ShoppingListItemVO> items
) {
}

package com.yudi.backend.service;

import com.yudi.backend.dto.shopping.CheckoutShoppingListRequest;
import com.yudi.backend.dto.shopping.CreateShoppingItemRequest;
import com.yudi.backend.dto.shopping.UpdateShoppingItemRequest;
import com.yudi.backend.vo.shopping.ShoppingCheckoutResultVO;
import com.yudi.backend.vo.shopping.ShoppingListBoardVO;
import com.yudi.backend.vo.shopping.ShoppingListItemVO;

/**
 * 空间智能采购清单与一键入库服务。
 */
public interface ShoppingListService {

    ShoppingListBoardVO getBoard(Long spaceId, Long userId, String status, String sourceType, String keyword);

    ShoppingListItemVO createManualItem(Long spaceId, Long userId, CreateShoppingItemRequest request);

    ShoppingListItemVO updateItem(Long spaceId, Long id, Long userId, UpdateShoppingItemRequest request);

    ShoppingListItemVO togglePurchased(Long spaceId, Long id, Long userId);

    void deleteItem(Long spaceId, Long id, Long userId);

    ShoppingCheckoutResultVO checkoutToInventory(Long spaceId, Long userId, CheckoutShoppingListRequest request);
}

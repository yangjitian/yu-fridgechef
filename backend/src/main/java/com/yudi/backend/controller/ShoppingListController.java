package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.shopping.CheckoutShoppingListRequest;
import com.yudi.backend.dto.shopping.CreateShoppingItemRequest;
import com.yudi.backend.dto.shopping.UpdateShoppingItemRequest;
import com.yudi.backend.service.ShoppingListService;
import com.yudi.backend.vo.shopping.ShoppingCheckoutResultVO;
import com.yudi.backend.vo.shopping.ShoppingListBoardVO;
import com.yudi.backend.vo.shopping.ShoppingListItemVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 空间共享采购清单与一键转入库存接口控制器。
 */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/shopping-list")
@RequiredArgsConstructor
public class ShoppingListController {

    private final ShoppingListService shoppingListService;

    @GetMapping
    public BaseResponse<ShoppingListBoardVO> getBoard(
            @PathVariable Long spaceId,
            @RequestParam(required = false, defaultValue = "ALL") String status,
            @RequestParam(required = false) String sourceType,
            @RequestParam(required = false) String keyword) {
        return BaseResponse.success(
                shoppingListService.getBoard(spaceId, UserContext.getUserId(), status, sourceType, keyword));
    }

    @PostMapping
    public BaseResponse<ShoppingListItemVO> createManualItem(
            @PathVariable Long spaceId,
            @Valid @RequestBody CreateShoppingItemRequest request) {
        return BaseResponse.success(
                shoppingListService.createManualItem(spaceId, UserContext.getUserId(), request));
    }

    @PutMapping("/{id}")
    public BaseResponse<ShoppingListItemVO> updateItem(
            @PathVariable Long spaceId,
            @PathVariable Long id,
            @Valid @RequestBody UpdateShoppingItemRequest request) {
        return BaseResponse.success(
                shoppingListService.updateItem(spaceId, id, UserContext.getUserId(), request));
    }

    @PatchMapping("/{id}/toggle-purchased")
    public BaseResponse<ShoppingListItemVO> togglePurchased(
            @PathVariable Long spaceId,
            @PathVariable Long id) {
        return BaseResponse.success(
                shoppingListService.togglePurchased(spaceId, id, UserContext.getUserId()));
    }

    @DeleteMapping("/{id}")
    public BaseResponse<Void> deleteItem(
            @PathVariable Long spaceId,
            @PathVariable Long id) {
        shoppingListService.deleteItem(spaceId, id, UserContext.getUserId());
        return BaseResponse.success();
    }

    @PostMapping("/checkout-to-inventory")
    public BaseResponse<ShoppingCheckoutResultVO> checkoutToInventory(
            @PathVariable Long spaceId,
            @Valid @RequestBody(required = false) CheckoutShoppingListRequest request) {
        return BaseResponse.success(
                shoppingListService.checkoutToInventory(spaceId, UserContext.getUserId(), request));
    }
}

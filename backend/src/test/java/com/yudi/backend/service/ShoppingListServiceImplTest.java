package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.inventory.BatchInboundRequest;
import com.yudi.backend.dto.shopping.CheckoutShoppingListRequest;
import com.yudi.backend.dto.shopping.CreateShoppingItemRequest;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.entity.ShoppingListItem;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.IngredientDictMapper;
import com.yudi.backend.mapper.ShoppingListItemMapper;
import com.yudi.backend.service.impl.ShoppingListServiceImpl;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.inventory.InventoryItemVO;
import com.yudi.backend.vo.shopping.ShoppingCheckoutResultVO;
import com.yudi.backend.vo.shopping.ShoppingListItemVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShoppingListServiceImplTest {

    @Mock
    private ShoppingListItemMapper shoppingListItemMapper;

    @Mock
    private IngredientDictMapper ingredientDictMapper;

    @Mock
    private IngredientDictService ingredientDictService;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private SpacePermissionService spacePermissionService;

    private ShoppingListServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ShoppingListServiceImpl(
                shoppingListItemMapper,
                ingredientDictMapper,
                ingredientDictService,
                inventoryService,
                spacePermissionService
        );
        lenient().when(spacePermissionService.requireMember(10L, 1L)).thenReturn(new FridgeSpace());
    }

    @Test
    void createManualItemShouldMergeSamePendingAndInsertNewOtherwise() {
        IngredientDict dict = new IngredientDict();
        dict.setId(22L);
        dict.setStandardName("鸡蛋");
        dict.setCategory("EGG_BEAN");
        dict.setDefaultUnit("个");
        dict.setDefaultZone("FRIDGE");
        dict.setDefaultShelfLifeDays(21);
        dict.setEnabled(true);

        when(ingredientDictService.matchByNameOrAlias(10L, "鸡蛋")).thenReturn(dict);

        ShoppingListItem existingPending = new ShoppingListItem();
        existingPending.setId(100L);
        existingPending.setSpaceId(10L);
        existingPending.setIngredientId(22L);
        existingPending.setIngredientName("鸡蛋");
        existingPending.setCategory("EGG_BEAN");
        existingPending.setQuantity(new BigDecimal("6"));
        existingPending.setUnit("个");
        existingPending.setStatus("PENDING");

        when(shoppingListItemMapper.selectOne(any())).thenReturn(existingPending, (ShoppingListItem) null);
        when(shoppingListItemMapper.updateById(any(ShoppingListItem.class))).thenReturn(1);
        when(shoppingListItemMapper.insert(any(ShoppingListItem.class))).thenAnswer(inv -> {
            ShoppingListItem item = inv.getArgument(0);
            item.setId(101L);
            return 1;
        });

        ShoppingListItemVO merged = service.createManualItem(10L, 1L, new CreateShoppingItemRequest(
                null, "鸡蛋", null, new BigDecimal("4"), null, null, null));
        assertEquals(0, merged.quantity().compareTo(new BigDecimal("10")));

        when(ingredientDictService.matchByNameOrAlias(10L, "生姜")).thenReturn(null);
        ShoppingListItemVO created = service.createManualItem(10L, 1L, new CreateShoppingItemRequest(
                null, "生姜", null, new BigDecimal("200"), "g", null, "炒菜用"));
        assertEquals(101L, created.id());
        assertEquals("MANUAL", created.sourceType());
        assertEquals("PENDING", created.status());
    }

    @Test
    void togglePurchasedShouldSwitchAndBlockImportedRollback() {
        ShoppingListItem pending = new ShoppingListItem();
        pending.setId(200L);
        pending.setSpaceId(10L);
        pending.setStatus("PENDING");
        when(shoppingListItemMapper.selectById(200L)).thenReturn(pending);
        when(shoppingListItemMapper.updateById(any(ShoppingListItem.class))).thenReturn(1);

        ShoppingListItemVO purchased = service.togglePurchased(10L, 200L, 1L);
        assertEquals("PURCHASED", purchased.status());
        assertEquals(1L, purchased.purchasedBy());
        assertNotNull(purchased.purchasedAt());

        ShoppingListItemVO reverted = service.togglePurchased(10L, 200L, 1L);
        assertEquals("PENDING", reverted.status());
        assertNull(reverted.purchasedBy());
        assertNull(reverted.purchasedAt());

        pending.setStatus("IMPORTED");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.togglePurchased(10L, 200L, 1L));
        assertEquals(ErrorCode.OPERATION_FAILED.getCode(), ex.getCode());
    }

    @Test
    void checkoutToInventoryShouldRejectEmptyAndReuseBatchInbound() {
        when(shoppingListItemMapper.selectList(any())).thenReturn(List.of());
        BusinessException emptyEx = assertThrows(BusinessException.class,
                () -> service.checkoutToInventory(10L, 1L, null));
        assertEquals(ErrorCode.PARAMETER_ERROR.getCode(), emptyEx.getCode());

        ShoppingListItem item = new ShoppingListItem();
        item.setId(301L);
        item.setSpaceId(10L);
        item.setIngredientId(22L);
        item.setIngredientName("鸡蛋");
        item.setCategory("EGG_BEAN");
        item.setQuantity(new BigDecimal("12"));
        item.setUnit("个");
        item.setStatus("PURCHASED");

        IngredientDict dict = new IngredientDict();
        dict.setId(22L);
        dict.setDefaultZone("FRIDGE");
        dict.setDefaultShelfLifeDays(21);
        dict.setEnabled(true);

        when(shoppingListItemMapper.selectList(any())).thenReturn(List.of(item));
        when(ingredientDictMapper.selectById(22L)).thenReturn(dict);
        LocalDate customExpiry = ExpiryStatusUtil.today().plusDays(15);
        when(inventoryService.batchInbound(eq(10L), eq(1L), any(BatchInboundRequest.class)))
                .thenReturn(List.of(new InventoryItemVO(
                        900L, 10L, 22L, "鸡蛋", "EGG_BEAN", "FRIDGE",
                        new BigDecimal("12"), new BigDecimal("12"), "个",
                        ExpiryStatusUtil.today(), customExpiry, 15L, "FRESH", "IN_STOCK",
                        "SHOPPING_IMPORT", null, null, 0, null, null
                )));
        when(shoppingListItemMapper.updateById(any(ShoppingListItem.class))).thenReturn(1);

        CheckoutShoppingListRequest req = new CheckoutShoppingListRequest(
                List.of(301L),
                List.of(new CheckoutShoppingListRequest.OverrideItem(301L, "FRIDGE", customExpiry))
        );
        ShoppingCheckoutResultVO result = service.checkoutToInventory(10L, 1L, req);

        assertEquals(1, result.importedCount());
        assertEquals("IMPORTED", item.getStatus());

        ArgumentCaptor<BatchInboundRequest> batchCaptor = ArgumentCaptor.forClass(BatchInboundRequest.class);
        verify(inventoryService).batchInbound(eq(10L), eq(1L), batchCaptor.capture());
        assertEquals("SHOPPING_IMPORT", batchCaptor.getValue().sourceType());
        assertEquals("SHOPPING_LIST", batchCaptor.getValue().refType());
        assertEquals(customExpiry, batchCaptor.getValue().items().get(0).expiryDate());
    }
}

package com.yudi.backend.ai;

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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CookingToolsTest {

    @Mock
    private InventoryItemMapper inventoryItemMapper;

    @Mock
    private IngredientDictService ingredientDictService;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private ShoppingListItemMapper shoppingListItemMapper;

    private CookingTools tools;

    @BeforeEach
    void setUp() {
        FridgeSpace space = new FridgeSpace();
        space.setId(10L);
        space.setUrgentDays(3);
        space.setNoticeDays(7);
        tools = new CookingTools(
                10L,
                2L,
                300L,
                space,
                inventoryItemMapper,
                ingredientDictService,
                inventoryService,
                shoppingListItemMapper
        );
    }

    @Test
    void querySpaceInventoryShouldReturnSnapshots() {
        InventoryItem item = new InventoryItem();
        item.setId(1L);
        item.setSpaceId(10L);
        item.setIngredientName("西红柿");
        item.setQuantity(new BigDecimal("4"));
        item.setUnit("个");
        item.setExpiryDate(ExpiryStatusUtil.today().plusDays(2));
        when(inventoryItemMapper.selectList(any())).thenReturn(List.of(item));

        List<CookingTools.InventorySnapshot> snapshots = tools.querySpaceInventory();
        assertEquals(1, snapshots.size());
        assertEquals("西红柿", snapshots.get(0).ingredientName());
        assertEquals("URGENT", snapshots.get(0).expiryStatus());
    }

    @Test
    void deductInventoryFifoShouldBindSpaceIdAndTrackDeductedBatches() {
        IngredientDict dict = new IngredientDict();
        dict.setId(22L);
        when(ingredientDictService.matchByNameOrAlias(10L, "鸡蛋")).thenReturn(dict);

        FifoDeductedBatchVO batch = new FifoDeductedBatchVO(
                5L, "鸡蛋", new BigDecimal("2"), BigDecimal.ZERO, "个", LocalDate.now().plusDays(1));
        when(inventoryService.deductByIngredientFifo(
                10L, 2L, "鸡蛋", 22L, new BigDecimal("3"), "MEAL_PLAN", 300L))
                .thenReturn(new FifoDeductionResultVO(
                        "鸡蛋", new BigDecimal("3"), new BigDecimal("2"), BigDecimal.ONE, List.of(batch)));

        FifoDeductionResultVO result = tools.deductInventoryFifo("鸡蛋", new BigDecimal("3"), "个");
        assertEquals(0, result.shortageQuantity().compareTo(BigDecimal.ONE));
        assertEquals(1, tools.getDeductedBatches().size());
        assertEquals(5L, tools.getDeductedBatches().get(0).inventoryItemId());
    }

    @Test
    void appendShoppingListItemsShouldMergePendingOrInsertNew() {
        ShoppingListItem existingPending = new ShoppingListItem();
        existingPending.setId(88L);
        existingPending.setSpaceId(10L);
        existingPending.setIngredientName("鸡蛋");
        existingPending.setQuantity(new BigDecimal("2"));
        existingPending.setUnit("个");
        existingPending.setStatus("PENDING");

        when(ingredientDictService.matchByNameOrAlias(10L, "鸡蛋")).thenReturn(null);
        when(ingredientDictService.matchByNameOrAlias(10L, "大蒜")).thenReturn(null);
        when(shoppingListItemMapper.selectOne(any())).thenReturn(existingPending, (ShoppingListItem) null);
        when(shoppingListItemMapper.insert(any(ShoppingListItem.class))).thenAnswer(inv -> {
            ShoppingListItem s = inv.getArgument(0);
            s.setId(89L);
            return 1;
        });

        List<CookingTools.AppendedShoppingItemVO> result = tools.appendShoppingListItems(List.of(
                new CookingTools.ShortageItemInput("鸡蛋", new BigDecimal("4"), "个"),
                new CookingTools.ShortageItemInput("大蒜", new BigDecimal("100"), "g")
        ));

        assertEquals(2, result.size());
        assertTrue(result.get(0).merged());
        assertEquals(0, existingPending.getQuantity().compareTo(new BigDecimal("6")));
        verify(shoppingListItemMapper).updateById(existingPending);

        assertFalse(result.get(1).merged());
        ArgumentCaptor<ShoppingListItem> insertCaptor = ArgumentCaptor.forClass(ShoppingListItem.class);
        verify(shoppingListItemMapper).insert(insertCaptor.capture());
        assertEquals("MEAL_SHORTAGE", insertCaptor.getValue().getSourceType());
        assertEquals(300L, insertCaptor.getValue().getSourceRefId());
        assertEquals(10L, insertCaptor.getValue().getSpaceId());
    }

    @Test
    void appendShoppingListItemsShouldSkipDatabaseWhenSkipShoppingListEnabled() {
        FridgeSpace space = new FridgeSpace();
        space.setId(10L);
        CookingTools skipTools = new CookingTools(
                10L, 2L, 301L, space,
                inventoryItemMapper, ingredientDictService, inventoryService, shoppingListItemMapper, true);

        List<CookingTools.AppendedShoppingItemVO> result = skipTools.appendShoppingListItems(List.of(
                new CookingTools.ShortageItemInput("大蒜", new BigDecimal("5"), "瓣")
        ));

        assertEquals(1, result.size());
        assertEquals("大蒜", result.get(0).ingredientName());
        assertFalse(result.get(0).merged());
        org.mockito.Mockito.verifyNoInteractions(shoppingListItemMapper);
    }
}

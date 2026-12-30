package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.inventory.BatchInboundRequest;
import com.yudi.backend.dto.inventory.ConsumeInventoryRequest;
import com.yudi.backend.dto.inventory.DiscardInventoryRequest;
import com.yudi.backend.dto.inventory.InboundInventoryItemRequest;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.entity.InventoryLog;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.IngredientDictMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.InventoryLogMapper;
import com.yudi.backend.service.impl.InventoryServiceImpl;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.inventory.FifoDeductionResultVO;
import com.yudi.backend.vo.inventory.InventoryItemVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceImplTest {

    @Mock
    private InventoryItemMapper inventoryItemMapper;

    @Mock
    private InventoryLogMapper inventoryLogMapper;

    @Mock
    private IngredientDictMapper ingredientDictMapper;

    @Mock
    private SpacePermissionService spacePermissionService;

    private InventoryServiceImpl service;
    private FridgeSpace space;

    @BeforeEach
    void setUp() {
        service = new InventoryServiceImpl(
                inventoryItemMapper, inventoryLogMapper, ingredientDictMapper, spacePermissionService);
        space = new FridgeSpace();
        space.setId(100L);
        space.setUrgentDays(3);
        space.setNoticeDays(7);
        when(spacePermissionService.requireMember(100L, 1L)).thenReturn(space);
    }

    @Test
    void inboundSingleAndBatchShouldAutoFillDictAndWriteLogs() {
        IngredientDict tomato = new IngredientDict();
        tomato.setId(5L);
        tomato.setStandardName("西红柿");
        tomato.setCategory("VEGETABLE");
        tomato.setDefaultZone("FRIDGE");
        tomato.setDefaultShelfLifeDays(7);
        tomato.setDefaultUnit("个");
        tomato.setEnabled(true);

        when(ingredientDictMapper.selectById(5L)).thenReturn(tomato);
        AtomicLong idGen = new AtomicLong(1000L);
        when(inventoryItemMapper.insert(any(InventoryItem.class))).thenAnswer(inv -> {
            InventoryItem item = inv.getArgument(0);
            item.setId(idGen.incrementAndGet());
            return 1;
        });
        when(inventoryItemMapper.selectById(any())).thenReturn(null);

        LocalDate buyDate = ExpiryStatusUtil.today();
        InventoryItemVO single = service.inboundSingle(100L, 1L, new InboundInventoryItemRequest(
                5L, null, null, null, new BigDecimal("4"), null, buyDate, null, "超市采购"
        ));

        assertEquals("西红柿", single.ingredientName());
        assertEquals("FRIDGE", single.storageZone());
        assertEquals("个", single.unit());
        assertEquals(buyDate.plusDays(7), single.expiryDate());

        List<InventoryItemVO> batch = service.batchInbound(100L, 1L, new BatchInboundRequest(
                List.of(
                        new InboundInventoryItemRequest(5L, null, null, null, new BigDecimal("2"), null, buyDate, null, null),
                        new InboundInventoryItemRequest(null, "自制卤肉", "MEAT", "FREEZER", new BigDecimal("500"), "g", buyDate, buyDate.plusDays(30), null)
                ),
                "AI_RECEIPT", "AI_INTAKE", 88L
        ));
        assertEquals(2, batch.size());

        ArgumentCaptor<InventoryLog> logCaptor = ArgumentCaptor.forClass(InventoryLog.class);
        verify(inventoryLogMapper, times(3)).insert(logCaptor.capture());
        assertEquals("INBOUND", logCaptor.getAllValues().get(0).getChangeType());
        assertEquals("AI_INTAKE", logCaptor.getAllValues().get(2).getRefType());
        assertEquals(88L, logCaptor.getAllValues().get(2).getRefId());
    }

    @Test
    void consumeAndDiscardShouldEnforceBalanceAndOptimisticLock() {
        InventoryItem item = inStockItem(201L, "鸡胸肉", new BigDecimal("300"), ExpiryStatusUtil.today().plusDays(2));
        when(inventoryItemMapper.selectById(201L)).thenReturn(item);

        BusinessException insufficient = assertThrows(BusinessException.class,
                () -> service.consumeItem(100L, 201L, 1L, new ConsumeInventoryRequest(new BigDecimal("400"), null)));
        assertEquals(ErrorCode.INVENTORY_INSUFFICIENT.getCode(), insufficient.getCode());

        // 乐观锁冲突返回 0
        when(inventoryItemMapper.updateById(any(InventoryItem.class))).thenReturn(0);
        BusinessException conflict = assertThrows(BusinessException.class,
                () -> service.consumeItem(100L, 201L, 1L, new ConsumeInventoryRequest(new BigDecimal("100"), null)));
        assertEquals(ErrorCode.OPERATION_FAILED.getCode(), conflict.getCode());

        // 重置余量并消耗归零
        item.setQuantity(new BigDecimal("300"));
        item.setStatus("IN_STOCK");
        when(inventoryItemMapper.updateById(any(InventoryItem.class))).thenReturn(1);
        InventoryItemVO consumed = service.consumeItem(100L, 201L, 1L,
                new ConsumeInventoryRequest(new BigDecimal("300"), "全部炒菜用完"));
        assertEquals("CONSUMED", consumed.status());
        assertEquals(0, consumed.quantity().compareTo(BigDecimal.ZERO));

        // 报损测试
        InventoryItem spoiledItem = inStockItem(202L, "草莓", new BigDecimal("2"), ExpiryStatusUtil.today().minusDays(1));
        when(inventoryItemMapper.selectById(202L)).thenReturn(spoiledItem);
        InventoryItemVO discarded = service.discardItem(100L, 202L, 1L, new DiscardInventoryRequest("EXPIRED", "过期发霉"));
        assertEquals("DISCARDED", discarded.status());
        assertEquals("EXPIRED", discarded.discardReason());
        assertEquals(0, discarded.quantity().compareTo(BigDecimal.ZERO));
    }

    @Test
    void deleteItemShouldRejectWhenActionLogsExist() {
        InventoryItem item = inStockItem(301L, "鸡蛋", new BigDecimal("10"), ExpiryStatusUtil.today().plusDays(10));
        when(inventoryItemMapper.selectById(301L)).thenReturn(item);
        when(inventoryLogMapper.selectCount(any())).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.deleteItem(100L, 301L, 1L));
        assertEquals(ErrorCode.INVENTORY_STATUS_INVALID.getCode(), ex.getCode());
    }

    @Test
    void deductByIngredientFifoShouldDeductEarliestFirstAndReturnShortage() {
        LocalDate today = ExpiryStatusUtil.today();
        InventoryItem batch1 = inStockItem(1L, "鸡蛋", new BigDecimal("2"), today.plusDays(1));
        InventoryItem batch2 = inStockItem(2L, "鸡蛋", new BigDecimal("3"), today.plusDays(5));

        when(inventoryItemMapper.selectList(any())).thenReturn(List.of(batch1, batch2));
        when(inventoryItemMapper.updateById(any(InventoryItem.class))).thenReturn(1);

        FifoDeductionResultVO result = service.deductByIngredientFifo(
                100L, 1L, "鸡蛋", 22L, new BigDecimal("7"), "MEAL_PLAN", 500L);

        assertEquals(0, result.totalDeducted().compareTo(new BigDecimal("5")));
        assertEquals(0, result.shortageQuantity().compareTo(new BigDecimal("2")));
        assertEquals(2, result.deductedBatches().size());
        assertEquals(1L, result.deductedBatches().get(0).inventoryItemId());
        assertEquals(0, result.deductedBatches().get(0).deductedQuantity().compareTo(new BigDecimal("2")));
        assertEquals("CONSUMED", batch1.getStatus());
        assertEquals("CONSUMED", batch2.getStatus());

        ArgumentCaptor<InventoryLog> logCaptor = ArgumentCaptor.forClass(InventoryLog.class);
        verify(inventoryLogMapper, times(2)).insert(logCaptor.capture());
        assertEquals("COOKING_DEDUCT", logCaptor.getAllValues().get(0).getChangeType());
        assertEquals("URGENT", logCaptor.getAllValues().get(0).getExpiryStatusAtAction());
        assertEquals("NOTICE", logCaptor.getAllValues().get(1).getExpiryStatusAtAction());
    }

    private static InventoryItem inStockItem(Long id, String name, BigDecimal qty, LocalDate expiryDate) {
        InventoryItem item = new InventoryItem();
        item.setId(id);
        item.setSpaceId(100L);
        item.setIngredientId(22L);
        item.setIngredientName(name);
        item.setCategory("EGG_BEAN");
        item.setStorageZone("FRIDGE");
        item.setQuantity(qty);
        item.setInitialQuantity(qty);
        item.setUnit("个");
        item.setPurchaseDate(ExpiryStatusUtil.today().minusDays(2));
        item.setExpiryDate(expiryDate);
        item.setStatus("IN_STOCK");
        item.setSourceType("MANUAL");
        item.setVersion(0);
        return item;
    }
}

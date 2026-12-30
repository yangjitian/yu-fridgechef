package com.yudi.backend.service;

import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.inventory.BatchInboundRequest;
import com.yudi.backend.dto.inventory.ConsumeInventoryRequest;
import com.yudi.backend.dto.inventory.DiscardInventoryRequest;
import com.yudi.backend.dto.inventory.InboundInventoryItemRequest;
import com.yudi.backend.dto.inventory.UpdateInventoryItemRequest;
import com.yudi.backend.vo.inventory.FifoDeductionResultVO;
import com.yudi.backend.vo.inventory.InventoryItemVO;
import com.yudi.backend.vo.inventory.InventoryLogVO;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 冰箱库存批次、流水账与 FIFO 扣减服务。
 */
public interface InventoryService {

    PageResult<InventoryItemVO> pageInventory(
            Long spaceId, Long userId, String status, String storageZone, String category,
            String expiryStatus, String keyword, long current, long size);

    InventoryItemVO inboundSingle(Long spaceId, Long userId, InboundInventoryItemRequest request);

    List<InventoryItemVO> batchInbound(Long spaceId, Long userId, BatchInboundRequest request);

    InventoryItemVO updateItem(Long spaceId, Long itemId, Long userId, UpdateInventoryItemRequest request);

    InventoryItemVO consumeItem(Long spaceId, Long itemId, Long userId, ConsumeInventoryRequest request);

    InventoryItemVO discardItem(Long spaceId, Long itemId, Long userId, DiscardInventoryRequest request);

    void deleteItem(Long spaceId, Long itemId, Long userId);

    PageResult<InventoryLogVO> pageLogs(
            Long spaceId, Long userId, String changeType, Long inventoryItemId,
            OffsetDateTime startTime, OffsetDateTime endTime, long current, long size);

    /**
     * 按过期日升序（FIFO）扣减指定食材在库余量，库存不足时尽量扣完并返回精确缺口量。
     */
    FifoDeductionResultVO deductByIngredientFifo(
            Long spaceId, Long operatorId, String ingredientName, Long ingredientId,
            BigDecimal requiredQty, String refType, Long refId);
}

package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.inventory.BatchInboundRequest;
import com.yudi.backend.dto.inventory.ConsumeInventoryRequest;
import com.yudi.backend.dto.inventory.DiscardInventoryRequest;
import com.yudi.backend.dto.inventory.InboundInventoryItemRequest;
import com.yudi.backend.dto.inventory.UpdateInventoryItemRequest;
import com.yudi.backend.service.InventoryService;
import com.yudi.backend.vo.inventory.InventoryItemVO;
import com.yudi.backend.vo.inventory.InventoryLogVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 冰箱库存批次与流水账接口控制器。
 */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @GetMapping
    public BaseResponse<PageResult<InventoryItemVO>> pageInventory(
            @PathVariable Long spaceId,
            @RequestParam(required = false, defaultValue = "IN_STOCK") String status,
            @RequestParam(required = false) String storageZone,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String expiryStatus,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return BaseResponse.success(inventoryService.pageInventory(
                spaceId, UserContext.getUserId(), status, storageZone, category, expiryStatus, keyword, current, size));
    }

    @PostMapping
    public BaseResponse<InventoryItemVO> inboundSingle(
            @PathVariable Long spaceId,
            @Valid @RequestBody InboundInventoryItemRequest request) {
        return BaseResponse.success(inventoryService.inboundSingle(spaceId, UserContext.getUserId(), request));
    }

    @PostMapping("/batch")
    public BaseResponse<List<InventoryItemVO>> batchInbound(
            @PathVariable Long spaceId,
            @Valid @RequestBody BatchInboundRequest request) {
        return BaseResponse.success(inventoryService.batchInbound(spaceId, UserContext.getUserId(), request));
    }

    @PutMapping("/{itemId}")
    public BaseResponse<InventoryItemVO> updateItem(
            @PathVariable Long spaceId,
            @PathVariable Long itemId,
            @Valid @RequestBody UpdateInventoryItemRequest request) {
        return BaseResponse.success(inventoryService.updateItem(spaceId, itemId, UserContext.getUserId(), request));
    }

    @PostMapping("/{itemId}/consume")
    public BaseResponse<InventoryItemVO> consumeItem(
            @PathVariable Long spaceId,
            @PathVariable Long itemId,
            @Valid @RequestBody ConsumeInventoryRequest request) {
        return BaseResponse.success(inventoryService.consumeItem(spaceId, itemId, UserContext.getUserId(), request));
    }

    @PostMapping("/{itemId}/discard")
    public BaseResponse<InventoryItemVO> discardItem(
            @PathVariable Long spaceId,
            @PathVariable Long itemId,
            @Valid @RequestBody DiscardInventoryRequest request) {
        return BaseResponse.success(inventoryService.discardItem(spaceId, itemId, UserContext.getUserId(), request));
    }

    @DeleteMapping("/{itemId}")
    public BaseResponse<Void> deleteItem(
            @PathVariable Long spaceId,
            @PathVariable Long itemId) {
        inventoryService.deleteItem(spaceId, itemId, UserContext.getUserId());
        return BaseResponse.success();
    }

    @GetMapping("/logs")
    public BaseResponse<PageResult<InventoryLogVO>> pageLogs(
            @PathVariable Long spaceId,
            @RequestParam(required = false) String changeType,
            @RequestParam(required = false) Long inventoryItemId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime startTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime endTime,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return BaseResponse.success(inventoryService.pageLogs(
                spaceId, UserContext.getUserId(), changeType, inventoryItemId, startTime, endTime, current, size));
    }
}

package com.yudi.backend.dto.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 批量食材入库请求（表单批量录入 / AI 入库草稿确认 / 采购转入）。
 */
public record BatchInboundRequest(
        @NotEmpty(message = "批量入库列表不能为空")
        @Size(max = 100, message = "单次批量入库最多支持 100 条")
        @Valid
        List<InboundInventoryItemRequest> items,

        String sourceType,

        String refType,

        Long refId
) {
}

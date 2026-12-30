package com.yudi.backend.dto.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * AI 解析草稿核对确认入库请求。
 */
public record AiParseConfirmRequest(
        @NotEmpty(message = "确认入库明细不能为空")
        @Size(max = 100, message = "单次确认入库最多支持 100 条")
        @Valid
        List<InboundInventoryItemRequest> items
) {
}

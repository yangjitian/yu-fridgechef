package com.yudi.backend.vo.inventory;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * AI 解析并经过标准食材字典归一化补全的可编辑入库草稿条目。
 */
public record AiParsedDraftItemVO(
        Long ingredientId,
        String rawName,
        String ingredientName,
        String category,
        String storageZone,
        BigDecimal quantity,
        String unit,
        LocalDate purchaseDate,
        LocalDate expiryDate,
        Double confidence,
        boolean matchedFromDict,
        String note,
        String imageKey,
        String imageUrl
) {
}

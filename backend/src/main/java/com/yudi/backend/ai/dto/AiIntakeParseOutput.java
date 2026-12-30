package com.yudi.backend.ai.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Spring AI Structured Output 智能入库解析输出模型。
 */
public record AiIntakeParseOutput(List<ParsedItem> items) {

    public record ParsedItem(
            String rawName,
            String normalizedName,
            BigDecimal quantity,
            String unit,
            String storageZone,
            Integer shelfLifeDays,
            String expiryDate,
            Double confidence,
            String note
    ) {
    }
}

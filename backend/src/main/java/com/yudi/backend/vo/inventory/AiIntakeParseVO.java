package com.yudi.backend.vo.inventory;

import java.util.List;

/**
 * AI 智能入库解析结果视图。
 */
public record AiIntakeParseVO(
        Long recordId,
        Long spaceId,
        String inputType,
        String status,
        String modelName,
        Integer latencyMs,
        List<AiParsedDraftItemVO> items
) {
}

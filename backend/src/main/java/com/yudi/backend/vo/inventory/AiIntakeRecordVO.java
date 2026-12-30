package com.yudi.backend.vo.inventory;

import com.yudi.backend.entity.AiIntakeRecord;

import java.time.OffsetDateTime;

/**
 * AI 智能入库解析审计历史视图。
 */
public record AiIntakeRecordVO(
        Long id,
        Long spaceId,
        Long userId,
        String inputType,
        String rawText,
        String status,
        Integer confirmedCount,
        String modelName,
        Integer latencyMs,
        String errorMessage,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {

    public static AiIntakeRecordVO from(AiIntakeRecord record) {
        return new AiIntakeRecordVO(
                record.getId(),
                record.getSpaceId(),
                record.getUserId(),
                record.getInputType(),
                record.getRawText(),
                record.getStatus(),
                record.getConfirmedCount(),
                record.getModelName(),
                record.getLatencyMs(),
                record.getErrorMessage(),
                record.getCreatedAt(),
                record.getUpdatedAt()
        );
    }
}

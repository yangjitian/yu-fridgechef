package com.yudi.backend.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.yudi.backend.handler.JsonbRawStringTypeHandler;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * AI 智能入库解析审计实体（对应 {@code ai_intake_record}）。
 */
@Data
@TableName(value = "ai_intake_record", autoResultMap = true)
public class AiIntakeRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private Long userId;

    private String inputType;

    private String rawText;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String parsedItemsJson;

    private String status;

    private Integer confirmedCount;

    private String modelName;

    private Integer latencyMs;

    private String errorMessage;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

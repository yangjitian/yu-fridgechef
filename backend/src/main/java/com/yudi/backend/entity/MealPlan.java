package com.yudi.backend.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.yudi.backend.handler.JsonbRawStringTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * AI 动态配餐方案主表实体（对应 {@code meal_plan}）。
 */
@Data
@TableName(value = "meal_plan", autoResultMap = true)
public class MealPlan {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private Long createdBy;

    private String mealType;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String participantUserIds;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String mergedHardConstraints;

    private Boolean preferExpiring;

    private Integer maxCookMinutes;

    private String extraRequirement;

    private String planSummary;

    private String safetyNotes;

    private BigDecimal totalCalories;

    private String status;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String toolExecutionSummary;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

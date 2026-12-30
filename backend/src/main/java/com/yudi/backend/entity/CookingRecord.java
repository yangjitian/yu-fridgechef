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
 * 烹饪执行记录实体（对应 {@code cooking_record}，只增不删）。
 */
@Data
@TableName(value = "cooking_record", autoResultMap = true)
public class CookingRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private Long mealPlanId;

    private String dishName;

    private Long operatorId;

    private Integer servings;

    private BigDecimal calories;

    private BigDecimal proteinG;

    private BigDecimal fatG;

    private BigDecimal carbsG;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String deductedItemsJson;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String shortageItemsJson;

    private Integer rating;

    private String notes;

    private OffsetDateTime cookedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

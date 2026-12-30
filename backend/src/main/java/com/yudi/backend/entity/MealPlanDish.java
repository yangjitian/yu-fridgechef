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
 * 配餐方案菜品明细实体（对应 {@code meal_plan_dish}）。
 */
@Data
@TableName(value = "meal_plan_dish", autoResultMap = true)
public class MealPlanDish {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long mealPlanId;

    private Long spaceId;

    private String dishName;

    private Integer cookMinutes;

    private String difficulty;

    private Integer servings;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String ingredientsJson;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String expiringUsedJson;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String shortagesJson;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String stepsJson;

    private BigDecimal calories;

    private BigDecimal proteinG;

    private BigDecimal fatG;

    private BigDecimal carbsG;

    private Boolean selectedForCook;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

package com.yudi.backend.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.yudi.backend.handler.JsonbStringListTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 标准食材字典与空间私有食材实体（对应 {@code ingredient_dict}）。
 */
@Data
@TableName(value = "ingredient_dict", autoResultMap = true)
public class IngredientDict {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private String standardName;

    @TableField(typeHandler = JsonbStringListTypeHandler.class)
    private List<String> aliases;

    private String category;

    private String defaultZone;

    private Integer defaultShelfLifeDays;

    private String defaultUnit;

    private BigDecimal unitGramRatio;

    @TableField("calories_per_100g")
    private BigDecimal caloriesPer100g;

    @TableField("protein_per_100g")
    private BigDecimal proteinPer100g;

    @TableField("fat_per_100g")
    private BigDecimal fatPer100g;

    @TableField("carbs_per_100g")
    private BigDecimal carbsPer100g;

    private Boolean enabled;

    private Long createdBy;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

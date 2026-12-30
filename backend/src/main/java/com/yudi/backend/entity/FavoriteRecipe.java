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
 * 空间收藏菜谱实体（对应 {@code favorite_recipe}）。
 */
@Data
@TableName(value = "favorite_recipe", autoResultMap = true)
public class FavoriteRecipe {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private String dishName;

    private Integer cookMinutes;

    private String difficulty;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String ingredientsJson;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String stepsJson;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String nutritionJson;

    @TableField(typeHandler = JsonbRawStringTypeHandler.class)
    private String tagsJson;

    private Long sourceMealPlanId;

    private Long createdBy;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

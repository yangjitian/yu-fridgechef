package com.yudi.backend.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.yudi.backend.handler.JsonbStringListTypeHandler;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 个人饮食偏好与忌口画像实体（对应 {@code user_dietary_profile}）。
 */
@Data
@TableName(value = "user_dietary_profile", autoResultMap = true)
public class UserDietaryProfile {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    @TableField(typeHandler = JsonbStringListTypeHandler.class)
    private List<String> allergens;

    @TableField(typeHandler = JsonbStringListTypeHandler.class)
    private List<String> dislikedIngredients;

    @TableField(typeHandler = JsonbStringListTypeHandler.class)
    private List<String> dietaryRestrictions;

    @TableField(typeHandler = JsonbStringListTypeHandler.class)
    private List<String> tastePreferences;

    @TableField(typeHandler = JsonbStringListTypeHandler.class)
    private List<String> avoidedCookingMethods;

    private String healthGoal;

    private Integer dailyCalorieTarget;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

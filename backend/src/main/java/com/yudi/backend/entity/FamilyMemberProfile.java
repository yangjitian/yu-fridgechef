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
 * 无账号家庭共同用餐成员档案实体（对应 {@code family_member_profile}）。
 */
@Data
@TableName(value = "family_member_profile", autoResultMap = true)
public class FamilyMemberProfile {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private Long linkedUserId;

    private String nickname;

    private Boolean isMe;

    @TableField(typeHandler = JsonbStringListTypeHandler.class)
    private List<String> allergens;

    @TableField(typeHandler = JsonbStringListTypeHandler.class)
    private List<String> dislikedIngredients;

    private String healthGoal;

    private Integer dailyCalorieTarget;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

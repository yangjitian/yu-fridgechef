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
 * 家庭/宿舍冰箱空间实体（对应 {@code fridge_space}）。
 */
@Data
@TableName(value = "fridge_space", autoResultMap = true)
public class FridgeSpace {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String spaceName;

    private String spaceType;

    private Long ownerId;

    private String inviteCode;

    private OffsetDateTime inviteCodeExpiresAt;

    @TableField(typeHandler = JsonbStringListTypeHandler.class)
    private List<String> zonesJson;

    private Integer noticeDays;

    private Integer urgentDays;

    private Boolean emailAlertEnabled;

    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

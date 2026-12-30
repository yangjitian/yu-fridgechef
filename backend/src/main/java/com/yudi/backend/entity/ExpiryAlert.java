package com.yudi.backend.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 临期分级预警记录实体（对应 {@code expiry_alert}）。
 */
@Data
@TableName("expiry_alert")
public class ExpiryAlert {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private Long inventoryItemId;

    private String ingredientName;

    private String alertLevel;

    private LocalDate alertDate;

    private Integer daysRemaining;

    private Boolean isRead;

    private Boolean emailSent;

    private String handledAction;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

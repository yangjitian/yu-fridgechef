package com.yudi.backend.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 冰箱库存批次实体（对应 {@code inventory_item}）。
 */
@Data
@TableName("inventory_item")
public class InventoryItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private Long ingredientId;

    private String ingredientName;

    private String category;

    private String storageZone;

    private BigDecimal quantity;

    private BigDecimal initialQuantity;

    private String unit;

    private LocalDate purchaseDate;

    private LocalDate expiryDate;

    private String status;

    private String sourceType;

    private String discardReason;

    private String remark;

    private Long createdBy;

    @Version
    private Integer version;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

package com.yudi.backend.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 库存变更流水账实体（对应 {@code inventory_log}，只增不删）。
 */
@Data
@TableName("inventory_log")
public class InventoryLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private Long inventoryItemId;

    private String ingredientName;

    private String changeType;

    private BigDecimal quantityDelta;

    private BigDecimal quantityAfter;

    private String unit;

    private String expiryStatusAtAction;

    private String refType;

    private Long refId;

    private Long operatorId;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
}

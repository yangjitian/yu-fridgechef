package com.yudi.backend.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 空间共享采购清单实体（对应 {@code shopping_list_item}）。
 */
@Data
@TableName("shopping_list_item")
public class ShoppingListItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long spaceId;

    private Long ingredientId;

    private String ingredientName;

    private String category;

    private BigDecimal quantity;

    private String unit;

    private String sourceType;

    private Long sourceRefId;

    private String status;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long assignedTo;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long purchasedBy;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private OffsetDateTime purchasedAt;

    private String remark;

    private Long createdBy;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}

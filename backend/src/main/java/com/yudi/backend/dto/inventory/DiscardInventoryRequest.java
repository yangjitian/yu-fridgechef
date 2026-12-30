package com.yudi.backend.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 过期/变质报损丢弃请求。
 */
public record DiscardInventoryRequest(
        @NotBlank(message = "报损原因不能为空")
        String discardReason,

        @Size(max = 300, message = "备注长度不能超过 300 个字符")
        String remark
) {
}

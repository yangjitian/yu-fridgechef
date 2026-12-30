package com.yudi.backend.dto.expiry;

import jakarta.validation.constraints.NotBlank;

/**
 * 更新预警闭环处置动作请求。
 */
public record HandleExpiryAlertRequest(
        @NotBlank(message = "处置动作不能为空")
        String handledAction
) {
}

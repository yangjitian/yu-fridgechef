package com.yudi.backend.dto.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * 登录请求（支持 {@code PASSWORD} 与 {@code EMAIL_CODE} 两种模式）。
 */
public record LoginRequest(
        @NotBlank(message = "登录方式不能为空")
        String loginType,

        String account,

        String password,

        String email,

        String code
) {
}

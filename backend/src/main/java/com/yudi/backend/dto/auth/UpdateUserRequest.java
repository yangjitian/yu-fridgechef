package com.yudi.backend.dto.auth;

import jakarta.validation.constraints.Size;

/**
 * 更新个人基础资料请求。
 */
public record UpdateUserRequest(
        @Size(max = 50, message = "昵称长度不能超过 50 个字符")
        String nickname,

        @Size(max = 500, message = "头像地址长度不能超过 500 个字符")
        String avatarUrl
) {
}

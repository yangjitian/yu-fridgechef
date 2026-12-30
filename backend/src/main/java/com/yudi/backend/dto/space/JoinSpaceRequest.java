package com.yudi.backend.dto.space;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 通过邀请码加入空间请求。
 */
public record JoinSpaceRequest(
        @NotBlank(message = "邀请码不能为空")
        @Size(max = 16, message = "邀请码格式不正确")
        String inviteCode
) {
}

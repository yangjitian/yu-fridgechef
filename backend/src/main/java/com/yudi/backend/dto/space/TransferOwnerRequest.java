package com.yudi.backend.dto.space;

import jakarta.validation.constraints.NotNull;

/**
 * 空间主权限移交请求。
 */
public record TransferOwnerRequest(
        @NotNull(message = "目标成员 ID 不能为空")
        Long targetUserId
) {
}

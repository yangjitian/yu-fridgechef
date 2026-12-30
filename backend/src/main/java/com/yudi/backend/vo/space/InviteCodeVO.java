package com.yudi.backend.vo.space;

import java.time.OffsetDateTime;

/**
 * 空间邀请码刷新响应。
 */
public record InviteCodeVO(
        String inviteCode,
        OffsetDateTime inviteCodeExpiresAt
) {
}

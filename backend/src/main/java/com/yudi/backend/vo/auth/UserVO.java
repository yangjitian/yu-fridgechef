package com.yudi.backend.vo.auth;

import com.yudi.backend.entity.SysUser;

import java.time.OffsetDateTime;

/**
 * 对外展示的用户信息视图（绝不包含 {@code passwordHash}）。
 */
public record UserVO(
        Long id,
        String username,
        String email,
        String nickname,
        String avatarUrl,
        String role,
        Integer status,
        OffsetDateTime createdAt
) {

    public static UserVO from(SysUser user) {
        if (user == null) {
            return null;
        }
        return new UserVO(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getNickname(),
                user.getAvatarUrl(),
                user.getRole(),
                user.getStatus(),
                user.getCreatedAt()
        );
    }
}

package com.yudi.backend.vo.auth;

/**
 * 登录成功响应视图。
 */
public record LoginVO(
        String token,
        long expireSeconds,
        UserVO user
) {
}

package com.yudi.backend.util;

import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTPayload;
import cn.hutool.jwt.JWTUtil;
import cn.hutool.jwt.JWTValidator;
import cn.hutool.jwt.signers.JWTSignerUtil;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.config.AppProperties;
import com.yudi.backend.exception.ThrowUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT 令牌签发与解析校验工具（基于 Hutool HS256）。
 */
@Component
@RequiredArgsConstructor
public class JwtUtil {

    private static final String CLAIM_USER_ID = "userId";
    private static final String CLAIM_USERNAME = "username";
    private static final String CLAIM_ROLE = "role";

    private final AppProperties appProperties;

    /**
     * 解析后的令牌载荷。
     */
    public record TokenPayload(Long userId, String username, String role, Date expiresAt) {
    }

    /**
     * 生成携带用户 ID、账号与角色的 JWT 令牌。
     */
    public String generateToken(Long userId, String username, String role) {
        byte[] secretBytes = resolveSecretBytes();
        long expireSeconds = Math.max(appProperties.getJwt().getExpireSeconds(), 60L);
        long nowMillis = System.currentTimeMillis();
        Date issuedAt = new Date(nowMillis);
        Date expiresAt = new Date(nowMillis + expireSeconds * 1000L);

        Map<String, Object> payload = new HashMap<>(4);
        payload.put(CLAIM_USER_ID, userId);
        payload.put(CLAIM_USERNAME, username);
        payload.put(CLAIM_ROLE, role);

        return JWT.create()
                .addPayloads(payload)
                .setIssuedAt(issuedAt)
                .setExpiresAt(expiresAt)
                .setSigner(JWTSignerUtil.hs256(secretBytes))
                .sign();
    }

    /**
     * 验证令牌签名与有效期，并提取用户身份载荷。
     */
    public TokenPayload parseAndVerify(String token) {
        ThrowUtils.throwIf(!StringUtils.hasText(token), ErrorCode.NOT_LOGIN);
        byte[] secretBytes = resolveSecretBytes();

        final JWT jwt;
        try {
            jwt = JWTUtil.parseToken(token);
        } catch (Exception e) {
            ThrowUtils.throwIf(true, ErrorCode.TOKEN_INVALID);
            return null;
        }

        boolean signatureValid;
        try {
            signatureValid = jwt.setSigner(JWTSignerUtil.hs256(secretBytes)).verify();
        } catch (Exception e) {
            signatureValid = false;
        }
        ThrowUtils.throwIf(!signatureValid, ErrorCode.TOKEN_INVALID);

        try {
            JWTValidator.of(jwt).validateDate(new Date());
        } catch (Exception e) {
            ThrowUtils.throwIf(true, ErrorCode.TOKEN_EXPIRED);
        }

        Object userIdObj = jwt.getPayload(CLAIM_USER_ID);
        Object usernameObj = jwt.getPayload(CLAIM_USERNAME);
        Object roleObj = jwt.getPayload(CLAIM_ROLE);
        ThrowUtils.throwIf(userIdObj == null || usernameObj == null || roleObj == null, ErrorCode.TOKEN_INVALID);

        Date expiresAt = jwt.getPayloads().getDate(JWTPayload.EXPIRES_AT);
        try {
            Long userId = Long.valueOf(userIdObj.toString());
            return new TokenPayload(userId, usernameObj.toString(), roleObj.toString(), expiresAt);
        } catch (NumberFormatException e) {
            ThrowUtils.throwIf(true, ErrorCode.TOKEN_INVALID);
            return null;
        }
    }

    private byte[] resolveSecretBytes() {
        String secret = appProperties.getJwt().getSecret();
        ThrowUtils.throwIf(!StringUtils.hasText(secret), ErrorCode.SYSTEM_ERROR, "服务端认证配置未就绪，请联系管理员");
        return secret.getBytes(StandardCharsets.UTF_8);
    }
}

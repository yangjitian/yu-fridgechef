package com.yudi.backend.util;

import cn.hutool.jwt.JWT;
import cn.hutool.jwt.signers.JWTSignerUtil;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.config.AppProperties;
import com.yudi.backend.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtUtilTest {

    private static final String TEST_SECRET = "fridgechef-jwt-test-secret-key-at-least-32-chars";

    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret(TEST_SECRET);
        props.getJwt().setExpireDays(7L);
        jwtUtil = new JwtUtil(props);
    }

    @Test
    void generateAndParseShouldPreserveClaims() {
        String token = jwtUtil.generateToken(101L, "chef_alice", "USER");
        JwtUtil.TokenPayload payload = jwtUtil.parseAndVerify(token);

        assertEquals(101L, payload.userId());
        assertEquals("chef_alice", payload.username());
        assertEquals("USER", payload.role());
        assertNotNull(payload.expiresAt());
    }

    @Test
    void blankOrTamperedTokenShouldThrowExpectedErrorCode() {
        BusinessException blankEx = assertThrows(BusinessException.class, () -> jwtUtil.parseAndVerify("  "));
        assertEquals(ErrorCode.NOT_LOGIN.getCode(), blankEx.getCode());

        String valid = jwtUtil.generateToken(1L, "admin", "ADMIN");
        String tampered = valid.substring(0, valid.length() - 4) + "xxxx";
        BusinessException invalidEx = assertThrows(BusinessException.class, () -> jwtUtil.parseAndVerify(tampered));
        assertEquals(ErrorCode.TOKEN_INVALID.getCode(), invalidEx.getCode());

        BusinessException malformedEx = assertThrows(BusinessException.class, () -> jwtUtil.parseAndVerify("not.a.jwt"));
        assertEquals(ErrorCode.TOKEN_INVALID.getCode(), malformedEx.getCode());
    }

    @Test
    void expiredTokenShouldThrowTokenExpired() {
        Date pastIssuedAt = new Date(System.currentTimeMillis() - 120_000L);
        Date pastExpiresAt = new Date(System.currentTimeMillis() - 10_000L);
        String expiredToken = JWT.create()
                .setPayload("userId", 88L)
                .setPayload("username", "dorm_user")
                .setPayload("role", "USER")
                .setIssuedAt(pastIssuedAt)
                .setExpiresAt(pastExpiresAt)
                .setSigner(JWTSignerUtil.hs256(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .sign();

        BusinessException ex = assertThrows(BusinessException.class, () -> jwtUtil.parseAndVerify(expiredToken));
        assertEquals(ErrorCode.TOKEN_EXPIRED.getCode(), ex.getCode());
    }
}

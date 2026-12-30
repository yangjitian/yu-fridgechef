package com.yudi.backend.handler;

import cn.hutool.crypto.digest.DigestUtil;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.common.PublicEndpoint;
import com.yudi.backend.common.RequireRole;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.config.AppProperties;
import com.yudi.backend.entity.SysUser;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.util.JwtUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthInterceptorTest {

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    private JwtUtil jwtUtil;
    private AuthInterceptor interceptor;
    private final DummyController dummyController = new DummyController();

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret("interceptor-test-secret-key-at-least-32-chars");
        props.getJwt().setExpireDays(7L);
        jwtUtil = new JwtUtil(props);
        interceptor = new AuthInterceptor(jwtUtil, sysUserMapper, stringRedisTemplate);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void publicEndpointAndOptionsShouldBypassAuth() throws Exception {
        MockHttpServletRequest optionsReq = new MockHttpServletRequest("OPTIONS", "/api/v1/spaces");
        assertTrue(interceptor.preHandle(optionsReq, new MockHttpServletResponse(), userHandler()));

        MockHttpServletRequest pubReq = new MockHttpServletRequest("GET", "/api/v1/health");
        assertTrue(interceptor.preHandle(pubReq, new MockHttpServletResponse(), publicHandler()));
        assertNull(UserContext.get());
    }

    @Test
    void blacklistedTokenShouldBeRejected() throws Exception {
        String token = jwtUtil.generateToken(10L, "alice", "USER");
        String blacklistKey = AuthInterceptor.TOKEN_BLACKLIST_KEY_PREFIX + DigestUtil.sha256Hex(token);
        when(stringRedisTemplate.hasKey(blacklistKey)).thenReturn(true);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/users/me");
        req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> interceptor.preHandle(req, new MockHttpServletResponse(), userHandler()));
        assertEquals(ErrorCode.TOKEN_INVALID.getCode(), ex.getCode());
    }

    @Test
    void roleBoundaryDisabledUserAndContextCleanupShouldWork() throws Exception {
        String userToken = jwtUtil.generateToken(11L, "dorm_user", "USER");
        SysUser user = new SysUser();
        user.setId(11L);
        user.setUsername("dorm_user");
        user.setRole("USER");
        user.setStatus(1);
        when(stringRedisTemplate.hasKey(AuthInterceptor.TOKEN_BLACKLIST_KEY_PREFIX + DigestUtil.sha256Hex(userToken)))
                .thenReturn(false);
        when(sysUserMapper.selectById(11L)).thenReturn(user);

        MockHttpServletRequest userReq = new MockHttpServletRequest("GET", "/api/v1/users/me");
        userReq.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + userToken);
        assertTrue(interceptor.preHandle(userReq, new MockHttpServletResponse(), userHandler()));
        assertEquals(11L, UserContext.getUserId());

        interceptor.afterCompletion(userReq, new MockHttpServletResponse(), userHandler(), null);
        assertNull(UserContext.get());

        MockHttpServletRequest adminReqByUser = new MockHttpServletRequest("GET", "/api/v1/admin/ingredients");
        adminReqByUser.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + userToken);
        BusinessException forbiddenEx = assertThrows(BusinessException.class,
                () -> interceptor.preHandle(adminReqByUser, new MockHttpServletResponse(), adminHandler()));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), forbiddenEx.getCode());

        user.setStatus(0);
        BusinessException disabledEx = assertThrows(BusinessException.class,
                () -> interceptor.preHandle(userReq, new MockHttpServletResponse(), userHandler()));
        assertEquals(ErrorCode.ACCOUNT_DISABLED.getCode(), disabledEx.getCode());
    }

    private HandlerMethod publicHandler() throws NoSuchMethodException {
        Method m = DummyController.class.getDeclaredMethod("publicMethod");
        return new HandlerMethod(dummyController, m);
    }

    private HandlerMethod userHandler() throws NoSuchMethodException {
        Method m = DummyController.class.getDeclaredMethod("userMethod");
        return new HandlerMethod(dummyController, m);
    }

    private HandlerMethod adminHandler() throws NoSuchMethodException {
        Method m = DummyController.class.getDeclaredMethod("adminMethod");
        return new HandlerMethod(dummyController, m);
    }

    static class DummyController {
        @PublicEndpoint
        public void publicMethod() {
        }

        public void userMethod() {
        }

        @RequireRole("ADMIN")
        public void adminMethod() {
        }
    }
}

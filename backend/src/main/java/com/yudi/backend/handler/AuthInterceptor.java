package com.yudi.backend.handler;

import cn.hutool.crypto.digest.DigestUtil;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.common.PublicEndpoint;
import com.yudi.backend.common.RequireRole;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.entity.SysUser;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/**
 * JWT 鉴权、登出黑名单与角色权限拦截器。
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    public static final String TOKEN_BLACKLIST_KEY_PREFIX = "auth:blacklist:";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;
    private final SysUserMapper sysUserMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        if (isPublicEndpoint(handlerMethod)) {
            return true;
        }

        String token = extractBearerToken(request.getHeader(HttpHeaders.AUTHORIZATION));
        JwtUtil.TokenPayload payload = jwtUtil.parseAndVerify(token);

        String blacklistKey = TOKEN_BLACKLIST_KEY_PREFIX + DigestUtil.sha256Hex(token);
        Boolean blacklisted = stringRedisTemplate.hasKey(blacklistKey);
        ThrowUtils.throwIf(Boolean.TRUE.equals(blacklisted), ErrorCode.TOKEN_INVALID, "登录已退出，请重新登录");

        SysUser user = sysUserMapper.selectById(payload.userId());
        ThrowUtils.throwIf(user == null, ErrorCode.TOKEN_INVALID);
        ThrowUtils.throwIf(user.getStatus() == null || user.getStatus() != 1, ErrorCode.ACCOUNT_DISABLED);

        checkRolePermission(handlerMethod, user.getRole());
        UserContext.set(user.getId(), user.getUsername(), user.getRole());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    public static String extractBearerToken(String authHeader) {
        ThrowUtils.throwIf(!StringUtils.hasText(authHeader) || !authHeader.startsWith(BEARER_PREFIX),
                ErrorCode.NOT_LOGIN);
        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        ThrowUtils.throwIf(!StringUtils.hasText(token), ErrorCode.NOT_LOGIN);
        return token;
    }

    private static boolean isPublicEndpoint(HandlerMethod handlerMethod) {
        return handlerMethod.hasMethodAnnotation(PublicEndpoint.class)
                || handlerMethod.getBeanType().isAnnotationPresent(PublicEndpoint.class);
    }

    private static void checkRolePermission(HandlerMethod handlerMethod, String userRole) {
        RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (requireRole == null) {
            requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
        }
        if (requireRole != null && requireRole.value().length > 0) {
            boolean allowed = Arrays.stream(requireRole.value()).anyMatch(role -> role.equals(userRole));
            ThrowUtils.throwIf(!allowed, ErrorCode.NO_PERMISSION, "当前账号角色无权访问该接口");
        }
    }
}

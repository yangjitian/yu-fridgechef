package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.PublicEndpoint;
import com.yudi.backend.dto.auth.LoginRequest;
import com.yudi.backend.dto.auth.RegisterRequest;
import com.yudi.backend.dto.auth.SendCodeRequest;
import com.yudi.backend.handler.AuthInterceptor;
import com.yudi.backend.service.AuthService;
import com.yudi.backend.vo.auth.LoginVO;
import com.yudi.backend.vo.auth.UserVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户认证接口控制器（验证码、注册、登录、退出登录）。
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PublicEndpoint
    @PostMapping("/send-code")
    public BaseResponse<Void> sendCode(@Valid @RequestBody SendCodeRequest request) {
        authService.sendCode(request);
        return BaseResponse.success();
    }

    @PublicEndpoint
    @PostMapping("/register")
    public BaseResponse<UserVO> register(@Valid @RequestBody RegisterRequest request) {
        return BaseResponse.success(authService.register(request));
    }

    @PublicEndpoint
    @PostMapping("/login")
    public BaseResponse<LoginVO> login(@Valid @RequestBody LoginRequest request) {
        return BaseResponse.success(authService.login(request));
    }

    @PostMapping("/logout")
    public BaseResponse<Void> logout(HttpServletRequest request) {
        String token = AuthInterceptor.extractBearerToken(request.getHeader(HttpHeaders.AUTHORIZATION));
        authService.logout(token);
        return BaseResponse.success();
    }
}

package com.yudi.backend.service;

import com.yudi.backend.dto.auth.ChangePasswordRequest;
import com.yudi.backend.dto.auth.LoginRequest;
import com.yudi.backend.dto.auth.RegisterRequest;
import com.yudi.backend.dto.auth.SendCodeRequest;
import com.yudi.backend.dto.auth.UpdateUserRequest;
import com.yudi.backend.vo.auth.LoginVO;
import com.yudi.backend.vo.auth.UserVO;

/**
 * 用户认证与个人账户服务。
 */
public interface AuthService {

    void sendCode(SendCodeRequest request);

    UserVO register(RegisterRequest request);

    LoginVO login(LoginRequest request);

    void logout(String token);

    UserVO getCurrentUser(Long userId);

    UserVO updateCurrentUser(Long userId, UpdateUserRequest request);

    void changePassword(Long userId, ChangePasswordRequest request);
}

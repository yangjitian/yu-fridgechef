package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.auth.ChangePasswordRequest;
import com.yudi.backend.dto.auth.UpdateUserRequest;
import com.yudi.backend.dto.dietary.UpdateDietaryProfileRequest;
import com.yudi.backend.service.AuthService;
import com.yudi.backend.service.DietaryProfileService;
import com.yudi.backend.vo.auth.UserVO;
import com.yudi.backend.vo.dietary.DietaryProfileVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人中心与饮食忌口画像接口控制器。
 */
@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
public class UserController {

    private final AuthService authService;
    private final DietaryProfileService dietaryProfileService;

    @GetMapping
    public BaseResponse<UserVO> getMe() {
        return BaseResponse.success(authService.getCurrentUser(UserContext.getUserId()));
    }

    @PutMapping
    public BaseResponse<UserVO> updateMe(@Valid @RequestBody UpdateUserRequest request) {
        return BaseResponse.success(authService.updateCurrentUser(UserContext.getUserId(), request));
    }

    @PutMapping("/password")
    public BaseResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(UserContext.getUserId(), request);
        return BaseResponse.success();
    }

    @GetMapping("/dietary-profile")
    public BaseResponse<DietaryProfileVO> getDietaryProfile() {
        return BaseResponse.success(dietaryProfileService.getOrCreateProfile(UserContext.getUserId()));
    }

    @PutMapping("/dietary-profile")
    public BaseResponse<DietaryProfileVO> updateDietaryProfile(@Valid @RequestBody UpdateDietaryProfileRequest request) {
        return BaseResponse.success(dietaryProfileService.updateProfile(UserContext.getUserId(), request));
    }
}

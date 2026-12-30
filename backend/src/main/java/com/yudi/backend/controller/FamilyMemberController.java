package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.space.SaveFamilyMemberRequest;
import com.yudi.backend.service.FamilyMemberService;
import com.yudi.backend.vo.space.FamilyMemberProfileVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 无账号家庭共同用餐成员档案接口控制器。
 */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/family-members")
@RequiredArgsConstructor
public class FamilyMemberController {

    private final FamilyMemberService familyMemberService;

    @GetMapping
    public BaseResponse<List<FamilyMemberProfileVO>> listProfiles(@PathVariable Long spaceId) {
        return BaseResponse.success(familyMemberService.listProfiles(spaceId, UserContext.getUserId()));
    }

    @PostMapping
    public BaseResponse<FamilyMemberProfileVO> createProfile(
            @PathVariable Long spaceId,
            @Valid @RequestBody SaveFamilyMemberRequest request) {
        return BaseResponse.success(familyMemberService.createProfile(spaceId, UserContext.getUserId(), request));
    }

    @PutMapping("/{memberId}")
    public BaseResponse<FamilyMemberProfileVO> updateProfile(
            @PathVariable Long spaceId,
            @PathVariable Long memberId,
            @Valid @RequestBody SaveFamilyMemberRequest request) {
        return BaseResponse.success(
                familyMemberService.updateProfile(spaceId, memberId, UserContext.getUserId(), request));
    }

    @DeleteMapping("/{memberId}")
    public BaseResponse<Void> deleteProfile(
            @PathVariable Long spaceId,
            @PathVariable Long memberId) {
        familyMemberService.deleteProfile(spaceId, memberId, UserContext.getUserId());
        return BaseResponse.success();
    }
}

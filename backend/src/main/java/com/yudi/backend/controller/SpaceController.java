package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.space.CreateSpaceRequest;
import com.yudi.backend.dto.space.JoinSpaceRequest;
import com.yudi.backend.dto.space.TransferOwnerRequest;
import com.yudi.backend.dto.space.UpdateSpaceRequest;
import com.yudi.backend.service.SpaceService;
import com.yudi.backend.vo.space.InviteCodeVO;
import com.yudi.backend.vo.space.SpaceMemberVO;
import com.yudi.backend.vo.space.SpaceVO;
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
 * 家庭/宿舍冰箱空间协同接口控制器。
 */
@RestController
@RequestMapping("/api/v1/spaces")
@RequiredArgsConstructor
public class SpaceController {

    private final SpaceService spaceService;

    @PostMapping
    public BaseResponse<SpaceVO> createSpace(@Valid @RequestBody CreateSpaceRequest request) {
        return BaseResponse.success(spaceService.createSpace(UserContext.getUserId(), request));
    }

    @GetMapping
    public BaseResponse<List<SpaceVO>> listMySpaces() {
        return BaseResponse.success(spaceService.listMySpaces(UserContext.getUserId()));
    }

    @GetMapping("/{spaceId}")
    public BaseResponse<SpaceVO> getSpaceDetail(@PathVariable Long spaceId) {
        return BaseResponse.success(spaceService.getSpaceDetail(spaceId, UserContext.getUserId()));
    }

    @PutMapping("/{spaceId}")
    public BaseResponse<SpaceVO> updateSpace(
            @PathVariable Long spaceId,
            @Valid @RequestBody UpdateSpaceRequest request) {
        return BaseResponse.success(spaceService.updateSpace(spaceId, UserContext.getUserId(), request));
    }

    @DeleteMapping("/{spaceId}")
    public BaseResponse<Void> dissolveSpace(@PathVariable Long spaceId) {
        spaceService.dissolveSpace(spaceId, UserContext.getUserId());
        return BaseResponse.success();
    }

    @PostMapping("/{spaceId}/invite-code")
    public BaseResponse<InviteCodeVO> refreshInviteCode(@PathVariable Long spaceId) {
        return BaseResponse.success(spaceService.refreshInviteCode(spaceId, UserContext.getUserId()));
    }

    @PostMapping("/join")
    public BaseResponse<SpaceVO> joinSpace(@Valid @RequestBody JoinSpaceRequest request) {
        return BaseResponse.success(spaceService.joinSpace(UserContext.getUserId(), request));
    }

    @GetMapping("/{spaceId}/members")
    public BaseResponse<List<SpaceMemberVO>> listMembers(@PathVariable Long spaceId) {
        return BaseResponse.success(spaceService.listMembers(spaceId, UserContext.getUserId()));
    }

    @PostMapping("/{spaceId}/transfer-owner")
    public BaseResponse<Void> transferOwner(
            @PathVariable Long spaceId,
            @Valid @RequestBody TransferOwnerRequest request) {
        spaceService.transferOwner(spaceId, UserContext.getUserId(), request);
        return BaseResponse.success();
    }

    @DeleteMapping("/{spaceId}/members/{userId}")
    public BaseResponse<Void> removeOrLeaveMember(
            @PathVariable Long spaceId,
            @PathVariable Long userId) {
        spaceService.removeOrLeaveMember(spaceId, UserContext.getUserId(), userId);
        return BaseResponse.success();
    }
}

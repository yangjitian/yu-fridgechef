package com.yudi.backend.service;

import com.yudi.backend.dto.space.CreateSpaceRequest;
import com.yudi.backend.dto.space.JoinSpaceRequest;
import com.yudi.backend.dto.space.TransferOwnerRequest;
import com.yudi.backend.dto.space.UpdateSpaceRequest;
import com.yudi.backend.vo.space.InviteCodeVO;
import com.yudi.backend.vo.space.SpaceMemberVO;
import com.yudi.backend.vo.space.SpaceVO;

import java.util.List;

/**
 * 家庭/宿舍冰箱空间与成员协同服务。
 */
public interface SpaceService {

    SpaceVO createSpace(Long userId, CreateSpaceRequest request);

    List<SpaceVO> listMySpaces(Long userId);

    SpaceVO getSpaceDetail(Long spaceId, Long userId);

    SpaceVO updateSpace(Long spaceId, Long userId, UpdateSpaceRequest request);

    void dissolveSpace(Long spaceId, Long userId);

    InviteCodeVO refreshInviteCode(Long spaceId, Long userId);

    SpaceVO joinSpace(Long userId, JoinSpaceRequest request);

    List<SpaceMemberVO> listMembers(Long spaceId, Long userId);

    void transferOwner(Long spaceId, Long userId, TransferOwnerRequest request);

    void removeOrLeaveMember(Long spaceId, Long operatorUserId, Long targetUserId);
}

package com.yudi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.SpaceMember;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.FridgeSpaceMapper;
import com.yudi.backend.mapper.SpaceMemberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 公共空间权限校验组件（供空间协同及后续库存、预警、配餐、采购、统计模块复用）。
 */
@Service
@RequiredArgsConstructor
public class SpacePermissionService {

    private static final int SPACE_STATUS_ACTIVE = 1;
    private static final String ROLE_OWNER = "OWNER";

    private final FridgeSpaceMapper fridgeSpaceMapper;
    private final SpaceMemberMapper spaceMemberMapper;

    /**
     * 校验空间存在且正常，且当前用户为该空间成员。
     */
    public FridgeSpace requireMember(Long spaceId, Long userId) {
        FridgeSpace space = requireActiveSpace(spaceId);
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);

        SpaceMember member = findMember(spaceId, userId);
        ThrowUtils.throwIf(member == null, ErrorCode.SPACE_NO_PERMISSION);
        return space;
    }

    /**
     * 校验空间存在且正常，且当前用户为该空间的空间主（{@code OWNER}）。
     */
    public FridgeSpace requireOwner(Long spaceId, Long userId) {
        FridgeSpace space = requireActiveSpace(spaceId);
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);

        SpaceMember member = findMember(spaceId, userId);
        boolean isOwner = member != null
                && ROLE_OWNER.equals(member.getMemberRole())
                && userId.equals(space.getOwnerId());
        ThrowUtils.throwIf(!isOwner, ErrorCode.SPACE_NO_PERMISSION, "仅空间主可执行该操作");
        return space;
    }

    public SpaceMember findMember(Long spaceId, Long userId) {
        return spaceMemberMapper.selectOne(
                new LambdaQueryWrapper<SpaceMember>()
                        .eq(SpaceMember::getSpaceId, spaceId)
                        .eq(SpaceMember::getUserId, userId)
                        .last("LIMIT 1")
        );
    }

    private FridgeSpace requireActiveSpace(Long spaceId) {
        ThrowUtils.throwIf(spaceId == null, ErrorCode.PARAMETER_NULL, "空间 ID 不能为空");
        FridgeSpace space = fridgeSpaceMapper.selectById(spaceId);
        ThrowUtils.throwIf(space == null || space.getStatus() == null || space.getStatus() != SPACE_STATUS_ACTIVE,
                ErrorCode.SPACE_NOT_FOUND);
        return space;
    }
}

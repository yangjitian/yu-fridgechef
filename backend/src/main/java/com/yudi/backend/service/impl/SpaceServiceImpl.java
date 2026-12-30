package com.yudi.backend.service.impl;

import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.space.CreateSpaceRequest;
import com.yudi.backend.dto.space.JoinSpaceRequest;
import com.yudi.backend.dto.space.TransferOwnerRequest;
import com.yudi.backend.dto.space.UpdateSpaceRequest;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.SpaceMember;
import com.yudi.backend.entity.SysUser;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.FridgeSpaceMapper;
import com.yudi.backend.mapper.SpaceMemberMapper;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.service.DietaryProfileService;
import com.yudi.backend.service.FamilyMemberService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.service.SpaceService;
import com.yudi.backend.vo.dietary.DietaryProfileVO;
import com.yudi.backend.vo.space.InviteCodeVO;
import com.yudi.backend.vo.space.SpaceMemberVO;
import com.yudi.backend.vo.space.SpaceVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 家庭/宿舍冰箱空间与成员协同服务实现。
 */
@Service
public class SpaceServiceImpl implements SpaceService {

    private static final ZoneId SHANGHAI_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Set<String> VALID_SPACE_TYPES = Set.of("FAMILY", "DORM");
    private static final List<String> DEFAULT_ZONES = List.of("FRIDGE", "FREEZER", "PANTRY");
    private static final String INVITE_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int INVITE_CODE_LENGTH = 6;
    private static final long INVITE_CODE_EXPIRE_DAYS = 7L;
    private static final String ROLE_OWNER = "OWNER";
    private static final String ROLE_MEMBER = "MEMBER";
    private static final int SPACE_STATUS_ACTIVE = 1;
    private static final int SPACE_STATUS_DISSOLVED = 0;

    private final FridgeSpaceMapper fridgeSpaceMapper;
    private final SpaceMemberMapper spaceMemberMapper;
    private final SysUserMapper sysUserMapper;
    private final SpacePermissionService spacePermissionService;
    private final DietaryProfileService dietaryProfileService;
    private final FamilyMemberService familyMemberService;

    public SpaceServiceImpl(
            FridgeSpaceMapper fridgeSpaceMapper,
            SpaceMemberMapper spaceMemberMapper,
            SysUserMapper sysUserMapper,
            SpacePermissionService spacePermissionService,
            DietaryProfileService dietaryProfileService) {
        this(fridgeSpaceMapper, spaceMemberMapper, sysUserMapper,
                spacePermissionService, dietaryProfileService, null);
    }

    @Autowired
    public SpaceServiceImpl(
            FridgeSpaceMapper fridgeSpaceMapper,
            SpaceMemberMapper spaceMemberMapper,
            SysUserMapper sysUserMapper,
            SpacePermissionService spacePermissionService,
            DietaryProfileService dietaryProfileService,
            FamilyMemberService familyMemberService) {
        this.fridgeSpaceMapper = fridgeSpaceMapper;
        this.spaceMemberMapper = spaceMemberMapper;
        this.sysUserMapper = sysUserMapper;
        this.spacePermissionService = spacePermissionService;
        this.dietaryProfileService = dietaryProfileService;
        this.familyMemberService = familyMemberService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SpaceVO createSpace(Long userId, CreateSpaceRequest request) {
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);

        String spaceType = normalizeSpaceType(request.spaceType());
        int noticeDays = request.noticeDays() == null ? 7 : request.noticeDays();
        int urgentDays = request.urgentDays() == null ? 3 : request.urgentDays();
        validateAlertThresholds(noticeDays, urgentDays);

        List<String> zones = (request.zones() == null || request.zones().isEmpty())
                ? new ArrayList<>(DEFAULT_ZONES)
                : normalizeZones(request.zones());

        OffsetDateTime now = OffsetDateTime.now(SHANGHAI_ZONE);
        FridgeSpace space = new FridgeSpace();
        space.setSpaceName(request.spaceName().trim());
        space.setSpaceType(spaceType);
        space.setOwnerId(userId);
        space.setInviteCode(generateUniqueInviteCode());
        space.setInviteCodeExpiresAt(now.plusDays(INVITE_CODE_EXPIRE_DAYS));
        space.setZonesJson(zones);
        space.setNoticeDays(noticeDays);
        space.setUrgentDays(urgentDays);
        space.setEmailAlertEnabled(Boolean.TRUE.equals(request.emailAlertEnabled()));
        space.setStatus(SPACE_STATUS_ACTIVE);

        int inserted = fridgeSpaceMapper.insert(space);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "创建空间失败");

        SpaceMember ownerMember = new SpaceMember();
        ownerMember.setSpaceId(space.getId());
        ownerMember.setUserId(userId);
        ownerMember.setMemberRole(ROLE_OWNER);
        ownerMember.setJoinedAt(now);
        int memberInserted = spaceMemberMapper.insert(ownerMember);
        ThrowUtils.throwIf(memberInserted <= 0, ErrorCode.OPERATION_FAILED, "初始化空间成员失败");

        if (familyMemberService != null) {
            familyMemberService.ensureMeProfile(space.getId(), userId);
        }

        return SpaceVO.from(fridgeSpaceMapper.selectById(space.getId()), ROLE_OWNER, 1L);
    }

    @Override
    public List<SpaceVO> listMySpaces(Long userId) {
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);
        List<SpaceMember> myMemberships = spaceMemberMapper.selectList(
                new LambdaQueryWrapper<SpaceMember>()
                        .eq(SpaceMember::getUserId, userId)
                        .orderByDesc(SpaceMember::getJoinedAt)
        );
        if (myMemberships.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> spaceIds = myMemberships.stream().map(SpaceMember::getSpaceId).distinct().toList();
        Map<Long, FridgeSpace> activeSpaces = fridgeSpaceMapper.selectList(
                        new LambdaQueryWrapper<FridgeSpace>()
                                .in(FridgeSpace::getId, spaceIds)
                                .eq(FridgeSpace::getStatus, SPACE_STATUS_ACTIVE)
                ).stream()
                .collect(Collectors.toMap(FridgeSpace::getId, s -> s));

        if (activeSpaces.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Long> memberCountMap = spaceMemberMapper.selectList(
                        new LambdaQueryWrapper<SpaceMember>().in(SpaceMember::getSpaceId, activeSpaces.keySet())
                ).stream()
                .collect(Collectors.groupingBy(SpaceMember::getSpaceId, Collectors.counting()));

        List<SpaceVO> result = new ArrayList<>();
        for (SpaceMember membership : myMemberships) {
            FridgeSpace space = activeSpaces.get(membership.getSpaceId());
            if (space != null) {
                result.add(SpaceVO.from(space, membership.getMemberRole(), memberCountMap.getOrDefault(space.getId(), 0L)));
            }
        }
        return result;
    }

    @Override
    public SpaceVO getSpaceDetail(Long spaceId, Long userId) {
        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);
        SpaceMember me = spacePermissionService.findMember(spaceId, userId);
        Long memberCount = countSpaceMembers(spaceId);
        return SpaceVO.from(space, me == null ? ROLE_MEMBER : me.getMemberRole(), memberCount);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SpaceVO updateSpace(Long spaceId, Long userId, UpdateSpaceRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);
        FridgeSpace existing = spacePermissionService.requireOwner(spaceId, userId);

        int effectiveNotice = request.noticeDays() != null ? request.noticeDays() : existing.getNoticeDays();
        int effectiveUrgent = request.urgentDays() != null ? request.urgentDays() : existing.getUrgentDays();
        validateAlertThresholds(effectiveNotice, effectiveUrgent);

        FridgeSpace toUpdate = new FridgeSpace();
        toUpdate.setId(spaceId);
        if (request.spaceName() != null) {
            ThrowUtils.throwIf(request.spaceName().isBlank(), ErrorCode.PARAMETER_INVALID, "空间名称不能为空白字符");
            toUpdate.setSpaceName(request.spaceName().trim());
        }
        if (request.spaceType() != null) {
            toUpdate.setSpaceType(normalizeSpaceType(request.spaceType()));
        }
        if (request.zones() != null) {
            toUpdate.setZonesJson(normalizeZones(request.zones()));
        }
        if (request.noticeDays() != null) {
            toUpdate.setNoticeDays(request.noticeDays());
        }
        if (request.urgentDays() != null) {
            toUpdate.setUrgentDays(request.urgentDays());
        }
        if (request.emailAlertEnabled() != null) {
            toUpdate.setEmailAlertEnabled(request.emailAlertEnabled());
        }

        int updated = fridgeSpaceMapper.updateById(toUpdate);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新空间配置失败");
        return SpaceVO.from(fridgeSpaceMapper.selectById(spaceId), ROLE_OWNER, countSpaceMembers(spaceId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void dissolveSpace(Long spaceId, Long userId) {
        spacePermissionService.requireOwner(spaceId, userId);
        dissolveSpaceInternal(spaceId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InviteCodeVO refreshInviteCode(Long spaceId, Long userId) {
        spacePermissionService.requireOwner(spaceId, userId);

        String newCode = generateUniqueInviteCode();
        OffsetDateTime expiresAt = OffsetDateTime.now(SHANGHAI_ZONE).plusDays(INVITE_CODE_EXPIRE_DAYS);

        FridgeSpace toUpdate = new FridgeSpace();
        toUpdate.setId(spaceId);
        toUpdate.setInviteCode(newCode);
        toUpdate.setInviteCodeExpiresAt(expiresAt);
        int updated = fridgeSpaceMapper.updateById(toUpdate);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "刷新邀请码失败");
        return new InviteCodeVO(newCode, expiresAt);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SpaceVO joinSpace(Long userId, JoinSpaceRequest request) {
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);
        ThrowUtils.throwIf(request == null || !StringUtils.hasText(request.inviteCode()), ErrorCode.PARAMETER_NULL);

        String code = request.inviteCode().trim().toUpperCase(Locale.ROOT);
        FridgeSpace space = fridgeSpaceMapper.selectOne(
                new LambdaQueryWrapper<FridgeSpace>()
                        .eq(FridgeSpace::getInviteCode, code)
                        .eq(FridgeSpace::getStatus, SPACE_STATUS_ACTIVE)
                        .last("LIMIT 1")
        );
        ThrowUtils.throwIf(space == null, ErrorCode.INVITE_CODE_INVALID);

        OffsetDateTime now = OffsetDateTime.now(SHANGHAI_ZONE);
        ThrowUtils.throwIf(space.getInviteCodeExpiresAt() != null && space.getInviteCodeExpiresAt().isBefore(now),
                ErrorCode.INVITE_CODE_EXPIRED);

        SpaceMember existing = spacePermissionService.findMember(space.getId(), userId);
        ThrowUtils.throwIf(existing != null, ErrorCode.ALREADY_SPACE_MEMBER);

        SpaceMember member = new SpaceMember();
        member.setSpaceId(space.getId());
        member.setUserId(userId);
        member.setMemberRole(ROLE_MEMBER);
        member.setJoinedAt(now);
        int inserted = spaceMemberMapper.insert(member);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "加入空间失败");

        return SpaceVO.from(space, ROLE_MEMBER, countSpaceMembers(space.getId()));
    }

    @Override
    public List<SpaceMemberVO> listMembers(Long spaceId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);

        List<SpaceMember> members = spaceMemberMapper.selectList(
                new LambdaQueryWrapper<SpaceMember>()
                        .eq(SpaceMember::getSpaceId, spaceId)
                        .orderByAsc(SpaceMember::getJoinedAt)
        );
        if (members.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> memberUserIds = members.stream().map(SpaceMember::getUserId).distinct().toList();
        Map<Long, SysUser> userMap = sysUserMapper.selectList(
                        new LambdaQueryWrapper<SysUser>().in(SysUser::getId, memberUserIds)
                ).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> u));
        Map<Long, DietaryProfileVO> profileMap = dietaryProfileService.getProfilesByUserIds(memberUserIds);

        List<SpaceMemberVO> result = new ArrayList<>(members.size());
        for (SpaceMember member : members) {
            SysUser user = userMap.get(member.getUserId());
            if (user == null) {
                continue;
            }
            result.add(new SpaceMemberVO(
                    user.getId(),
                    user.getUsername(),
                    user.getNickname(),
                    user.getAvatarUrl(),
                    member.getMemberRole(),
                    member.getJoinedAt(),
                    profileMap.get(user.getId())
            ));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transferOwner(Long spaceId, Long userId, TransferOwnerRequest request) {
        ThrowUtils.throwIf(request == null || request.targetUserId() == null, ErrorCode.PARAMETER_NULL);
        spacePermissionService.requireOwner(spaceId, userId);

        Long targetUserId = request.targetUserId();
        ThrowUtils.throwIf(userId.equals(targetUserId), ErrorCode.PARAMETER_INVALID, "无需将权限移交给自己");

        SpaceMember currentOwnerMember = spacePermissionService.findMember(spaceId, userId);
        SpaceMember targetMember = spacePermissionService.findMember(spaceId, targetUserId);
        ThrowUtils.throwIf(targetMember == null, ErrorCode.USER_NOT_FOUND, "目标用户不是当前空间成员");

        FridgeSpace spaceUpdate = new FridgeSpace();
        spaceUpdate.setId(spaceId);
        spaceUpdate.setOwnerId(targetUserId);
        ThrowUtils.throwIf(fridgeSpaceMapper.updateById(spaceUpdate) <= 0, ErrorCode.OPERATION_FAILED, "权限移交失败");

        SpaceMember demoteOwner = new SpaceMember();
        demoteOwner.setId(currentOwnerMember.getId());
        demoteOwner.setMemberRole(ROLE_MEMBER);
        ThrowUtils.throwIf(spaceMemberMapper.updateById(demoteOwner) <= 0, ErrorCode.OPERATION_FAILED, "权限移交失败");

        SpaceMember promoteTarget = new SpaceMember();
        promoteTarget.setId(targetMember.getId());
        promoteTarget.setMemberRole(ROLE_OWNER);
        ThrowUtils.throwIf(spaceMemberMapper.updateById(promoteTarget) <= 0, ErrorCode.OPERATION_FAILED, "权限移交失败");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeOrLeaveMember(Long spaceId, Long operatorUserId, Long targetUserId) {
        ThrowUtils.throwIf(targetUserId == null, ErrorCode.PARAMETER_NULL, "目标成员 ID 不能为空");
        FridgeSpace space = spacePermissionService.requireMember(spaceId, operatorUserId);

        SpaceMember targetMember = spacePermissionService.findMember(spaceId, targetUserId);
        ThrowUtils.throwIf(targetMember == null, ErrorCode.NOT_FOUND, "目标成员不在当前空间中");

        boolean isSelf = operatorUserId.equals(targetUserId);
        boolean isOwner = operatorUserId.equals(space.getOwnerId());
        ThrowUtils.throwIf(!isSelf && !isOwner, ErrorCode.SPACE_NO_PERMISSION, "仅空间主可移出其他成员");

        if (ROLE_OWNER.equals(targetMember.getMemberRole())) {
            Long totalMembers = countSpaceMembers(spaceId);
            ThrowUtils.throwIf(totalMembers != null && totalMembers > 1, ErrorCode.SPACE_OWNER_CANNOT_LEAVE);
            // 空间内仅剩空间主一人主动退出时，同步关闭该空空间，避免产生无主孤儿空间
            dissolveSpaceInternal(spaceId);
            return;
        }

        int deleted = spaceMemberMapper.deleteById(targetMember.getId());
        ThrowUtils.throwIf(deleted <= 0, ErrorCode.OPERATION_FAILED, "移出成员失败");
    }

    private void dissolveSpaceInternal(Long spaceId) {
        FridgeSpace toUpdate = new FridgeSpace();
        toUpdate.setId(spaceId);
        toUpdate.setStatus(SPACE_STATUS_DISSOLVED);
        int updated = fridgeSpaceMapper.updateById(toUpdate);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "解散空间失败");

        spaceMemberMapper.delete(new LambdaQueryWrapper<SpaceMember>().eq(SpaceMember::getSpaceId, spaceId));
    }

    private Long countSpaceMembers(Long spaceId) {
        Long count = spaceMemberMapper.selectCount(
                new LambdaQueryWrapper<SpaceMember>().eq(SpaceMember::getSpaceId, spaceId)
        );
        return count == null ? 0L : count;
    }

    private String generateUniqueInviteCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            String candidate = RandomUtil.randomString(INVITE_CODE_CHARS, INVITE_CODE_LENGTH);
            Long exists = fridgeSpaceMapper.selectCount(
                    new LambdaQueryWrapper<FridgeSpace>().eq(FridgeSpace::getInviteCode, candidate)
            );
            if (exists == null || exists == 0) {
                return candidate;
            }
        }
        return RandomUtil.randomString(INVITE_CODE_CHARS, INVITE_CODE_LENGTH);
    }

    private static String normalizeSpaceType(String rawType) {
        ThrowUtils.throwIf(!StringUtils.hasText(rawType), ErrorCode.PARAMETER_NULL, "空间类型不能为空");
        String normalized = rawType.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_SPACE_TYPES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "空间类型仅支持 FAMILY 或 DORM");
        return normalized;
    }

    private static List<String> normalizeZones(List<String> rawZones) {
        Set<String> dedup = new LinkedHashSet<>();
        for (String zone : rawZones) {
            if (StringUtils.hasText(zone)) {
                dedup.add(zone.trim().toUpperCase(Locale.ROOT));
            }
        }
        ThrowUtils.throwIf(dedup.isEmpty(), ErrorCode.PARAMETER_INVALID, "温区列表不能为空");
        return new ArrayList<>(dedup);
    }

    private static void validateAlertThresholds(int noticeDays, int urgentDays) {
        ThrowUtils.throwIf(urgentDays < 0 || urgentDays >= noticeDays,
                ErrorCode.PARAMETER_INVALID, "紧急临期天数须大于等于 0 且严格小于关注临期天数");
    }
}

package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.dietary.UpdateDietaryProfileRequest;
import com.yudi.backend.dto.space.SaveFamilyMemberRequest;
import com.yudi.backend.entity.FamilyMemberProfile;
import com.yudi.backend.entity.SysUser;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.FamilyMemberProfileMapper;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.service.DietaryProfileService;
import com.yudi.backend.service.FamilyMemberService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.vo.dietary.DietaryProfileVO;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;
import com.yudi.backend.vo.space.FamilyMemberProfileVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 无账号家庭共同用餐成员档案服务实现。
 */
@Service
@RequiredArgsConstructor
public class FamilyMemberServiceImpl implements FamilyMemberService {

    private static final String DEFAULT_HEALTH_GOAL = "BALANCED";
    private static final Map<String, Integer> DEFAULT_CALORIE_BY_GOAL = Map.of(
            "BALANCED", 2000,
            "FAT_LOSS", 1650,
            "MUSCLE_GAIN", 2400,
            "LOW_SUGAR", 1800,
            "LIGHT", 1850
    );

    private final FamilyMemberProfileMapper familyMemberProfileMapper;
    private final SysUserMapper sysUserMapper;
    private final SpacePermissionService spacePermissionService;
    private final DietaryProfileService dietaryProfileService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<FamilyMemberProfileVO> listProfiles(Long spaceId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);

        List<FamilyMemberProfile> existing = familyMemberProfileMapper.selectList(
                new LambdaQueryWrapper<FamilyMemberProfile>()
                        .eq(FamilyMemberProfile::getSpaceId, spaceId)
                        .orderByDesc(FamilyMemberProfile::getIsMe)
                        .orderByAsc(FamilyMemberProfile::getId)
        );
        if (existing.isEmpty()) {
            FamilyMemberProfileVO me = ensureMeProfile(spaceId, userId);
            return List.of(me);
        }
        return existing.stream().map(FamilyMemberProfileVO::from).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FamilyMemberProfileVO ensureMeProfile(Long spaceId, Long userId) {
        ThrowUtils.throwIf(spaceId == null || userId == null, ErrorCode.PARAMETER_NULL);
        FamilyMemberProfile existingMe = familyMemberProfileMapper.selectOne(
                new LambdaQueryWrapper<FamilyMemberProfile>()
                        .eq(FamilyMemberProfile::getSpaceId, spaceId)
                        .eq(FamilyMemberProfile::getIsMe, true)
                        .last("LIMIT 1")
        );
        if (existingMe != null) {
            return FamilyMemberProfileVO.from(existingMe);
        }

        SysUser user = sysUserMapper.selectById(userId);
        String nickname = "我";
        if (user != null && StringUtils.hasText(user.getNickname())) {
            nickname = truncateNickname(user.getNickname().trim());
        } else if (user != null && StringUtils.hasText(user.getUsername())) {
            nickname = truncateNickname(user.getUsername().trim());
        }

        DietaryProfileVO userProfile = dietaryProfileService.getOrCreateProfile(userId);
        String healthGoal = normalizeHealthGoal(userProfile != null ? userProfile.healthGoal() : DEFAULT_HEALTH_GOAL);
        int calorieTarget = resolveCalorieTarget(
                healthGoal, userProfile != null ? userProfile.dailyCalorieTarget() : null);

        FamilyMemberProfile me = new FamilyMemberProfile();
        me.setSpaceId(spaceId);
        me.setLinkedUserId(userId);
        me.setNickname(nickname);
        me.setIsMe(true);
        me.setAllergens(normalizeStringList(userProfile != null ? userProfile.allergens() : null));
        me.setDislikedIngredients(normalizeStringList(userProfile != null ? userProfile.dislikedIngredients() : null));
        me.setHealthGoal(healthGoal);
        me.setDailyCalorieTarget(calorieTarget);

        int inserted = familyMemberProfileMapper.insert(me);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "初始化本人家庭档案失败");
        FamilyMemberProfile saved = familyMemberProfileMapper.selectById(me.getId());
        return FamilyMemberProfileVO.from(saved == null ? me : saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FamilyMemberProfileVO createProfile(Long spaceId, Long userId, SaveFamilyMemberRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);

        String nickname = validateNickname(request.nickname());
        String healthGoal = normalizeHealthGoal(request.healthGoal());
        int calorieTarget = resolveCalorieTarget(healthGoal, request.dailyCalorieTarget());

        FamilyMemberProfile entity = new FamilyMemberProfile();
        entity.setSpaceId(spaceId);
        entity.setLinkedUserId(null);
        entity.setNickname(nickname);
        entity.setIsMe(false);
        entity.setAllergens(normalizeStringList(request.allergens()));
        entity.setDislikedIngredients(normalizeStringList(request.dislikedIngredients()));
        entity.setHealthGoal(healthGoal);
        entity.setDailyCalorieTarget(calorieTarget);

        int inserted = familyMemberProfileMapper.insert(entity);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "新增家庭成员档案失败");
        FamilyMemberProfile saved = familyMemberProfileMapper.selectById(entity.getId());
        return FamilyMemberProfileVO.from(saved == null ? entity : saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FamilyMemberProfileVO updateProfile(
            Long spaceId, Long memberId, Long userId, SaveFamilyMemberRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(request == null || memberId == null, ErrorCode.PARAMETER_NULL);

        FamilyMemberProfile existing = requireSpaceProfile(spaceId, memberId);
        String nickname = validateNickname(request.nickname());
        String healthGoal = normalizeHealthGoal(request.healthGoal());
        int calorieTarget = resolveCalorieTarget(healthGoal, request.dailyCalorieTarget());
        List<String> allergens = normalizeStringList(request.allergens());
        List<String> disliked = normalizeStringList(request.dislikedIngredients());

        existing.setNickname(nickname);
        existing.setAllergens(allergens);
        existing.setDislikedIngredients(disliked);
        existing.setHealthGoal(healthGoal);
        existing.setDailyCalorieTarget(calorieTarget);

        int updated = familyMemberProfileMapper.updateById(existing);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新家庭成员档案失败");

        // 本人档案同步回写个人饮食画像，保留宗教限制与口味偏好不丢失
        if (Boolean.TRUE.equals(existing.getIsMe()) && existing.getLinkedUserId() != null) {
            DietaryProfileVO current = dietaryProfileService.getOrCreateProfile(existing.getLinkedUserId());
            dietaryProfileService.updateProfile(existing.getLinkedUserId(), new UpdateDietaryProfileRequest(
                    allergens,
                    disliked,
                    current == null ? Collections.emptyList() : current.dietaryRestrictions(),
                    current == null ? Collections.emptyList() : current.tastePreferences(),
                    current == null ? Collections.emptyList() : current.avoidedCookingMethods(),
                    healthGoal,
                    calorieTarget
            ));
        }

        FamilyMemberProfile latest = familyMemberProfileMapper.selectById(memberId);
        return FamilyMemberProfileVO.from(latest == null ? existing : latest);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProfile(Long spaceId, Long memberId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(memberId == null, ErrorCode.PARAMETER_NULL, "成员档案 ID 不能为空");

        FamilyMemberProfile existing = requireSpaceProfile(spaceId, memberId);
        ThrowUtils.throwIf(Boolean.TRUE.equals(existing.getIsMe()),
                ErrorCode.OPERATION_FAILED, "本人档案不可删除，可直接编辑忌口与营养目标");

        int deleted = familyMemberProfileMapper.deleteById(memberId);
        ThrowUtils.throwIf(deleted <= 0, ErrorCode.OPERATION_FAILED, "删除家庭成员档案失败");
    }

    @Override
    public MergedDietaryConstraintsVO mergeConstraintsByProfileIds(Long spaceId, List<Long> memberProfileIds) {
        ThrowUtils.throwIf(spaceId == null || memberProfileIds == null, ErrorCode.PARAMETER_NULL);
        List<Long> distinctIds = memberProfileIds.stream().filter(Objects::nonNull).distinct().toList();
        ThrowUtils.throwIf(distinctIds.isEmpty(), ErrorCode.PARAMETER_INVALID, "参与用餐成员列表不能为空");

        List<FamilyMemberProfile> found = familyMemberProfileMapper.selectByIds(distinctIds);
        Map<Long, FamilyMemberProfile> byId = found.stream()
                .collect(Collectors.toMap(FamilyMemberProfile::getId, p -> p, (a, b) -> a));

        List<FamilyMemberProfile> ordered = new ArrayList<>(distinctIds.size());
        for (Long id : distinctIds) {
            FamilyMemberProfile profile = byId.get(id);
            ThrowUtils.throwIf(profile == null, ErrorCode.PARAMETER_INVALID, "部分家庭成员档案不存在");
            ThrowUtils.throwIf(!spaceId.equals(profile.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);
            ordered.add(profile);
        }

        Set<String> allergens = new LinkedHashSet<>();
        Set<String> disliked = new LinkedHashSet<>();
        Map<String, Long> goalDistribution = new LinkedHashMap<>();
        long calorieSum = 0L;
        int calorieCount = 0;

        for (FamilyMemberProfile profile : ordered) {
            addNormalized(allergens, profile.getAllergens());
            addNormalized(disliked, profile.getDislikedIngredients());
            String goal = normalizeHealthGoal(profile.getHealthGoal());
            goalDistribution.merge(goal, 1L, Long::sum);
            if (profile.getDailyCalorieTarget() != null) {
                calorieSum += profile.getDailyCalorieTarget();
                calorieCount++;
            }
        }

        Integer avgCalorie = calorieCount > 0
                ? Math.toIntExact(Math.round((double) calorieSum / calorieCount))
                : null;
        return new MergedDietaryConstraintsVO(
                List.copyOf(allergens),
                List.copyOf(disliked),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.unmodifiableMap(goalDistribution),
                avgCalorie
        );
    }

    private FamilyMemberProfile requireSpaceProfile(Long spaceId, Long memberId) {
        FamilyMemberProfile existing = familyMemberProfileMapper.selectById(memberId);
        ThrowUtils.throwIf(existing == null, ErrorCode.NOT_FOUND, "家庭成员档案不存在");
        ThrowUtils.throwIf(!spaceId.equals(existing.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);
        return existing;
    }

    private static String validateNickname(String rawNickname) {
        ThrowUtils.throwIf(!StringUtils.hasText(rawNickname), ErrorCode.PARAMETER_NULL, "成员称呼不能为空");
        String trimmed = rawNickname.trim();
        ThrowUtils.throwIf(trimmed.length() > 12,
                ErrorCode.PARAMETER_INVALID, "成员称呼长度不能超过 12 个字符");
        return trimmed;
    }

    private static String truncateNickname(String nickname) {
        return nickname.length() <= 12 ? nickname : nickname.substring(0, 12);
    }

    private static String normalizeHealthGoal(String rawGoal) {
        if (!StringUtils.hasText(rawGoal)) {
            return DEFAULT_HEALTH_GOAL;
        }
        String normalized = rawGoal.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!DEFAULT_CALORIE_BY_GOAL.containsKey(normalized),
                ErrorCode.PARAMETER_INVALID,
                "健康目标仅支持 BALANCED / FAT_LOSS / MUSCLE_GAIN / LOW_SUGAR / LIGHT");
        return normalized;
    }

    private static int resolveCalorieTarget(String healthGoal, Integer requested) {
        if (requested == null) {
            return DEFAULT_CALORIE_BY_GOAL.getOrDefault(healthGoal, 2000);
        }
        ThrowUtils.throwIf(requested < 500 || requested > 6000,
                ErrorCode.PARAMETER_INVALID, "每日目标热量需在 500~6000 kcal 之间");
        return requested;
    }

    private static List<String> normalizeStringList(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> dedup = new LinkedHashSet<>();
        for (String item : raw) {
            if (StringUtils.hasText(item)) {
                dedup.add(item.trim());
            }
        }
        return new ArrayList<>(dedup);
    }

    private static void addNormalized(Set<String> target, List<String> source) {
        if (source == null) {
            return;
        }
        for (String item : source) {
            if (StringUtils.hasText(item)) {
                target.add(item.trim());
            }
        }
    }
}

package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.dietary.UpdateDietaryProfileRequest;
import com.yudi.backend.entity.UserDietaryProfile;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.UserDietaryProfileMapper;
import com.yudi.backend.service.DietaryProfileService;
import com.yudi.backend.vo.dietary.DietaryProfileVO;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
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
 * 个人饮食偏好与忌口画像服务实现。
 */
@Service
@RequiredArgsConstructor
public class DietaryProfileServiceImpl implements DietaryProfileService {

    private static final String DEFAULT_HEALTH_GOAL = "BALANCED";
    private static final Set<String> VALID_HEALTH_GOALS = Set.of(
            "BALANCED", "FAT_LOSS", "MUSCLE_GAIN", "LOW_SUGAR", "LIGHT"
    );

    private final UserDietaryProfileMapper dietaryProfileMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DietaryProfileVO getOrCreateProfile(Long userId) {
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);
        UserDietaryProfile profile = findByUserId(userId);
        if (profile == null) {
            profile = createDefaultEntity(userId);
        }
        return DietaryProfileVO.from(profile);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void initDefaultProfile(Long userId) {
        ThrowUtils.throwIf(userId == null, ErrorCode.PARAMETER_NULL, "用户 ID 不能为空");
        if (findByUserId(userId) == null) {
            createDefaultEntity(userId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DietaryProfileVO updateProfile(Long userId, UpdateDietaryProfileRequest request) {
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);

        String healthGoal = normalizeHealthGoal(request.healthGoal());
        Integer calorieTarget = request.dailyCalorieTarget();
        ThrowUtils.throwIf(calorieTarget != null && (calorieTarget < 500 || calorieTarget > 6000),
                ErrorCode.PARAMETER_INVALID, "每日目标热量需在 500~6000 kcal 之间");

        UserDietaryProfile profile = findByUserId(userId);
        boolean isNew = (profile == null);
        if (isNew) {
            profile = new UserDietaryProfile();
            profile.setUserId(userId);
        }

        profile.setAllergens(normalizeStringList(request.allergens()));
        profile.setDislikedIngredients(normalizeStringList(request.dislikedIngredients()));
        profile.setDietaryRestrictions(normalizeStringList(request.dietaryRestrictions()));
        profile.setTastePreferences(normalizeStringList(request.tastePreferences()));
        profile.setAvoidedCookingMethods(normalizeStringList(request.avoidedCookingMethods()));
        profile.setHealthGoal(healthGoal);
        profile.setDailyCalorieTarget(calorieTarget);

        int affected = isNew ? dietaryProfileMapper.insert(profile) : dietaryProfileMapper.updateById(profile);
        ThrowUtils.throwIf(affected <= 0, ErrorCode.OPERATION_FAILED, "保存饮食画像失败");
        return DietaryProfileVO.from(dietaryProfileMapper.selectById(profile.getId()));
    }

    @Override
    public Map<Long, DietaryProfileVO> getProfilesByUserIds(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> distinctIds = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<UserDietaryProfile> profiles = dietaryProfileMapper.selectList(
                new LambdaQueryWrapper<UserDietaryProfile>().in(UserDietaryProfile::getUserId, distinctIds)
        );
        return profiles.stream()
                .collect(Collectors.toMap(UserDietaryProfile::getUserId, DietaryProfileVO::from, (a, b) -> a));
    }

    @Override
    public MergedDietaryConstraintsVO mergeConstraintsForUsers(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return emptyMergedConstraints();
        }
        List<Long> distinctIds = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            return emptyMergedConstraints();
        }

        List<UserDietaryProfile> profiles = dietaryProfileMapper.selectList(
                new LambdaQueryWrapper<UserDietaryProfile>().in(UserDietaryProfile::getUserId, distinctIds)
        );

        Set<String> allergens = new LinkedHashSet<>();
        Set<String> disliked = new LinkedHashSet<>();
        Set<String> restrictions = new LinkedHashSet<>();
        Set<String> tastes = new LinkedHashSet<>();
        Set<String> avoidedMethods = new LinkedHashSet<>();
        Map<String, Long> goalDistribution = new LinkedHashMap<>();
        long calorieSum = 0L;
        int calorieCount = 0;

        for (UserDietaryProfile profile : profiles) {
            addNormalized(allergens, profile.getAllergens());
            addNormalized(disliked, profile.getDislikedIngredients());
            addNormalized(restrictions, profile.getDietaryRestrictions());
            addNormalized(tastes, profile.getTastePreferences());
            addNormalized(avoidedMethods, profile.getAvoidedCookingMethods());

            String goal = StringUtils.hasText(profile.getHealthGoal()) ? profile.getHealthGoal() : DEFAULT_HEALTH_GOAL;
            goalDistribution.merge(goal, 1L, Long::sum);

            if (profile.getDailyCalorieTarget() != null) {
                calorieSum += profile.getDailyCalorieTarget();
                calorieCount++;
            }
        }

        Integer avgCalorie = calorieCount > 0 ? Math.toIntExact(Math.round((double) calorieSum / calorieCount)) : null;
        return new MergedDietaryConstraintsVO(
                List.copyOf(allergens),
                List.copyOf(disliked),
                List.copyOf(restrictions),
                List.copyOf(tastes),
                List.copyOf(avoidedMethods),
                Collections.unmodifiableMap(goalDistribution),
                avgCalorie
        );
    }

    private UserDietaryProfile findByUserId(Long userId) {
        return dietaryProfileMapper.selectOne(
                new LambdaQueryWrapper<UserDietaryProfile>()
                        .eq(UserDietaryProfile::getUserId, userId)
                        .last("LIMIT 1")
        );
    }

    private UserDietaryProfile createDefaultEntity(Long userId) {
        UserDietaryProfile profile = new UserDietaryProfile();
        profile.setUserId(userId);
        profile.setAllergens(new ArrayList<>());
        profile.setDislikedIngredients(new ArrayList<>());
        profile.setDietaryRestrictions(new ArrayList<>());
        profile.setTastePreferences(new ArrayList<>());
        profile.setAvoidedCookingMethods(new ArrayList<>());
        profile.setHealthGoal(DEFAULT_HEALTH_GOAL);
        int inserted = dietaryProfileMapper.insert(profile);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "初始化饮食画像失败");
        return profile;
    }

    private static String normalizeHealthGoal(String rawGoal) {
        if (!StringUtils.hasText(rawGoal)) {
            return DEFAULT_HEALTH_GOAL;
        }
        String normalized = rawGoal.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_HEALTH_GOALS.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "健康目标仅支持 BALANCED / FAT_LOSS / MUSCLE_GAIN / LOW_SUGAR / LIGHT");
        return normalized;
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

    private static MergedDietaryConstraintsVO emptyMergedConstraints() {
        return new MergedDietaryConstraintsVO(
                List.of(), List.of(), List.of(), List.of(), List.of(), Map.of(), null
        );
    }
}

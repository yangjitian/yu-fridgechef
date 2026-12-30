package com.yudi.backend.vo.space;

import com.yudi.backend.entity.FamilyMemberProfile;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;

/**
 * 无账号家庭共同用餐成员档案视图。
 */
public record FamilyMemberProfileVO(
        Long id,
        Long spaceId,
        Long linkedUserId,
        String nickname,
        Boolean isMe,
        List<String> allergens,
        List<String> dislikedIngredients,
        String healthGoal,
        Integer dailyCalorieTarget,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {

    public static FamilyMemberProfileVO from(FamilyMemberProfile entity) {
        if (entity == null) {
            return null;
        }
        return new FamilyMemberProfileVO(
                entity.getId(),
                entity.getSpaceId(),
                entity.getLinkedUserId(),
                entity.getNickname(),
                Boolean.TRUE.equals(entity.getIsMe()),
                safeList(entity.getAllergens()),
                safeList(entity.getDislikedIngredients()),
                entity.getHealthGoal(),
                entity.getDailyCalorieTarget(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private static List<String> safeList(List<String> list) {
        return list == null ? Collections.emptyList() : list;
    }
}

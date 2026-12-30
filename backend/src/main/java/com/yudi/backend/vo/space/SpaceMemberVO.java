package com.yudi.backend.vo.space;

import com.yudi.backend.vo.dietary.DietaryProfileVO;

import java.time.OffsetDateTime;

/**
 * 空间成员及饮食画像摘要视图。
 */
public record SpaceMemberVO(
        Long userId,
        String username,
        String nickname,
        String avatarUrl,
        String memberRole,
        OffsetDateTime joinedAt,
        DietaryProfileVO dietaryProfile
) {
}

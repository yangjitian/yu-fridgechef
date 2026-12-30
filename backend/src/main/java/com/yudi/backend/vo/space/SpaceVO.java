package com.yudi.backend.vo.space;

import com.yudi.backend.entity.FridgeSpace;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;

/**
 * 冰箱空间视图。
 */
public record SpaceVO(
        Long id,
        String spaceName,
        String spaceType,
        Long ownerId,
        String inviteCode,
        OffsetDateTime inviteCodeExpiresAt,
        List<String> zones,
        Integer noticeDays,
        Integer urgentDays,
        Boolean emailAlertEnabled,
        String myRole,
        Long memberCount,
        OffsetDateTime createdAt
) {

    public static SpaceVO from(FridgeSpace space, String myRole, Long memberCount) {
        return new SpaceVO(
                space.getId(),
                space.getSpaceName(),
                space.getSpaceType(),
                space.getOwnerId(),
                space.getInviteCode(),
                space.getInviteCodeExpiresAt(),
                space.getZonesJson() == null ? Collections.emptyList() : space.getZonesJson(),
                space.getNoticeDays(),
                space.getUrgentDays(),
                space.getEmailAlertEnabled(),
                myRole,
                memberCount == null ? 0L : memberCount,
                space.getCreatedAt()
        );
    }
}

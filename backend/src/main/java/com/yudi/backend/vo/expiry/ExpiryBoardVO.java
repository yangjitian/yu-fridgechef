package com.yudi.backend.vo.expiry;

import java.util.List;

/**
 * 保质期倒计时看板总览视图。
 */
public record ExpiryBoardVO(
        int totalInStock,
        int expiredCount,
        int urgentCount,
        int noticeCount,
        int freshCount,
        long unreadAlertCount,
        Integer urgentDays,
        Integer noticeDays,
        Boolean emailAlertEnabled,
        List<ExpiryBoardItemVO> expiredItems,
        List<ExpiryBoardItemVO> urgentItems,
        List<ExpiryBoardItemVO> noticeItems,
        List<ExpiryBoardItemVO> freshItems
) {
}

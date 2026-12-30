package com.yudi.backend.service;

import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.expiry.HandleExpiryAlertRequest;
import com.yudi.backend.vo.expiry.ExpiryAlertVO;
import com.yudi.backend.vo.expiry.ExpiryBoardVO;
import com.yudi.backend.vo.expiry.ExpiryScanResultVO;

import java.time.LocalDate;

/**
 * 保质期倒计时看板与多级临期预警服务。
 */
public interface ExpiryAlertService {

    ExpiryBoardVO getExpiryBoard(Long spaceId, Long userId, String storageZone);

    ExpiryScanResultVO scanSpace(Long spaceId, LocalDate alertDate);

    ExpiryScanResultVO scanSpaceManual(Long spaceId, Long userId);

    void scanAllActiveSpaces();

    PageResult<ExpiryAlertVO> pageAlerts(
            Long spaceId, Long userId, String alertLevel, Boolean isRead,
            String handledAction, LocalDate alertDate, long current, long size);

    ExpiryAlertVO markRead(Long spaceId, Long alertId, Long userId);

    void markAllRead(Long spaceId, Long userId);

    ExpiryAlertVO handleAlert(Long spaceId, Long alertId, Long userId, HandleExpiryAlertRequest request);
}

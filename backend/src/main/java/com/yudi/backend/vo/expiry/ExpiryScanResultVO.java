package com.yudi.backend.vo.expiry;

import java.time.LocalDate;

/**
 * 临期扫描结果摘要视图。
 */
public record ExpiryScanResultVO(
        Long spaceId,
        LocalDate alertDate,
        int scannedItemCount,
        int newAlertCount,
        int expiredCount,
        int urgentCount,
        int noticeCount,
        boolean emailTriggered
) {
}

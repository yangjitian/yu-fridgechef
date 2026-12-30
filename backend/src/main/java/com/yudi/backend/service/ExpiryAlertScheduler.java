package com.yudi.backend.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日临期分级预警定时扫描任务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExpiryAlertScheduler {

    private final ExpiryAlertService expiryAlertService;

    @Scheduled(cron = "${app.expiry.scan-cron:0 0 8 * * ?}")
    public void runDailyExpiryScan() {
        log.info("开始执行每日空间保质期临期扫描任务");
        expiryAlertService.scanAllActiveSpaces();
        log.info("每日空间保质期临期扫描任务执行完成");
    }
}

package com.yudi.backend.util;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * 食材保质期剩余天数与四级新鲜度判定工具（统一基于东八区 {@code Asia/Shanghai} 当前日期）。
 */
public final class ExpiryStatusUtil {

    public static final ZoneId SHANGHAI_ZONE = ZoneId.of("Asia/Shanghai");

    public static final String STATUS_EXPIRED = "EXPIRED";
    public static final String STATUS_URGENT = "URGENT";
    public static final String STATUS_NOTICE = "NOTICE";
    public static final String STATUS_FRESH = "FRESH";

    private static final int DEFAULT_URGENT_DAYS = 3;
    private static final int DEFAULT_NOTICE_DAYS = 7;

    private ExpiryStatusUtil() {
    }

    public static LocalDate today() {
        return LocalDate.now(SHANGHAI_ZONE);
    }

    public static long calculateDaysRemaining(LocalDate expiryDate) {
        return calculateDaysRemaining(expiryDate, today());
    }

    public static long calculateDaysRemaining(LocalDate expiryDate, LocalDate baseDate) {
        if (expiryDate == null) {
            throw new IllegalArgumentException("过期日期不能为空");
        }
        LocalDate effectiveBase = baseDate == null ? today() : baseDate;
        return ChronoUnit.DAYS.between(effectiveBase, expiryDate);
    }

    public static String resolveStatus(LocalDate expiryDate, Integer urgentDays, Integer noticeDays) {
        return resolveStatus(expiryDate, today(), urgentDays, noticeDays);
    }

    public static String resolveStatus(
            LocalDate expiryDate, LocalDate baseDate, Integer urgentDays, Integer noticeDays) {
        long daysRemaining = calculateDaysRemaining(expiryDate, baseDate);
        int urgentThreshold = urgentDays == null ? DEFAULT_URGENT_DAYS : urgentDays;
        int noticeThreshold = noticeDays == null ? DEFAULT_NOTICE_DAYS : noticeDays;

        if (daysRemaining < 0) {
            return STATUS_EXPIRED;
        }
        if (daysRemaining <= urgentThreshold) {
            return STATUS_URGENT;
        }
        if (daysRemaining <= noticeThreshold) {
            return STATUS_NOTICE;
        }
        return STATUS_FRESH;
    }

    /**
     * 计算保质期已消耗进度百分比（0~100，已过期固定返回 100）。
     */
    public static int calculateShelfLifeProgress(
            LocalDate purchaseDate, LocalDate expiryDate, LocalDate baseDate) {
        if (expiryDate == null) {
            return 0;
        }
        LocalDate effectiveBase = baseDate == null ? today() : baseDate;
        if (!effectiveBase.isBefore(expiryDate)) {
            return 100;
        }
        if (purchaseDate == null || !expiryDate.isAfter(purchaseDate)) {
            return 0;
        }
        long totalDays = ChronoUnit.DAYS.between(purchaseDate, expiryDate);
        long elapsedDays = ChronoUnit.DAYS.between(purchaseDate, effectiveBase);
        if (elapsedDays <= 0) {
            return 0;
        }
        int progress = (int) Math.round((elapsedDays * 100.0) / totalDays);
        return Math.min(100, Math.max(0, progress));
    }
}

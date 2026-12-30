package com.yudi.backend.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExpiryStatusUtilTest {

    @Test
    void resolveStatusShouldRespectBoundaryDays() {
        LocalDate base = LocalDate.of(2026, 12, 29);

        assertEquals(-1L, ExpiryStatusUtil.calculateDaysRemaining(base.minusDays(1), base));
        assertEquals(ExpiryStatusUtil.STATUS_EXPIRED,
                ExpiryStatusUtil.resolveStatus(base.minusDays(1), base, 3, 7));

        assertEquals(ExpiryStatusUtil.STATUS_URGENT,
                ExpiryStatusUtil.resolveStatus(base, base, 3, 7));
        assertEquals(ExpiryStatusUtil.STATUS_URGENT,
                ExpiryStatusUtil.resolveStatus(base.plusDays(3), base, 3, 7));

        assertEquals(ExpiryStatusUtil.STATUS_NOTICE,
                ExpiryStatusUtil.resolveStatus(base.plusDays(4), base, 3, 7));
        assertEquals(ExpiryStatusUtil.STATUS_NOTICE,
                ExpiryStatusUtil.resolveStatus(base.plusDays(7), base, 3, 7));

        assertEquals(ExpiryStatusUtil.STATUS_FRESH,
                ExpiryStatusUtil.resolveStatus(base.plusDays(8), base, 3, 7));

        assertEquals(100, ExpiryStatusUtil.calculateShelfLifeProgress(base.minusDays(5), base.minusDays(1), base));
        assertEquals(100, ExpiryStatusUtil.calculateShelfLifeProgress(base.minusDays(5), base, base));
        assertEquals(50, ExpiryStatusUtil.calculateShelfLifeProgress(base.minusDays(2), base.plusDays(2), base));
        assertEquals(0, ExpiryStatusUtil.calculateShelfLifeProgress(base, base.plusDays(5), base));
    }
}

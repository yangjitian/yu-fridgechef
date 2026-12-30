package com.yudi.backend.exception;

import com.yudi.backend.common.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ThrowUtilsTest {

    @Test
    void shouldNotThrowWhenConditionIsFalse() {
        assertDoesNotThrow(() -> ThrowUtils.throwIf(false, ErrorCode.PARAMETER_ERROR));
        assertDoesNotThrow(() -> ThrowUtils.throwIf(false, ErrorCode.PARAMETER_ERROR, "自定义提示"));
        assertDoesNotThrow(() -> ThrowUtils.throwIf(false, new IllegalStateException("illegal")));
    }

    @Test
    void shouldThrowBusinessExceptionWithDefaultMessage() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> ThrowUtils.throwIf(true, ErrorCode.INVENTORY_INSUFFICIENT));

        assertEquals(ErrorCode.INVENTORY_INSUFFICIENT.getCode(), ex.getCode());
        assertEquals(ErrorCode.INVENTORY_INSUFFICIENT.getMessage(), ex.getMessage());
    }

    @Test
    void shouldThrowBusinessExceptionWithCustomMessage() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> ThrowUtils.throwIf(true, ErrorCode.SPACE_NO_PERMISSION, "仅空间主可解散空间"));

        assertEquals(403, ex.getCode());
        assertEquals("仅空间主可解散空间", ex.getMessage());
    }

    @Test
    void shouldThrowGivenRuntimeException() {
        IllegalStateException raw = new IllegalStateException("未处理的枚举状态");
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> ThrowUtils.throwIf(true, raw));

        assertSame(raw, thrown);
    }
}

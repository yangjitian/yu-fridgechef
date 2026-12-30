package com.yudi.backend.exception;

import com.yudi.backend.common.ErrorCode;

/**
 * 把"条件判断"翻译成"抛出异常"的唯一入口。
 *
 * <p>仅保留 3 个 {@code throwIf} 重载，语义固定为"条件为真则抛"。
 */
public final class ThrowUtils {

    private ThrowUtils() {
    }

    /**
     * 原语：接收任意运行时异常（如 {@link IllegalStateException}）。
     */
    public static void throwIf(boolean condition, RuntimeException runtimeException) {
        if (condition) {
            throw runtimeException;
        }
    }

    /**
     * 条件成立时抛出业务异常，message 取枚举默认文案。
     */
    public static void throwIf(boolean condition, ErrorCode errorCode) {
        if (condition) {
            throw new BusinessException(errorCode);
        }
    }

    /**
     * 条件成立时抛出业务异常，并使用场景化 message 覆盖枚举默认文案。
     */
    public static void throwIf(boolean condition, ErrorCode errorCode, String message) {
        if (condition) {
            throw new BusinessException(errorCode, message);
        }
    }
}

package com.yudi.backend.exception;

import com.yudi.backend.common.ErrorCode;

/**
 * 唯一的业务异常类型。
 *
 * <p>全项目不允许按业务模块派生子类：所有业务失败的差异只体现在 {@link ErrorCode} 上。
 * 常规场景请通过 {@link ThrowUtils#throwIf} 抛出。
 */
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Integer code;

    /**
     * 使用枚举自带的默认文案。
     */
    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    /**
     * 同一码值在不同场景需要不同措辞时使用。
     */
    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }

    /**
     * 翻译外部异常时使用：对外 message 保持脱敏，同时保留原始异常链供排查。
     */
    public BusinessException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.code = errorCode.getCode();
    }

    public Integer getCode() {
        return code;
    }
}

package com.yudi.backend.exception;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * 全局异常处理器：异常 → {@link BaseResponse} 的唯一转换点。
 *
 * <p>业务异常记 WARN 且不打堆栈（被翻译的外部异常除外）；未预期异常记 ERROR 并打堆栈，
 * 对外统一返回通用提示，禁止回显 {@code e.getMessage()} 或堆栈信息。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常：对外返回码值与脱敏文案。
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<BaseResponse<Void>> handleBusinessException(BusinessException e) {
        if (e.getCause() == null) {
            log.warn("业务异常：code={}, message={}", e.getCode(), e.getMessage());
        } else {
            // 仅在保留原始 cause 时输出堆栈，便于定位外部依赖或 IO 异常
            log.warn("业务异常：code={}, message={}", e.getCode(), e.getMessage(), e.getCause());
        }
        return build(resolveHttpStatus(e.getCode()), e.getCode(), e.getMessage());
    }

    /**
     * 请求体 {@code @Valid} 校验失败。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<BaseResponse<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        String message = firstFieldErrorMessage(e.getBindingResult());
        log.warn("请求参数校验失败：{}", message);
        return build(HttpStatus.BAD_REQUEST, ErrorCode.PARAMETER_INVALID.getCode(), message);
    }

    /**
     * 表单 / 查询参数绑定校验失败。
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<BaseResponse<Void>> handleBindException(BindException e) {
        String message = firstFieldErrorMessage(e.getBindingResult());
        log.warn("请求参数绑定失败：{}", message);
        return build(HttpStatus.BAD_REQUEST, ErrorCode.PARAMETER_INVALID.getCode(), message);
    }

    /**
     * 请求体不是合法 JSON，或字段类型无法反序列化。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<BaseResponse<Void>> handleHttpMessageNotReadable(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败：{}", e.getMessage());
        return build(HttpStatus.BAD_REQUEST, ErrorCode.PARAMETER_INVALID.getCode(), "请求体格式错误，请检查 JSON 格式");
    }

    /**
     * 缺少必要的请求参数。
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<BaseResponse<Void>> handleMissingServletRequestParameter(
            MissingServletRequestParameterException e) {
        log.warn("缺少请求参数：{}", e.getParameterName());
        return build(HttpStatus.BAD_REQUEST, ErrorCode.PARAMETER_NULL.getCode(),
                "缺少必要参数：" + e.getParameterName());
    }

    /**
     * 路径参数 / 查询参数类型不匹配。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<BaseResponse<Void>> handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.warn("请求参数类型不匹配：name={}, value={}", e.getName(), e.getValue());
        return build(HttpStatus.BAD_REQUEST, ErrorCode.PARAMETER_INVALID.getCode(),
                "参数格式不正确：" + e.getName());
    }

    /**
     * 缺少文件上传字段。
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<BaseResponse<Void>> handleMissingServletRequestPart(MissingServletRequestPartException e) {
        log.warn("缺少上传文件参数：{}", e.getRequestPartName());
        return build(HttpStatus.BAD_REQUEST, ErrorCode.PARAMETER_NULL.getCode(),
                "请上传所需文件：" + e.getRequestPartName());
    }

    /**
     * 上传文件大小超出限制。
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<BaseResponse<Void>> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException e) {
        log.warn("上传文件大小超出限制：{}", e.getMessage());
        return build(HttpStatus.BAD_REQUEST, ErrorCode.PARAMETER_INVALID.getCode(), "上传文件大小不能超过 10MB");
    }

    /**
     * 未预期的运行时异常（含 NPE、状态非法等代码缺陷）。
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<BaseResponse<Void>> handleRuntimeException(RuntimeException e) {
        log.error("未预期的运行时异常：{}", e.getMessage(), e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.SYSTEM_ERROR.getCode(),
                ErrorCode.SYSTEM_ERROR.getMessage());
    }

    /**
     * 兜底：保证任何未被覆盖的异常也返回统一结构。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<BaseResponse<Void>> handleException(Exception e) {
        log.error("未预期的系统异常：{}", e.getMessage(), e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.SYSTEM_ERROR.getCode(),
                ErrorCode.SYSTEM_ERROR.getMessage());
    }

    private static String firstFieldErrorMessage(BindingResult bindingResult) {
        FieldError fieldError = bindingResult.getFieldError();
        if (fieldError == null || fieldError.getDefaultMessage() == null
                || fieldError.getDefaultMessage().isBlank()) {
            return ErrorCode.PARAMETER_INVALID.getMessage();
        }
        return fieldError.getDefaultMessage();
    }

    private static ResponseEntity<BaseResponse<Void>> build(HttpStatus status, Integer code, String message) {
        return ResponseEntity.status(status).body(BaseResponse.error(code, message));
    }

    private static HttpStatus resolveHttpStatus(Integer code) {
        if (code == null) {
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }
        return switch (code) {
            case 400 -> HttpStatus.BAD_REQUEST;
            case 401 -> HttpStatus.UNAUTHORIZED;
            case 403 -> HttpStatus.FORBIDDEN;
            case 404 -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}

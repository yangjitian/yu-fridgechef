package com.yudi.backend.dto.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * AI 智能解析入库请求（小票文本或口语描述）。
 */
public record AiParseRequest(
        @NotBlank(message = "输入类型不能为空")
        String inputType,

        @NotBlank(message = "待解析文本不能为空")
        @Size(max = 4000, message = "待解析文本不能超过 4000 个字符")
        String rawText
) {
}

package com.yudi.backend.dto.space;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 创建家庭/宿舍空间请求。
 */
public record CreateSpaceRequest(
        @NotBlank(message = "空间名称不能为空")
        @Size(max = 80, message = "空间名称不能超过 80 个字符")
        String spaceName,

        @NotBlank(message = "空间类型不能为空")
        String spaceType,

        List<String> zones,

        Integer noticeDays,

        Integer urgentDays,

        Boolean emailAlertEnabled
) {
}

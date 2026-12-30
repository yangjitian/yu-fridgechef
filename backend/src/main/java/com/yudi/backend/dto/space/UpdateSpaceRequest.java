package com.yudi.backend.dto.space;

import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 更新空间配置请求。
 */
public record UpdateSpaceRequest(
        @Size(max = 80, message = "空间名称不能超过 80 个字符")
        String spaceName,

        String spaceType,

        List<String> zones,

        Integer noticeDays,

        Integer urgentDays,

        Boolean emailAlertEnabled
) {
}

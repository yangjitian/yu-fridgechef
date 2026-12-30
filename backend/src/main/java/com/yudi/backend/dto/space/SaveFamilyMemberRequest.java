package com.yudi.backend.dto.space;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 新增或更新无账号家庭共同用餐成员档案请求。
 */
public record SaveFamilyMemberRequest(
        @NotBlank(message = "成员称呼不能为空")
        @Size(min = 1, max = 12, message = "成员称呼长度须在 1~12 个字符之间")
        String nickname,

        List<String> allergens,

        List<String> dislikedIngredients,

        String healthGoal,

        @Min(value = 500, message = "每日目标热量不能低于 500 kcal")
        @Max(value = 6000, message = "每日目标热量不能高于 6000 kcal")
        Integer dailyCalorieTarget
) {
}

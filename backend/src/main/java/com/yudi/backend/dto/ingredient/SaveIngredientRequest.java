package com.yudi.backend.dto.ingredient;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * 新增或更新标准食材字典请求。
 */
public record SaveIngredientRequest(
        @NotBlank(message = "食材标准名称不能为空")
        @Size(max = 80, message = "食材名称长度不能超过 80 个字符")
        String standardName,

        List<String> aliases,

        @NotBlank(message = "食材分类不能为空")
        String category,

        String defaultZone,

        @NotNull(message = "默认保质天数不能为空")
        @Min(value = 1, message = "默认保质天数必须大于 0")
        Integer defaultShelfLifeDays,

        @NotBlank(message = "默认计量单位不能为空")
        @Size(max = 20, message = "单位长度不能超过 20 个字符")
        String defaultUnit,

        @DecimalMin(value = "0.01", message = "单位折算克重必须大于 0")
        BigDecimal unitGramRatio,

        @DecimalMin(value = "0", message = "热量不能为负数")
        BigDecimal caloriesPer100g,

        @DecimalMin(value = "0", message = "蛋白质含量不能为负数")
        BigDecimal proteinPer100g,

        @DecimalMin(value = "0", message = "脂肪含量不能为负数")
        BigDecimal fatPer100g,

        @DecimalMin(value = "0", message = "碳水含量不能为负数")
        BigDecimal carbsPer100g
) {
}

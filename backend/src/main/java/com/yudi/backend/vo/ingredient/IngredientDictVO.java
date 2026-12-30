package com.yudi.backend.vo.ingredient;

import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.service.AssetCatalogService;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;

/**
 * 标准食材字典视图。
 */
public record IngredientDictVO(
        Long id,
        Long spaceId,
        String standardName,
        List<String> aliases,
        String category,
        String defaultZone,
        Integer defaultShelfLifeDays,
        String defaultUnit,
        BigDecimal unitGramRatio,
        BigDecimal caloriesPer100g,
        BigDecimal proteinPer100g,
        BigDecimal fatPer100g,
        BigDecimal carbsPer100g,
        Boolean enabled,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        String imageKey,
        String imageUrl
) {

    public static IngredientDictVO from(IngredientDict dict) {
        return from(dict, AssetCatalogService.AssetMatch.empty());
    }

    public static IngredientDictVO from(IngredientDict dict, AssetCatalogService.AssetMatch assetMatch) {
        if (dict == null) {
            return null;
        }
        AssetCatalogService.AssetMatch match = assetMatch == null
                ? AssetCatalogService.AssetMatch.empty()
                : assetMatch;
        return new IngredientDictVO(
                dict.getId(),
                dict.getSpaceId(),
                dict.getStandardName(),
                dict.getAliases() == null ? Collections.emptyList() : dict.getAliases(),
                dict.getCategory(),
                dict.getDefaultZone(),
                dict.getDefaultShelfLifeDays(),
                dict.getDefaultUnit(),
                dict.getUnitGramRatio(),
                dict.getCaloriesPer100g(),
                dict.getProteinPer100g(),
                dict.getFatPer100g(),
                dict.getCarbsPer100g(),
                dict.getEnabled(),
                dict.getCreatedAt(),
                dict.getUpdatedAt(),
                match.imageKey(),
                match.imageUrl()
        );
    }
}

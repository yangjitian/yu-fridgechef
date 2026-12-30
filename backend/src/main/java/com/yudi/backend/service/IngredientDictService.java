package com.yudi.backend.service;

import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.ingredient.SaveIngredientRequest;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.vo.ingredient.IngredientDictVO;

/**
 * 标准食材字典与空间私有食材服务。
 */
public interface IngredientDictService {

    PageResult<IngredientDictVO> pageIngredients(
            Long userId, Long spaceId, String keyword, String category, Boolean enabledOnly, long current, long size);

    IngredientDictVO createSpaceIngredient(Long spaceId, Long userId, SaveIngredientRequest request);

    IngredientDictVO updateSpaceIngredient(Long spaceId, Long id, Long userId, SaveIngredientRequest request);

    IngredientDictVO updateSpaceIngredientStatus(Long spaceId, Long id, Long userId, boolean enabled);

    IngredientDictVO createGlobalIngredient(SaveIngredientRequest request);

    IngredientDictVO updateGlobalIngredient(Long id, SaveIngredientRequest request);

    IngredientDictVO updateGlobalIngredientStatus(Long id, boolean enabled);

    void deleteGlobalIngredient(Long id);

    /**
     * 按名称或别名匹配最佳启用食材字典项（优先空间私有，其次全局标准；无匹配返回 {@code null}）。
     */
    IngredientDict matchByNameOrAlias(Long spaceId, String rawName);
}

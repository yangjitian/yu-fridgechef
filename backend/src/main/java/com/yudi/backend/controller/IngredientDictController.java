package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.ingredient.SaveIngredientRequest;
import com.yudi.backend.dto.ingredient.UpdateIngredientStatusRequest;
import com.yudi.backend.service.IngredientDictService;
import com.yudi.backend.vo.ingredient.IngredientDictVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 标准食材字典与空间自定义食材接口控制器。
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class IngredientDictController {

    private final IngredientDictService ingredientDictService;

    @GetMapping("/ingredients")
    public BaseResponse<PageResult<IngredientDictVO>> pageIngredients(
            @RequestParam(required = false) Long spaceId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false, defaultValue = "true") Boolean enabledOnly,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return BaseResponse.success(ingredientDictService.pageIngredients(
                UserContext.getUserId(), spaceId, keyword, category, enabledOnly, current, size));
    }

    @PostMapping("/spaces/{spaceId}/ingredients")
    public BaseResponse<IngredientDictVO> createSpaceIngredient(
            @PathVariable Long spaceId,
            @Valid @RequestBody SaveIngredientRequest request) {
        return BaseResponse.success(
                ingredientDictService.createSpaceIngredient(spaceId, UserContext.getUserId(), request));
    }

    @PutMapping("/spaces/{spaceId}/ingredients/{id}")
    public BaseResponse<IngredientDictVO> updateSpaceIngredient(
            @PathVariable Long spaceId,
            @PathVariable Long id,
            @Valid @RequestBody SaveIngredientRequest request) {
        return BaseResponse.success(
                ingredientDictService.updateSpaceIngredient(spaceId, id, UserContext.getUserId(), request));
    }

    @PatchMapping("/spaces/{spaceId}/ingredients/{id}/status")
    public BaseResponse<IngredientDictVO> updateSpaceIngredientStatus(
            @PathVariable Long spaceId,
            @PathVariable Long id,
            @Valid @RequestBody UpdateIngredientStatusRequest request) {
        return BaseResponse.success(
                ingredientDictService.updateSpaceIngredientStatus(spaceId, id, UserContext.getUserId(), request.enabled()));
    }
}

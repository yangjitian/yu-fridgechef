package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.RequireRole;
import com.yudi.backend.dto.ingredient.SaveIngredientRequest;
import com.yudi.backend.dto.ingredient.UpdateIngredientStatusRequest;
import com.yudi.backend.service.IngredientDictService;
import com.yudi.backend.vo.ingredient.IngredientDictVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员维护全局标准食材字典接口控制器。
 */
@RequireRole("ADMIN")
@RestController
@RequestMapping("/api/v1/admin/ingredients")
@RequiredArgsConstructor
public class AdminIngredientController {

    private final IngredientDictService ingredientDictService;

    @PostMapping
    public BaseResponse<IngredientDictVO> createGlobalIngredient(@Valid @RequestBody SaveIngredientRequest request) {
        return BaseResponse.success(ingredientDictService.createGlobalIngredient(request));
    }

    @PutMapping("/{id}")
    public BaseResponse<IngredientDictVO> updateGlobalIngredient(
            @PathVariable Long id,
            @Valid @RequestBody SaveIngredientRequest request) {
        return BaseResponse.success(ingredientDictService.updateGlobalIngredient(id, request));
    }

    @PatchMapping("/{id}/status")
    public BaseResponse<IngredientDictVO> updateGlobalIngredientStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateIngredientStatusRequest request) {
        return BaseResponse.success(ingredientDictService.updateGlobalIngredientStatus(id, request.enabled()));
    }

    @DeleteMapping("/{id}")
    public BaseResponse<Void> deleteGlobalIngredient(@PathVariable Long id) {
        ingredientDictService.deleteGlobalIngredient(id);
        return BaseResponse.success();
    }
}
